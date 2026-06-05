package com.proyecto.gasCorocora.service;

import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component("registrarSolicitudDelegate")
public class RegistrarSolicitudDelegate implements JavaDelegate {
    @Override
    public void execute(DelegateExecution execution) {
        execution.setVariable("estadoProceso", "RADICADA_EN_BPM");
        execution.setVariable("fechaRadicacionBpm", LocalDateTime.now().toString());
        execution.setVariable("processInstanceId", execution.getProcessInstanceId());

        if (execution.getVariable("distanciaRed") == null) {
            execution.setVariable("distanciaRed", 30D);
        }
        if (execution.getVariable("condicionesSeguridad") == null) {
            execution.setVariable("condicionesSeguridad", "Aceptables");
        }
        if (execution.getVariable("costoBase") == null) {
            execution.setVariable("costoBase", 1200000D);
        }
        if (execution.getVariable("estrato") == null) {
            execution.setVariable("estrato", 3);
        }
    }
}
