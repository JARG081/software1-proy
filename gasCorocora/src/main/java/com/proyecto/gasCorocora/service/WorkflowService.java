package com.proyecto.gasCorocora.service;

import org.camunda.bpm.engine.RuntimeService;
import org.camunda.bpm.engine.TaskService;
import org.camunda.bpm.engine.runtime.MessageCorrelationResult;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.camunda.bpm.engine.task.Task;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class WorkflowService {

    public static final String DEFAULT_PROCESS_DEFINITION_KEY = "nuevo_cliente_gas";

    private final RuntimeService runtimeService;
    private final TaskService taskService;

    public WorkflowService(RuntimeService runtimeService, TaskService taskService) {
        this.runtimeService = runtimeService;
        this.taskService = taskService;
    }

    public Map<String, Object> startProcess(Map<String, Object> variables) {
        return startProcess(DEFAULT_PROCESS_DEFINITION_KEY, variables);
    }

    public Map<String, Object> startProcess(String processDefinitionKey, Map<String, Object> variables) {
        ProcessInstance instance = runtimeService.startProcessInstanceByKey(processDefinitionKey, safeVariables(variables));
        return describe(instance.getProcessInstanceId(), processDefinitionKey);
    }

    public Map<String, Object> completeCurrentTask(String processInstanceId, Map<String, Object> variables) {
        Map<String, Object> mergedVariables = new HashMap<>(getVariables(processInstanceId));
        mergedVariables.putAll(safeVariables(variables));

        Task task = findCurrentTaskWithRetry(processInstanceId);
        if (task != null) {
            taskService.complete(task.getId(), mergedVariables);
        }
        return describe(processInstanceId, null);
    }

    public Map<String, Object> correlateMessage(String messageName, String processInstanceId, Map<String, Object> variables) {
        MessageCorrelationResult result = runtimeService
                .createMessageCorrelation(messageName)
                .processInstanceId(processInstanceId)
                .setVariables(safeVariables(variables))
                .correlateWithResult();

        Map<String, Object> response = new HashMap<>();
        response.put("messageName", messageName);
        response.put("processInstanceId", processInstanceId);
        response.put("resultType", result.getResultType().name());
        response.put("state", describe(processInstanceId, null));
        return response;
    }

    public Map<String, Object> describe(String processInstanceId) {
        return describe(processInstanceId, null);
    }

    public Map<String, Object> describe(String processInstanceId, String processDefinitionKey) {
        Map<String, Object> state = new HashMap<>();
        state.put("processDefinitionKey", processDefinitionKey == null ? "AUTO" : processDefinitionKey);
        state.put("processInstanceId", processInstanceId);
        state.put("variables", getVariables(processInstanceId));

        Task task = findCurrentTaskWithRetry(processInstanceId);
        if (task != null) {
            state.put("currentTaskId", task.getId());
            state.put("currentTaskName", task.getName());
            state.put("assignee", task.getAssignee());
            state.put("state", "RUNNING");
        } else {
            state.put("currentTaskId", null);
            state.put("currentTaskName", null);
            state.put("assignee", null);
            state.put("state", "FINISHED_OR_WAITING_MESSAGE");
        }
        return state;
    }

    public Map<String, Object> getVariables(String processInstanceId) {
        try {
            return new HashMap<>(runtimeService.getVariables(processInstanceId));
        } catch (Exception ignored) {
            return new HashMap<>();
        }
    }

    public Optional<Task> findCurrentTask(String processInstanceId) {
        return Optional.ofNullable(taskService.createTaskQuery()
                .processInstanceId(processInstanceId)
                .active()
                .singleResult());
    }

    private Task findCurrentTaskWithRetry(String processInstanceId) {
        for (int attempt = 0; attempt < 5; attempt++) {
            Task task = findCurrentTask(processInstanceId).orElse(null);
            if (task != null) {
                return task;
            }
            try {
                Thread.sleep(150);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return findCurrentTask(processInstanceId).orElse(null);
    }

    private Map<String, Object> safeVariables(Map<String, Object> variables) {
        return variables == null ? new HashMap<>() : new HashMap<>(variables);
    }
}
