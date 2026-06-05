package com.proyecto.gasCorocora.service;

import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;

import java.time.LocalDateTime;

/** Implementación por Java Class referenciada directamente desde BPMN con camunda:class. */
public class AuditarProcesoDelegate implements JavaDelegate {
    @Override
    public void execute(DelegateExecution execution) {
        execution.setVariable("ultimaAuditoria", LocalDateTime.now().toString());
        execution.setVariable("auditoria", "Proceso " + execution.getProcessDefinitionId()
                + " auditado en instancia " + execution.getProcessInstanceId());
    }
}
