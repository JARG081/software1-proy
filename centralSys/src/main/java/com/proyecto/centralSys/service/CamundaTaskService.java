package com.proyecto.centralSys.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class CamundaTaskService {

    private final RestTemplate restTemplate;
    private final JdbcTemplate jdbcTemplate;
    private final String camundaUrl;

    public CamundaTaskService(RestTemplate restTemplate,
                              JdbcTemplate jdbcTemplate,
                              @Value("${API_URL:${camunda.url:http://bpmengine:9000/engine-rest/}}") String camundaUrl) {
        this.restTemplate = restTemplate;
        this.jdbcTemplate = jdbcTemplate;
        this.camundaUrl = camundaUrl.endsWith("/") ? camundaUrl : camundaUrl + "/";
    }

    public Object listTasks(String assignee, String candidateGroup) {
        StringBuilder url = new StringBuilder(camundaUrl).append("task?active=true");
        if (assignee != null && !assignee.isBlank()) {
            url.append("&assignee=").append(assignee);
        }
        if (candidateGroup != null && !candidateGroup.isBlank()) {
            url.append("&candidateGroup=").append(candidateGroup);
        }
        try {
            return restTemplate.getForObject(url.toString(), Object.class);
        } catch (RestClientResponseException ex) {
            throw camundaException("No fue posible consultar las tareas", ex);
        }
    }

    public Object getTask(String taskId) {
        try {
            return restTemplate.getForObject(camundaUrl + "task/" + taskId, Object.class);
        } catch (RestClientResponseException ex) {
            throw camundaException("No fue posible consultar la tarea", ex);
        }
    }

    public List<Map<String, Object>> listTasksByRole(String role, String userId) {
        String normalizedRole = normalizeRole(role);
        List<String> groups = groupsForRole(normalizedRole);
        Map<String, Map<String, Object>> unique = new LinkedHashMap<>();

        for (String assignee : assigneesForRole(normalizedRole, userId)) {
            mergeTasks(unique, listTasks(assignee, null), "asignada a " + assignee, normalizedRole);
        }

        for (String group : groups) {
            mergeTasks(unique, listTasks(null, group), friendlyGroupLabel(group), normalizedRole);
        }

        // Respaldo: algunos BPMN heredados tienen tareas sin grupo candidato o con nombres de grupo distintos.
        // Consultamos tareas activas y filtramos por rol para que el usuario no deje de ver trabajo pendiente.
        mergeVisibleTasksByRole(unique, listTasks(null, null), normalizedRole);

        return new ArrayList<>(unique.values());
    }

    private void mergeTasks(Map<String, Map<String, Object>> unique, Object response, String source, String role) {
        if (response instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> raw) {
                    Map<String, Object> task = new LinkedHashMap<>();
                    raw.forEach((key, value) -> task.put(String.valueOf(key), value));
                    String id = String.valueOf(task.getOrDefault("id", source + "-" + unique.size()));
                    task.put("visibleForGroup", source);
                    task.put("visibleForRole", normalizeRole(role));
                    unique.putIfAbsent(id, task);
                }
            }
        }
    }

    private List<String> groupsForRole(String role) {
        return switch (normalizeRole(role)) {
            case "TECNICO" -> List.of("tecnicos", "campo");
            case "FINANCIERO" -> List.of("facturacion", "cartera", "financiero", "financieros");
            case "OPERADOR" -> List.of("empleados", "operador", "operadores", "analistas", "supervisores", "lectores");
            default -> List.of("empleados", "operador", "operadores");
        };
    }

    private List<String> assigneesForRole(String role, String userId) {
        List<String> result = new ArrayList<>();
        if (userId != null && !userId.isBlank()) {
            result.add(userId);
        }
        switch (normalizeRole(role)) {
            case "TECNICO" -> result.addAll(List.of("tecnico", "tecnicos"));
            case "FINANCIERO" -> result.addAll(List.of("financiero", "cartera", "facturacion"));
            default -> result.addAll(List.of("operador", "operadores", "empleado", "empleados"));
        }
        return result.stream().distinct().toList();
    }

    private String friendlyGroupLabel(String group) {
        return switch (group) {
            case "tecnicos", "campo" -> "Personal de campo";
            case "facturacion", "financiero", "financieros" -> "Área financiera";
            case "cartera" -> "Cartera";
            case "lectores" -> "Lecturas";
            case "supervisores" -> "Supervisión operativa";
            default -> "Operación";
        };
    }

    private void mergeVisibleTasksByRole(Map<String, Map<String, Object>> unique, Object response, String role) {
        if (response instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> raw) {
                    Map<String, Object> task = new LinkedHashMap<>();
                    raw.forEach((key, value) -> task.put(String.valueOf(key), value));
                    if (!isTaskVisibleForRole(task, role)) {
                        continue;
                    }
                    String id = String.valueOf(task.getOrDefault("id", "fallback-" + unique.size()));
                    task.putIfAbsent("visibleForGroup", labelForTask(task, role));
                    task.put("visibleForRole", normalizeRole(role));
                    unique.putIfAbsent(id, task);
                }
            }
        }
    }

    private boolean isTaskVisibleForRole(Map<String, Object> task, String role) {
        String normalizedRole = normalizeRole(role);
        String key = String.valueOf(task.getOrDefault("taskDefinitionKey", "")).toLowerCase(Locale.ROOT);
        String name = String.valueOf(task.getOrDefault("name", "")).toLowerCase(Locale.ROOT);

        if ("TECNICO".equals(normalizedRole)) {
            return key.contains("task_ic_inspeccionar") || key.contains("task_vt")
                    || name.contains("inspeccionar") || name.contains("validación de seguridad") || name.contains("validacion de seguridad")
                    || name.contains("campo") || name.contains("reconex") || name.contains("orden suspensión") || name.contains("orden suspension")
                    || name.contains("diagnosticar") || name.contains("diligenciar reporte") || name.contains("corregir instalación") || name.contains("corregir instalacion");
        }
        if ("FINANCIERO".equals(normalizedRole)) {
            return key.contains("fac") || key.contains("sus") || name.contains("factur") || name.contains("cartera")
                    || name.contains("mora") || name.contains("suspensión") || name.contains("suspension") || name.contains("pago");
        }
        return key.contains("task_nc") || key.contains("task_ic_agendar") || key.contains("task_ic_aprobar")
                || key.contains("activity_1x78gig") || key.contains("activity_1wf78jo") || key.contains("activity_0ouv9bb")
                || key.contains("activity_1pz3ljc") || key.contains("activity_1rq9s0j") || key.contains("activity_0r7wfma") || key.contains("activity_0kjt35z")
                || name.contains("solicitar instalación") || name.contains("solicitar instalacion") || name.contains("revisar")
                || name.contains("agendar") || name.contains("aprobar concepto") || name.contains("lectura");
    }

    private String labelForTask(Map<String, Object> task, String role) {
        String normalizedRole = normalizeRole(role);
        if ("TECNICO".equals(normalizedRole)) return "Personal de campo";
        if ("FINANCIERO".equals(normalizedRole)) return "Área financiera";
        return "Operación";
    }

    private String normalizeRole(String role) {
        if (role == null || role.isBlank()) {
            return "OPERADOR";
        }
        String value = role.trim().toUpperCase();
        if (value.contains("TECN")) return "TECNICO";
        if (value.contains("FINAN")) return "FINANCIERO";
        return "OPERADOR";
    }

    public Object listProcessInstances() {
        try {
            return restTemplate.getForObject(camundaUrl + "process-instance?active=true", Object.class);
        } catch (RestClientResponseException ex) {
            throw camundaException("No fue posible consultar procesos activos", ex);
        }
    }

    public Object listProcessDefinitions() {
        try {
            return restTemplate.getForObject(camundaUrl + "process-definition?latestVersion=true", Object.class);
        } catch (RestClientResponseException ex) {
            throw camundaException("No fue posible consultar el catálogo de gestiones", ex);
        }
    }

    public Object getVariables(String processInstanceId) {
        try {
            return restTemplate.getForObject(camundaUrl + "process-instance/" + processInstanceId + "/variables", Object.class);
        } catch (RestClientResponseException ex) {
            throw camundaException("No fue posible consultar variables de la instancia", ex);
        }
    }

    public Object claim(String taskId, String userId) {
        try {
            restTemplate.postForObject(camundaUrl + "task/" + taskId + "/claim", Map.of("userId", userId), Void.class);
            return getTask(taskId);
        } catch (RestClientResponseException ex) {
            throw camundaException("No fue posible reclamar la tarea", ex);
        }
    }

    public Map<String, Object> complete(String taskId, Map<String, Object> payload) {
        Map<String, Object> task = asMap(getTask(taskId));
        String taskDefinitionKey = String.valueOf(task.getOrDefault("taskDefinitionKey", ""));
        String processInstanceId = String.valueOf(task.getOrDefault("processInstanceId", ""));
        Map<String, Object> currentVariables = processInstanceId.isBlank() ? Map.of() : asMap(getVariables(processInstanceId));

        Map<String, Object> normalizedPayload = normalizeCompletionPayload(taskDefinitionKey, payload, currentVariables);
        Map<String, Object> body = new HashMap<>();
        body.put("variables", toCamundaVariables(normalizedPayload));

        try {
            restTemplate.postForObject(camundaUrl + "task/" + taskId + "/complete", body, Void.class);
            updateBusinessDataAfterTask(taskDefinitionKey, normalizedPayload, currentVariables);
            return Map.of(
                    "taskId", taskId,
                    "taskDefinitionKey", taskDefinitionKey,
                    "completed", true,
                    "completedAt", LocalDateTime.now().toString()
            );
        } catch (RestClientResponseException ex) {
            throw camundaException("No se pudo completar la tarea. Revisa que los datos estén completos o valida el caso en soporte técnico", ex);
        }
    }

    public Object startProcess(String processKey, Map<String, Object> variables) {
        Map<String, Object> body = Map.of("variables", toCamundaVariables(variables));
        try {
            return restTemplate.postForObject(camundaUrl + "process-definition/key/" + processKey + "/start", body, Object.class);
        } catch (RestClientResponseException ex) {
            throw camundaException("No fue posible iniciar la gestión " + processKey, ex);
        }
    }

    public Object correlateMessage(String messageName, String processInstanceId, Map<String, Object> variables) {
        Map<String, Object> body = new HashMap<>();
        body.put("messageName", messageName);
        body.put("processInstanceId", processInstanceId);
        body.put("processVariables", toCamundaVariables(variables));
        try {
            Object response = restTemplate.postForObject(camundaUrl + "message", body, Object.class);
            return Map.of(
                    "messageName", messageName,
                    "processInstanceId", processInstanceId,
                    "correlated", true,
                    "response", response == null ? "OK" : response
            );
        } catch (RestClientResponseException ex) {
            throw camundaException("No fue posible registrar la confirmación " + messageName + ". Verifica que el caso esté listo para esa confirmación", ex);
        }
    }

    public List<Map<String, Object>> listBusinessRequests() {
        try {
            return jdbcTemplate.queryForList("""
                    select id, tipo_solicitud, id_cliente, id_contrato, descripcion, estado, respuesta, observaciones,
                           fecha_creacion, fecha_respuesta, funcionario_responsable,
                           process_instance_id, process_definition_key
                    from solicitud
                    order by fecha_creacion desc
                    """);
        } catch (Exception e) {
            return List.of();
        }
    }

    public Map<String, Object> answerRequest(Long solicitudId, Map<String, Object> payload) {
        int rows = jdbcTemplate.update("""
                update solicitud
                set estado = ?, respuesta = ?, fecha_respuesta = now(), funcionario_responsable = ?, observaciones = ?
                where id = ?
                """,
                payload.getOrDefault("estado", "finalizada"),
                payload.getOrDefault("respuesta", "Solicitud atendida"),
                payload.getOrDefault("funcionarioResponsable", "centralSys"),
                payload.getOrDefault("observaciones", "Actualizado desde centralSys"),
                solicitudId);
        return Map.of("solicitudId", solicitudId, "updatedRows", rows);
    }

    private Map<String, Object> normalizeCompletionPayload(String taskDefinitionKey, Map<String, Object> payload, Map<String, Object> currentVariables) {
        Map<String, Object> result = new HashMap<>();
        if (payload != null) {
            result.putAll(payload);
        }

        // Variables mínimas esperadas por los BPMN/DMN para evitar errores en actividades siguientes.
        putIfMissing(result, "consumo", readCamundaValue(currentVariables, "consumo", 120D));
        putIfMissing(result, "tarifa", readCamundaValue(currentVariables, "tarifa", 2100D));
        putIfMissing(result, "costoBase", readCamundaValue(currentVariables, "costoBase", 1200000D));
        putIfMissing(result, "estrato", readCamundaValue(currentVariables, "estrato", 3));
        putIfMissing(result, "distanciaRed", readCamundaValue(currentVariables, "distanciaRed", 30D));
        putIfMissing(result, "condicionesSeguridad", readCamundaValue(currentVariables, "condicionesSeguridad", "Aceptables"));
        putIfMissing(result, "diasMora", readCamundaValue(currentVariables, "diasMora", 31));
        putIfMissing(result, "montoDeuda", readCamundaValue(currentVariables, "montoDeuda", 120000D));

        String decision = String.valueOf(result.getOrDefault("decisionCentralSys", "APROBADA"));
        boolean approved = !decision.contains("RECHAZ") && !decision.contains("NO_APTO");
        result.put("aprobado", approved);

        switch (taskDefinitionKey) {
            case "Task_NC_RevisarSolicitud", "Activity_1x78gig", "Activity_1wf78jo", "Task_IC_Agendar" -> {
                result.put("solicitudAprobada", approved);
                result.put("estadoProceso", approved ? "SOLICITUD_APROBADA_PARA_VISITA" : "SOLICITUD_RECHAZADA");
                result.put("clienteAcepta", true);
                result.put("cumple", approved);
                if ("Task_IC_Agendar".equals(taskDefinitionKey)) {
                    result.put("visitaAgendada", true);
                    result.put("estadoProceso", "INSPECCION_AGENDADA");
                }
            }
            case "Task_VT_Realizar", "Task_IC_Inspeccionar", "Activity_00e1uu7", "Activity_0g0oi30", "Activity_1glsco9", "Activity_0vnt2b1", "Activity_05j5x6d", "Activity_0stc470" -> {
                String resultado = String.valueOf(result.getOrDefault("resultadoTecnico", decision));
                result.put("resultadoVisita", resultado);
                result.put("cumple", !resultado.contains("NO_APTO"));
                result.put("visitaTecnicaRealizada", true);
                result.put("inspeccionInstalacionRealizada", true);
                result.put("reparado", !resultado.contains("NO_APTO"));
                result.put("suspendidoDesdeCentral", false);
                result.put("anomalia", resultado.contains("NO_APTO") ? "emergencia" : "leve");
            }
            case "Task_VT_Aprobar", "Task_IC_AprobarConcepto", "Activity_1pz3ljc", "Activity_1rq9s0j" -> {
                result.put("reporteTecnicoAprobado", approved);
                result.put("visitaTecnicaAprobada", approved);
                result.put("inspeccionInstalacionApta", approved);
                result.put("cumple", approved);
            }
            case "Task_FAC_RegistrarLectura", "Activity_0r7wfma", "Activity_0kjt35z" -> {
                result.put("lecturaRegistrada", true);
                result.put("categoriaCliente", result.getOrDefault("categoriaCliente", "Residencial Medio"));
            }
            case "Task_FAC_Aprobar", "Activity_0yys6x3", "Activity_0ugerbt", "Activity_1ktp4tg" -> {
                result.put("facturacionAprobada", approved);
                result.put("estadoFacturacion", approved ? "APROBADA" : "RECHAZADA");
                result.put("aprobarFactura", approved ? "" : "Checked");
                result.put("facturaEnviada", approved);
            }
            case "Task_SUS_Confirmar", "Activity_0y09fv9", "Activity_18pot8y", "Activity_0rz6wof", "Activity_1k67waf" -> {
                result.put("suspensionConfirmada", approved);
                result.put("estadoServicio", approved ? "SUSPENSION_CONFIRMADA" : "SUSPENSION_NO_APLICA");
                result.put("notificacionMoraEnviada", true);
            }
            case "Task_SUS_Reconexion", "Activity_03uyqqo", "Activity_1j9we9p" -> {
                result.put("reconexionConfirmada", approved);
                result.put("estadoServicio", approved ? "RECONECTADO" : "RECONEXION_PENDIENTE");
            }
            default -> {
                // Mantiene compatibilidad con BPMN antiguos cargados en el proyecto.
            }
        }
        return result;
    }

    private void updateBusinessDataAfterTask(String taskDefinitionKey, Map<String, Object> payload, Map<String, Object> currentVariables) {
        Long solicitudId = toLong(payload.getOrDefault("solicitudId", readCamundaValue(currentVariables, "solicitudId", null)));
        if (solicitudId == null || solicitudId <= 0) {
            return;
        }

        String estado = switch (taskDefinitionKey) {
            case "Task_NC_RevisarSolicitud", "Activity_1x78gig", "Activity_1wf78jo", "Task_IC_Agendar" -> Boolean.TRUE.equals(payload.get("solicitudAprobada")) ? "en visita tecnica" : "rechazada";
            case "Task_VT_Realizar", "Task_IC_Inspeccionar", "Activity_00e1uu7", "Activity_0g0oi30", "Activity_1glsco9", "Activity_0vnt2b1", "Activity_05j5x6d", "Activity_0stc470" -> "visita tecnica realizada";
            case "Task_VT_Aprobar", "Task_IC_AprobarConcepto", "Activity_1pz3ljc", "Activity_1rq9s0j" -> Boolean.TRUE.equals(payload.get("reporteTecnicoAprobado")) ? "esperando contrato firmado" : "visita rechazada";
            case "Task_FAC_RegistrarLectura", "Activity_0r7wfma", "Activity_0kjt35z" -> "lectura registrada";
            case "Task_FAC_Aprobar", "Activity_0yys6x3", "Activity_0ugerbt", "Activity_1ktp4tg" -> Boolean.TRUE.equals(payload.get("facturacionAprobada")) ? "facturacion aprobada" : "facturacion rechazada";
            case "Task_SUS_Confirmar", "Activity_0y09fv9", "Activity_18pot8y", "Activity_0rz6wof", "Activity_1k67waf" -> Boolean.TRUE.equals(payload.get("suspensionConfirmada")) ? "esperando pago" : "suspension no aplica";
            case "Task_SUS_Reconexion", "Activity_03uyqqo", "Activity_1j9we9p" -> Boolean.TRUE.equals(payload.get("reconexionConfirmada")) ? "reconexion finalizada" : "reconexion pendiente";
            default -> null;
        };

        if (estado == null) {
            return;
        }

        try {
            jdbcTemplate.update("""
                    update solicitud
                    set estado = ?, funcionario_responsable = ?, observaciones = ?
                    where id = ?
                    """,
                    estado,
                    payload.getOrDefault("funcionarioResponsable", "centralSys"),
                    payload.getOrDefault("observacionesCentralSys", "Actualizado desde tarea interna"),
                    solicitudId);
        } catch (Exception ignored) {
            // Algunas instancias son internas y no tienen fila asociada en solicitud.
        }
    }

    private void putIfMissing(Map<String, Object> map, String key, Object value) {
        if (!map.containsKey(key) && value != null) {
            map.put(key, value);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object value) {
        if (value instanceof Map<?, ?> raw) {
            Map<String, Object> map = new HashMap<>();
            raw.forEach((k, v) -> map.put(String.valueOf(k), v));
            return map;
        }
        return Map.of();
    }

    private Object readCamundaValue(Map<String, Object> variables, String name, Object fallback) {
        Object item = variables.get(name);
        if (item instanceof Map<?, ?> map && map.containsKey("value")) {
            return map.get("value");
        }
        return item == null ? fallback : item;
    }

    private Long toLong(Object value) {
        if (value == null) return null;
        if (value instanceof Number number) return number.longValue();
        try {
            return Long.valueOf(String.valueOf(value));
        } catch (Exception ignored) {
            return null;
        }
    }

    private Map<String, Object> toCamundaVariables(Map<String, Object> variables) {
        Map<String, Object> result = new HashMap<>();
        if (variables == null) {
            return result;
        }
        variables.forEach((key, value) -> {
            Map<String, Object> typed = new HashMap<>();
            typed.put("value", value);
            result.put(key, typed);
        });
        return result;
    }

    private ResponseStatusException camundaException(String context, RestClientResponseException ex) {
        String details = ex.getResponseBodyAsString();
        if (details == null || details.isBlank()) {
            details = ex.getStatusText();
        }
        return new ResponseStatusException(
                HttpStatus.BAD_GATEWAY,
                context + ". Detalle técnico: " + sanitize(details)
        );
    }

    private String sanitize(String details) {
        return details == null ? "sin detalle" : details.replaceAll("\\s+", " ").trim();
    }
}
