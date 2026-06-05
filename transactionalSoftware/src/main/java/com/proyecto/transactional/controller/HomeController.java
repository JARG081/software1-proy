package com.proyecto.transactional.controller;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
public class HomeController {

    @GetMapping(value = "/", produces = MediaType.TEXT_HTML_VALUE)
    public String home() {
        return """
                <!doctype html>
                <html lang=\"es\">
                <head>
                  <meta charset=\"utf-8\">
                  <title>Transactional Software - Gas Corocora</title>
                  <style>
                    body{font-family:Arial, sans-serif;max-width:900px;margin:40px auto;line-height:1.5;color:#1f2937}
                    code{background:#f3f4f6;padding:2px 6px;border-radius:4px}
                    a{color:#2563eb;text-decoration:none}
                    .card{border:1px solid #e5e7eb;border-radius:12px;padding:20px;margin:16px 0;background:#fff}
                    .ok{display:inline-block;background:#dcfce7;color:#166534;padding:4px 10px;border-radius:999px;font-weight:bold}
                  </style>
                </head>
                <body>
                  <h1>Transactional Software</h1>
                  <p><span class=\"ok\">UP</span> Software transaccional para órdenes, lecturas, facturas, pagos y worker externo de Camunda.</p>
                  <div class=\"card\">
                    <h2>Endpoints principales</h2>
                    <p><a href=\"/health\">/health</a> - estado del servicio</p>
                    <p><a href=\"/api/transactional/health\">/api/transactional/health</a> - estado del API transaccional</p>
                    <p><a href=\"/api/transactional/lecturas/1\">/api/transactional/lecturas/1</a> - lectura simulada de contrato</p>
                  </div>
                  <div class=\"card\">
                    <h2>Operaciones POST</h2>
                    <p><code>POST /api/transactional/ordenes/crear</code></p>
                    <p><code>POST /api/transactional/facturas/generar</code></p>
                    <p><code>POST /api/transactional/pagos/confirmar</code></p>
                  </div>
                  <div class=\"card\">
                    <h2>Worker externo</h2>
                    <p>Este servicio escucha el topic de Camunda <code>generar-factura-topic</code> mediante <code>external-task/fetchAndLock</code>.</p>
                  </div>
                </body>
                </html>
                """;
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "service", "transactionalSoftware",
                "role", "Transactional software",
                "timestamp", LocalDateTime.now().toString(),
                "usefulEndpoints", List.of(
                        "/api/transactional/health",
                        "/api/transactional/lecturas/1",
                        "/api/transactional/ordenes/crear",
                        "/api/transactional/facturas/generar",
                        "/api/transactional/pagos/confirmar"
                )
        ));
    }
}
