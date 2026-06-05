package proye.soft1.cliente.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

@Service
public class CamundaClientService {

    private final RestTemplate restTemplate;
    private final String camundaUrl;

    public CamundaClientService(RestTemplate restTemplate,
                                @Value("${camunda.url:http://bpmengine:9000/engine-rest/}") String camundaUrl) {
        this.restTemplate = restTemplate;
        this.camundaUrl = camundaUrl.endsWith("/") ? camundaUrl : camundaUrl + "/";
    }

    public Map<String, Object> startProcess(String processKey, Map<String, Object> variables) {
        Map<String, Object> body = new HashMap<>();
        body.put("variables", toCamundaVariables(variables));
        Object response = restTemplate.postForObject(
                camundaUrl + "process-definition/key/" + processKey + "/start",
                body,
                Object.class
        );
        if (response instanceof Map<?, ?> map) {
            Map<String, Object> typed = new HashMap<>();
            map.forEach((k, v) -> typed.put(String.valueOf(k), v));
            return typed;
        }
        return Map.of("response", response);
    }

    public Map<String, Object> correlateMessage(String messageName, String processInstanceId, Map<String, Object> variables) {
        Map<String, Object> body = new HashMap<>();
        body.put("messageName", messageName);
        body.put("processInstanceId", processInstanceId);
        body.put("processVariables", toCamundaVariables(variables));
        Object response = restTemplate.postForObject(camundaUrl + "message", body, Object.class);
        return Map.of("messageName", messageName, "processInstanceId", processInstanceId, "response", response == null ? "correlated" : response);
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
}
