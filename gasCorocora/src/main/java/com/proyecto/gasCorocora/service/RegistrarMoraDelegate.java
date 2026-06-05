package com.proyecto.gasCorocora.service;

import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component("registrarMoraDelegate")
public class RegistrarMoraDelegate implements JavaDelegate {

    @Override
    public void execute(DelegateExecution execution) {
        String idContrato = String.valueOf(execution.getVariable("idContrato"));
        int diasMora = toInt(execution.getVariable("diasMora"), 0);
        int montoDeuda = toInt(execution.getVariable("montoDeuda"), 0);

        Map<String, Object> mora = new HashMap<>();
        mora.put("idContrato", idContrato);
        mora.put("diasMora", diasMora);
        mora.put("montoDeuda", montoDeuda);
        mora.put("estado", "MORA_REGISTRADA");

        execution.setVariable("moraRegistrada", mora);
        execution.setVariable("estadoProceso", "MORA_REGISTRADA");
    }

    private int toInt(Object value, int defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
    }
}
