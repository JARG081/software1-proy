package proye.soft1.cliente.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;
import proye.soft1.cliente.model.*;
import proye.soft1.cliente.repository.*;
import proye.soft1.cliente.service.CamundaClientService;
import proye.soft1.cliente.service.S3StorageService;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class ApiController {

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private PropiedadRepository propiedadRepository;

    @Autowired
    private ProcesoRepository procesoRepository;

    @Autowired
    private ContratoRepository contratoRepository;

    @Autowired
    private FacturaRepository facturaRepository;

    @Autowired
    private NotificacionRepository notificacionRepository;

    @Autowired
    private SolicitudRepository solicitudRepository;

    @Autowired
    private CamundaClientService camundaClientService;

    @Autowired
    private S3StorageService s3StorageService;

    @Autowired
    private RestTemplate restTemplate;

    @Value("${transactional.url:http://transactionalsoftware:9002/api/transactional}")
    private String transactionalUrl;

    // --- AUTH ---
    @PostMapping("/auth/register")
    public ResponseEntity<?> register(@RequestBody Cliente cliente) {
        if (clienteRepository.findByDocumento(cliente.getDocumento()).isPresent()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Documento ya registrado"));
        }
        Cliente saved = clienteRepository.save(cliente);
        return ResponseEntity.ok(saved);
    }

    @PostMapping("/auth/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> credentials) {
        String documento = credentials.get("documento");
        String password = credentials.get("password");
        
        Optional<Cliente> clienteOpt = clienteRepository.findByDocumento(documento);
        if (clienteOpt.isPresent() && clienteOpt.get().getPassword().equals(password)) {
            return ResponseEntity.ok(clienteOpt.get());
        }
        return ResponseEntity.status(401).body(Map.of("message", "Credenciales incorrectas"));
    }

    // --- PROPIEDADES ---
    @GetMapping("/propiedades/cliente/{clienteId}")
    public ResponseEntity<List<Propiedad>> getPropiedades(@PathVariable Long clienteId) {
        return ResponseEntity.ok(propiedadRepository.findByClienteId(clienteId));
    }

    @PostMapping("/propiedades")
    public ResponseEntity<?> addPropiedad(@RequestBody Map<String, Object> payload) {
        Long clienteId = Long.valueOf(payload.get("clienteId").toString());
        String direccion = payload.get("direccion").toString();

        Cliente cliente = clienteRepository.findById(clienteId).orElse(null);
        if (cliente == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Cliente no encontrado"));
        }

        Propiedad propiedad = new Propiedad();
        propiedad.setDireccion(direccion);
        propiedad.setCliente(cliente);
        return ResponseEntity.ok(propiedadRepository.save(propiedad));
    }

    // --- PROCESOS ---
    @GetMapping("/procesos/cliente/{clienteId}")
    public ResponseEntity<List<Proceso>> getProcesos(@PathVariable Long clienteId) {
        return ResponseEntity.ok(procesoRepository.findByClienteId(clienteId));
    }

    @PostMapping("/procesos/solicitar")
    public ResponseEntity<?> solicitarGas(@RequestBody Map<String, Long> payload) {
        Long propiedadId = payload.get("propiedadId");
        Propiedad propiedad = propiedadRepository.findById(propiedadId).orElse(null);
        if (propiedad == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Propiedad no encontrada"));
        }

        Proceso proceso = new Proceso();
        proceso.setPropiedad(propiedad);
        proceso.setEstado("RADICADA");
        proceso.setProcessDefinitionKey("nuevo_cliente_gas");

        Map<String, Object> variables = new java.util.HashMap<>();
        variables.put("clienteId", propiedad.getCliente().getId());
        variables.put("nombreCliente", propiedad.getCliente().getNombre());
        variables.put("documentoCliente", propiedad.getCliente().getDocumento());
        variables.put("propiedadId", propiedad.getId());
        variables.put("direccion", propiedad.getDireccion());
        variables.put("idContrato", payload.getOrDefault("idContrato", 0L));
        variables.put("distanciaRed", 30D);
        variables.put("condicionesSeguridad", "Aceptables");
        variables.put("costoBase", 1200000D);
        variables.put("estrato", 3);

        Map<String, Object> bpm = new java.util.HashMap<>();
        try {
            bpm = camundaClientService.startProcess("nuevo_cliente_gas", variables);
            proceso.setProcessInstanceId(String.valueOf(bpm.get("id")));
            proceso.setEstado("EN_TRAMITE");
        } catch (Exception ex) {
            proceso.setEstado("RADICADA_PENDIENTE");
            bpm.put("error", ex.getMessage());
        }

        Proceso saved = procesoRepository.save(proceso);
        return ResponseEntity.ok(Map.of("proceso", saved, "bpm", bpm));
    }

    // --- CONTRATOS ---
    @GetMapping("/clientes/{documento}/contratos")
    public ResponseEntity<List<Contrato>> getContratosByDocumento(@PathVariable String documento) {
        return ResponseEntity.ok(contratoRepository.findByClienteDocumento(documento));
    }

    @GetMapping("/contratos/{idContrato}/estado-servicio")
    public ResponseEntity<?> getEstadoServicio(@PathVariable Long idContrato) {
        Optional<Contrato> contrato = contratoRepository.findById(idContrato);
        if (contrato.isPresent()) {
            return ResponseEntity.ok(Map.of("estadoServicio", contrato.get().getEstadoServicio()));
        }
        return ResponseEntity.notFound().build();
    }

    // --- FACTURAS ---
    @GetMapping("/contratos/{idContrato}/facturas")
    public ResponseEntity<List<Factura>> getFacturasByContrato(@PathVariable Long idContrato) {
        return ResponseEntity.ok(facturaRepository.findByContratoId(idContrato));
    }

    @GetMapping("/facturas/{idFactura}")
    public ResponseEntity<Factura> getFactura(@PathVariable Long idFactura) {
        return facturaRepository.findById(idFactura)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // --- PAGOS ---
    @PostMapping("/pagos")
    public ResponseEntity<?> registrarPago(@RequestBody Map<String, Object> payload) {
        Map<String, Object> respuestaTransaccional = new java.util.HashMap<>();
        try {
            Object response = restTemplate.postForObject(transactionalUrl + "/pagos/confirmar", payload, Object.class);
            respuestaTransaccional.put("response", response);
        } catch (Exception ex) {
            respuestaTransaccional.put("error", ex.getMessage());
        }

        Map<String, Object> respuestaBpm = new java.util.HashMap<>();
        Object processInstanceId = payload.get("processInstanceId");
        if (processInstanceId != null) {
            try {
                respuestaBpm = camundaClientService.correlateMessage("PagoRecibido", String.valueOf(processInstanceId), payload);
                respuestaBpm.put("messageName", "PagoRecibido");
            } catch (Exception firstEx) {
                try {
                    respuestaBpm = camundaClientService.correlateMessage("PagoConfirmado", String.valueOf(processInstanceId), payload);
                    respuestaBpm.put("messageName", "PagoConfirmado");
                } catch (Exception secondEx) {
                    respuestaBpm.put("error", "El trámite no estaba esperando confirmación de pago");
                    respuestaBpm.put("detallePagoRecibido", firstEx.getMessage());
                    respuestaBpm.put("detallePagoConfirmado", secondEx.getMessage());
                }
            }
        }

        return ResponseEntity.ok(Map.of(
                "message", "Pago registrado en software transaccional",
                "transactional", respuestaTransaccional,
                "bpm", respuestaBpm
        ));
    }

    // --- NOTIFICACIONES ---
    @GetMapping("/clientes/{clienteId}/notificaciones")
    public ResponseEntity<List<Notificacion>> getNotificaciones(@PathVariable Long clienteId) {
        return ResponseEntity.ok(notificacionRepository.findByClienteIdOrderByFechaDesc(clienteId));
    }

    // --- SOLICITUDES ---
    @PostMapping("/solicitudes")
    public ResponseEntity<?> crearSolicitud(@RequestBody Solicitud solicitud) {
        solicitud.setFechaCreacion(java.time.LocalDateTime.now());
        if (solicitud.getEstado() == null) {
            solicitud.setEstado("radicada");
        }

        String processKey = resolverProcesoPorSolicitud(solicitud.getTipoSolicitud());
        solicitud.setProcessDefinitionKey(processKey);
        Solicitud saved = solicitudRepository.save(solicitud);

        Map<String, Object> variables = new java.util.HashMap<>();
        variables.put("solicitudId", saved.getId());
        variables.put("tipoSolicitud", saved.getTipoSolicitud());
        variables.put("clienteId", saved.getIdCliente());
        variables.put("idContrato", saved.getIdContrato());
        variables.put("descripcion", saved.getDescripcion());
        variables.put("distanciaRed", 30D);
        variables.put("condicionesSeguridad", "Aceptables");
        variables.put("consumo", 120D);
        variables.put("tarifa", 2100D);
        variables.put("diasMora", 31);
        variables.put("montoDeuda", 120000);

        Map<String, Object> bpm = new java.util.HashMap<>();
        try {
            bpm = camundaClientService.startProcess(processKey, variables);
            saved.setProcessInstanceId(String.valueOf(bpm.get("id")));
            saved.setEstado("en trámite");
            saved = solicitudRepository.save(saved);
        } catch (Exception ex) {
            bpm.put("error", ex.getMessage());
        }

        return ResponseEntity.ok(Map.of("solicitud", saved, "bpm", bpm));
    }

    @GetMapping("/clientes/{clienteId}/solicitudes")
    public ResponseEntity<List<Solicitud>> getSolicitudesByCliente(@PathVariable Long clienteId) {
        return ResponseEntity.ok(solicitudRepository.findByIdClienteOrderByFechaCreacionDesc(clienteId));
    }

    @GetMapping("/solicitudes/{idSolicitud}")
    public ResponseEntity<Solicitud> getSolicitud(@PathVariable Long idSolicitud) {
        return solicitudRepository.findById(idSolicitud)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }


    @PostMapping(value = "/archivos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> subirArchivo(@RequestParam("file") MultipartFile file,
                                          @RequestParam(defaultValue = "solicitudes") String folder) {
        try {
            String key = s3StorageService.upload(file, folder);
            return ResponseEntity.ok(Map.of("key", key));
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @PostMapping("/procesos/{processInstanceId}/contrato-firmado")
    public ResponseEntity<?> contratoFirmado(@PathVariable String processInstanceId,
                                             @RequestBody(required = false) Map<String, Object> payload) {
        try {
            return ResponseEntity.ok(camundaClientService.correlateMessage("ContratoFirmado", processInstanceId, payload));
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", "El trámite todavía no está listo para confirmar la firma del contrato o el código no existe",
                    "detail", ex.getMessage()
            ));
        }
    }

    private String resolverProcesoPorSolicitud(String tipoSolicitud) {
        if (tipoSolicitud == null) {
            return "nuevo_cliente_gas";
        }
        String normalizado = tipoSolicitud.toLowerCase();
        if (normalizado.contains("factura") || normalizado.contains("lectura")) {
            return "facturacion_servicio_gas";
        }
        if (normalizado.contains("mora") || normalizado.contains("suspension") || normalizado.contains("suspensión") || normalizado.contains("reconexion") || normalizado.contains("reconexión")) {
            return "suspension_reconexion_gas";
        }
        return "nuevo_cliente_gas";
    }

    // --- MOCKS CAMUNDA/EMPRESA ---
    @PostMapping("/camunda/pagos/recibido")
    public ResponseEntity<?> mockPagoRecibidoCamunda(@RequestBody Map<String, Object> payload) {
        System.out.println("Mock Camunda: Evento Pago Recibido procesado - " + payload);
        return ResponseEntity.ok(Map.of("status", "success", "event", "Pago Recibido"));
    }

    @PostMapping("/camunda/pagos/confirmado")
    public ResponseEntity<?> mockPagoConfirmadoCamunda(@RequestBody Map<String, Object> payload) {
        System.out.println("Mock Camunda: Evento Pago Confirmado procesado - " + payload);
        return ResponseEntity.ok(Map.of("status", "success", "event", "Pago Confirmado"));
    }
}
