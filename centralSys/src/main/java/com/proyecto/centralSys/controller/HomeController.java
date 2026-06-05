package com.proyecto.centralSys.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Controller
public class HomeController {

    @GetMapping("/")
    public String home() {
        return "forward:/index.html";
    }

    @GetMapping("/health")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "service", "centralSys",
                "role", "External software for employees",
                "timestamp", LocalDateTime.now().toString(),
                "ui", "/index.html",
                "usefulEndpoints", List.of(
                        "/api/employee/tasks",
                        "/api/employee/solicitudes",
                        "/api/employee/processes",
                        "/api/employee/processes/{processKey}/start"
                )
        ));
    }
}
