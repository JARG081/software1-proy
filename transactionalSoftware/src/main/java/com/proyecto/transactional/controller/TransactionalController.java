package com.proyecto.transactional.controller;

import com.proyecto.transactional.service.TransactionalService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/transactional")
@CrossOrigin(origins = "*")
public class TransactionalController {

    private final TransactionalService transactionalService;

    public TransactionalController(TransactionalService transactionalService) {
        this.transactionalService = transactionalService;
    }

    @GetMapping("/health")
    public ResponseEntity<?> health() {
        return ResponseEntity.ok(Map.of("status", "UP", "service", "transactionalSoftware"));
    }

    @GetMapping("/lecturas/{idContrato}")
    public ResponseEntity<?> lectura(@PathVariable Long idContrato) {
        return ResponseEntity.ok(transactionalService.lecturaContrato(idContrato));
    }

    @PostMapping("/ordenes/crear")
    public ResponseEntity<?> crearOrden(@RequestBody Map<String, Object> payload) {
        return ResponseEntity.ok(transactionalService.crearOrden(payload));
    }

    @PostMapping("/facturas/generar")
    public ResponseEntity<?> generarFactura(@RequestBody Map<String, Object> payload) {
        return ResponseEntity.ok(transactionalService.generarFactura(payload));
    }

    @PostMapping("/pagos/confirmar")
    public ResponseEntity<?> confirmarPago(@RequestBody Map<String, Object> payload) {
        return ResponseEntity.ok(transactionalService.confirmarPago(payload));
    }

    @GetMapping("/procesos/{processInstanceId}/transacciones")
    public ResponseEntity<?> porProceso(@PathVariable String processInstanceId) {
        return ResponseEntity.ok(transactionalService.listarPorProceso(processInstanceId));
    }

    @GetMapping("/contratos/{idContrato}/transacciones")
    public ResponseEntity<?> porContrato(@PathVariable Long idContrato) {
        return ResponseEntity.ok(transactionalService.listarPorContrato(idContrato));
    }
}
