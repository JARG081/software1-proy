package com.proyecto.gasCorocora.service;

import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.springframework.stereotype.Component;

@Component("notificarMoraDelegate")
public class NotificarMoraDelegate implements JavaDelegate {
    @Override
    public void execute(DelegateExecution execution) {
        execution.setVariable("moraNotificada", true);
        execution.setVariable("mensajeMora", "Notificación de mora emitida para contrato " + execution.getVariable("idContrato"));
    }
}
