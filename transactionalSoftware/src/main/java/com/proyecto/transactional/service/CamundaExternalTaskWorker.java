package com.proyecto.transactional.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
@ConditionalOnProperty(name = "external-worker.enabled", havingValue = "true", matchIfMissing = true)
public class CamundaExternalTaskWorker {

    private final RestTemplate restTemplate;
    private final TransactionalService transactionalService;
    private final String camundaUrl;
    private final String workerId;
    private final String topic;

    public CamundaExternalTaskWorker(RestTemplate restTemplate,
                                     TransactionalService transactionalService,
                                     @Value("${camunda.url}") String camundaUrl,
                                     @Value("${external-worker.worker-id}") String workerId,
                                     @Value("${external-worker.topic.generar-factura}") String topic) {
        this.restTemplate = restTemplate;
        this.transactionalService = transactionalService;
        this.camundaUrl = camundaUrl.endsWith("/") ? camundaUrl : camundaUrl + "/";
        this.workerId = workerId;
        this.topic = topic;
    }

    @Scheduled(fixedDelay = 5000, initialDelay = 8000)
    public void fetchAndLock() {
        Map<String, Object> request = new HashMap<>();
        request.put("workerId", workerId);
        request.put("maxTasks", 3);
        request.put("usePriority", true);
        request.put("topics", List.of(Map.of(
                "topicName", topic,
                "lockDuration", 20000,
                "variables", List.of("idContrato", "consumo", "tarifa", "valorBaseFactura")
        )));

        try {
            List<?> tasks = restTemplate.postForObject(camundaUrl + "external-task/fetchAndLock", request, List.class);
            if (tasks == null || tasks.isEmpty()) {
                return;
            }
            for (Object taskObject : tasks) {
                processTask((Map<String, Object>) taskObject);
            }
        } catch (Exception ignored) {
            // El worker puede iniciar antes que Camunda. Se reintentará por programación.
        }
    }

    private void processTask(Map<String, Object> task) {
        String externalTaskId = String.valueOf(task.get("id"));
        String processInstanceId = String.valueOf(task.get("processInstanceId"));
        Map<String, Object> variables = normalizeVariables((Map<String, Object>) task.get("variables"));
        variables.put("processInstanceId", processInstanceId);

        try {
            var factura = transactionalService.generarFactura(variables);
            Map<String, Object> completeBody = new HashMap<>();
            completeBody.put("workerId", workerId);
            completeBody.put("variables", Map.of(
                    "facturaId", typed(factura.getId()),
                    "facturaGenerada", typed(true),
                    "valorFactura", typed(factura.getValor())
            ));
            restTemplate.postForObject(camundaUrl + "external-task/" + externalTaskId + "/complete", completeBody, Void.class);
        } catch (Exception ex) {
            Map<String, Object> failureBody = new HashMap<>();
            failureBody.put("workerId", workerId);
            failureBody.put("errorMessage", ex.getMessage());
            failureBody.put("retries", 1);
            failureBody.put("retryTimeout", 10000);
            restTemplate.postForObject(camundaUrl + "external-task/" + externalTaskId + "/failure", failureBody, Void.class);
        }
    }

    private Map<String, Object> normalizeVariables(Map<String, Object> camundaVariables) {
        Map<String, Object> result = new HashMap<>();
        if (camundaVariables == null) {
            return result;
        }
        camundaVariables.forEach((key, value) -> {
            if (value instanceof Map<?, ?> map && map.containsKey("value")) {
                result.put(key, map.get("value"));
            }
        });
        return result;
    }

    private Map<String, Object> typed(Object value) {
        Map<String, Object> result = new HashMap<>();
        result.put("value", value);
        return result;
    }
}
