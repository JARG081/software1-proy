package com.proyecto.gasCorocora.service;

import org.springframework.stereotype.Component;

@Component("gasRules")
public class GasRules {

    /**
     * Método público usado desde BPMN con camunda:expression.
     * Ejemplo en el modelo: ${gasRules.calcularCargoConexion(costoBase, estrato)}
     */
    public long calcularCargoConexion(Number costoBase, Number estrato) {
        double base = costoBase == null ? 0D : costoBase.doubleValue();
        int e = estrato == null ? 3 : estrato.intValue();
        double factorSubsidio = switch (e) {
            case 1 -> 0.60;
            case 2 -> 0.40;
            case 3 -> 0.15;
            default -> 0.0;
        };
        return Math.round(base - (base * factorSubsidio));
    }

    public boolean requiereRevisionManual(Number consumo) {
        return consumo != null && consumo.doubleValue() > 500D;
    }
}
