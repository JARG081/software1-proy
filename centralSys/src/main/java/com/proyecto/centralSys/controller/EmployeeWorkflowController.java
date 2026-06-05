package com.proyecto.centralSys.controller;

import com.proyecto.centralSys.service.CamundaTaskService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/employee")
@CrossOrigin(origins = "*")
public class EmployeeWorkflowController {

    private final CamundaTaskService camundaTaskService;

    public EmployeeWorkflowController(CamundaTaskService camundaTaskService) {
        this.camundaTaskService = camundaTaskService;
    }

    @GetMapping("/tasks")
    public ResponseEntity<?> tasks(@RequestParam(required = false) String assignee,
                                   @RequestParam(required = false) String candidateGroup) {
        return ResponseEntity.ok(camundaTaskService.listTasks(assignee, candidateGroup));
    }

    @GetMapping("/tasks/role/{role}")
    public ResponseEntity<?> tasksByRole(@PathVariable String role,
                                         @RequestParam(required = false) String userId) {
        return ResponseEntity.ok(camundaTaskService.listTasksByRole(role, userId));
    }

    @GetMapping("/tasks/{taskId}")
    public ResponseEntity<?> task(@PathVariable String taskId) {
        return ResponseEntity.ok(camundaTaskService.getTask(taskId));
    }

    @PostMapping("/tasks/{taskId}/claim")
    public ResponseEntity<?> claim(@PathVariable String taskId,
                                   @RequestBody Map<String, Object> payload) {
        String userId = String.valueOf(payload.getOrDefault("userId", "employee"));
        return ResponseEntity.ok(camundaTaskService.claim(taskId, userId));
    }

    @PostMapping("/tasks/{taskId}/complete")
    public ResponseEntity<?> complete(@PathVariable String taskId,
                                      @RequestBody(required = false) Map<String, Object> variables) {
        return ResponseEntity.ok(camundaTaskService.complete(taskId, variables));
    }


    @GetMapping("/processes")
    public ResponseEntity<?> processes() {
        return ResponseEntity.ok(camundaTaskService.listProcessInstances());
    }

    @GetMapping("/process-definitions")
    public ResponseEntity<?> processDefinitions() {
        return ResponseEntity.ok(camundaTaskService.listProcessDefinitions());
    }

    @PostMapping("/processes/{processKey}/start")
    public ResponseEntity<?> start(@PathVariable String processKey,
                                   @RequestHeader(value = "X-Employee-Role", required = false) String role,
                                   @RequestBody(required = false) Map<String, Object> variables) {
        if (!canStartProcess(role, processKey)) {
            return ResponseEntity.status(403).body(Map.of("message", "El rol no puede iniciar este proceso"));
        }
        return ResponseEntity.ok(camundaTaskService.startProcess(processKey, variables));
    }

    @GetMapping("/processes/{processInstanceId}/variables")
    public ResponseEntity<?> variables(@PathVariable String processInstanceId) {
        return ResponseEntity.ok(camundaTaskService.getVariables(processInstanceId));
    }

    @PostMapping("/messages/{messageName}")
    public ResponseEntity<?> correlateMessage(@PathVariable String messageName,
                                              @RequestHeader(value = "X-Employee-Role", required = false) String role,
                                              @RequestParam String processInstanceId,
                                              @RequestBody(required = false) Map<String, Object> variables) {
        if (!canCorrelateMessage(role, messageName)) {
            return ResponseEntity.status(403).body(Map.of("message", "El rol no puede registrar esta confirmación"));
        }
        return ResponseEntity.ok(camundaTaskService.correlateMessage(messageName, processInstanceId, variables));
    }

    @GetMapping("/solicitudes")
    public ResponseEntity<?> solicitudes() {
        return ResponseEntity.ok(camundaTaskService.listBusinessRequests());
    }

    @PostMapping("/solicitudes/{solicitudId}/responder")
    public ResponseEntity<?> responderSolicitud(@PathVariable Long solicitudId,
                                                @RequestHeader(value = "X-Employee-Role", required = false) String role,
                                                @RequestBody Map<String, Object> payload) {
        if (isTechnician(role)) {
            return ResponseEntity.status(403).body(Map.of("message", "El técnico solo consulta solicitudes; no puede responderlas"));
        }
        return ResponseEntity.ok(camundaTaskService.answerRequest(solicitudId, payload));
    }

    private boolean canStartProcess(String role, String processKey) {
        String normalizedRole = normalizeRole(role);
        if ("OPERADOR".equals(normalizedRole)) {
            return "nuevo_cliente_gas".equals(processKey);
        }
        if ("FINANCIERO".equals(normalizedRole)) {
            return "facturacion_servicio_gas".equals(processKey) || "suspension_reconexion_gas".equals(processKey);
        }
        return false;
    }

    private boolean canCorrelateMessage(String role, String messageName) {
        String normalizedRole = normalizeRole(role);
        if ("OPERADOR".equals(normalizedRole)) {
            return "ContratoFirmado".equals(messageName);
        }
        if ("FINANCIERO".equals(normalizedRole)) {
            return "PagoRecibido".equals(messageName) || "PagoConfirmado".equals(messageName);
        }
        return false;
    }

    private boolean isTechnician(String role) {
        return "TECNICO".equals(normalizeRole(role));
    }

    private String normalizeRole(String role) {
        if (role == null || role.isBlank()) return "TECNICO";
        String value = role.trim().toUpperCase();
        if (value.contains("FINAN")) return "FINANCIERO";
        if (value.contains("OPER")) return "OPERADOR";
        return "TECNICO";
    }
}
