package com.proyecto.transactional.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.proyecto.transactional.model.TransaccionOperativa;
import com.proyecto.transactional.repository.TransaccionOperativaRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class TransactionalService {

    private final TransaccionOperativaRepository repository;
    private final ObjectMapper objectMapper;

    public TransactionalService(TransaccionOperativaRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public TransaccionOperativa crearOrden(Map<String, Object> payload) {
        TransaccionOperativa tx = base(payload);
        tx.setTipo(String.valueOf(payload.getOrDefault("tipoOrden", "ORDEN_TECNICA")));
        tx.setEstado("CREADA");
        tx.setValor(number(payload.get("cargoConexion")));
        tx.setDetalle(json(payload));
        return repository.save(tx);
    }

    public TransaccionOperativa generarFactura(Map<String, Object> payload) {
        TransaccionOperativa tx = base(payload);
        tx.setTipo("FACTURA");
        tx.setEstado("GENERADA");
        Double valorBase = number(payload.get("valorBaseFactura"));
        Double consumo = number(payload.get("consumo"));
        Double tarifa = number(payload.get("tarifa"));
        tx.setValor(valorBase != null ? valorBase : (consumo == null || tarifa == null ? 0D : consumo * tarifa));
        tx.setDetalle(json(payload));
        return repository.save(tx);
    }

    public TransaccionOperativa confirmarPago(Map<String, Object> payload) {
        TransaccionOperativa tx = base(payload);
        tx.setTipo("PAGO");
        tx.setEstado("CONFIRMADO");
        tx.setValor(number(payload.getOrDefault("valorPagado", payload.get("valor"))));
        tx.setDetalle(json(payload));
        return repository.save(tx);
    }

    public Map<String, Object> lecturaContrato(Long idContrato) {
        double consumo = 120 + (idContrato == null ? 0 : idContrato % 30);
        return Map.of(
                "idContrato", idContrato == null ? 0 : idContrato,
                "consumo", consumo,
                "tarifa", 2100,
                "tipoLectura", "AUTOMATICA"
        );
    }

    public List<TransaccionOperativa> listarPorProceso(String processInstanceId) {
        return repository.findByProcessInstanceIdOrderByFechaCreacionDesc(processInstanceId);
    }

    public List<TransaccionOperativa> listarPorContrato(Long idContrato) {
        return repository.findByIdContratoOrderByFechaCreacionDesc(idContrato);
    }

    private TransaccionOperativa base(Map<String, Object> payload) {
        TransaccionOperativa tx = new TransaccionOperativa();
        Object processInstanceId = payload.get("processInstanceId");
        if (processInstanceId != null) {
            tx.setProcessInstanceId(String.valueOf(processInstanceId));
        }
        Object contrato = payload.getOrDefault("idContrato", payload.get("contratoId"));
        if (contrato != null) {
            tx.setIdContrato(Long.valueOf(String.valueOf(contrato)));
        }
        return tx;
    }

    private Double number(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        try {
            return Double.valueOf(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String json(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            return String.valueOf(payload);
        }
    }
}
