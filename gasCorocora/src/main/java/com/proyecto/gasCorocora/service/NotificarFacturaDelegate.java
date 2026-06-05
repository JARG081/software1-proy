package com.proyecto.gasCorocora.service;

import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.springframework.stereotype.Component;

@Component("notificarFacturaDelegate")
public class NotificarFacturaDelegate implements JavaDelegate {
    @Override
    public void execute(DelegateExecution execution) {
        execution.setVariable("facturaNotificada", true);
        execution.setVariable("mensajeFactura", "Factura generada/notificada para contrato " + execution.getVariable("idContrato"));
    }
}
