package com.proyecto.centralSys.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/employee/auth")
@CrossOrigin(origins = "*")
public class EmployeeAuthController {

    private static final Map<String, Map<String, Object>> USERS = Map.of(
            "tecnico", Map.of(
                    "username", "tecnico",
                    "password", "tecnico123",
                    "nombre", "Técnico de Campo",
                    "role", "TECNICO",
                    "roleLabel", "Técnico / Personal de campo",
                    "candidateGroups", List.of("tecnicos"),
                    "permissions", List.of("VER_TAREAS_CAMPO", "ATENDER_VISITA_TECNICA", "ATENDER_RECONEXION")
            ),
            "operador", Map.of(
                    "username", "operador",
                    "password", "operador123",
                    "nombre", "Operador Central",
                    "role", "OPERADOR",
                    "roleLabel", "Operador",
                    "candidateGroups", List.of("empleados", "operador", "operadores", "analistas", "supervisores", "lectores"),
                    "permissions", List.of("VER_SOLICITUDES", "RESPONDER_SOLICITUDES", "INICIAR_CLIENTE_GAS", "CORRELACIONAR_CONTRATO")
            ),
            "financiero", Map.of(
                    "username", "financiero",
                    "password", "financiero123",
                    "nombre", "Encargado Financiero",
                    "role", "FINANCIERO",
                    "roleLabel", "Encargado financiero",
                    "candidateGroups", List.of("facturacion", "cartera"),
                    "permissions", List.of("APROBAR_FACTURACION", "GESTIONAR_CARTERA", "INICIAR_FACTURACION", "INICIAR_SUSPENSION", "CORRELACIONAR_PAGO")
            )
    );

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> credentials) {
        String username = credentials.getOrDefault("username", "").trim().toLowerCase();
        String password = credentials.getOrDefault("password", "").trim();

        Map<String, Object> user = USERS.get(username);
        if (user == null || !String.valueOf(user.get("password")).equals(password)) {
            return ResponseEntity.status(401).body(Map.of(
                    "message", "Usuario o contraseña incorrectos",
                    "timestamp", LocalDateTime.now().toString()
            ));
        }

        return ResponseEntity.ok(Map.of(
                "username", user.get("username"),
                "nombre", user.get("nombre"),
                "role", user.get("role"),
                "roleLabel", user.get("roleLabel"),
                "candidateGroups", user.get("candidateGroups"),
                "permissions", user.get("permissions"),
                "loggedAt", LocalDateTime.now().toString()
        ));
    }

    @GetMapping("/roles")
    public ResponseEntity<?> roles() {
        return ResponseEntity.ok(List.of(
                Map.of(
                        "role", "TECNICO",
                        "label", "Técnico / Personal de campo",
                        "username", "tecnico",
                        "password", "tecnico123",
                        "description", "Atiende visitas técnicas, reportes de campo y reconexiones."
                ),
                Map.of(
                        "role", "OPERADOR",
                        "label", "Operador",
                        "username", "operador",
                        "password", "operador123",
                        "description", "Revisa solicitudes de conexión, asigna/atiende trámites operativos y confirma contratos."
                ),
                Map.of(
                        "role", "FINANCIERO",
                        "label", "Encargado financiero",
                        "username", "financiero",
                        "password", "financiero123",
                        "description", "Gestiona facturación, cartera, pagos y suspensiones por mora."
                )
        ));
    }
}
