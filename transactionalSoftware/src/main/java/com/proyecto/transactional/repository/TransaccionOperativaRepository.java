package com.proyecto.transactional.repository;

import com.proyecto.transactional.model.TransaccionOperativa;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TransaccionOperativaRepository extends JpaRepository<TransaccionOperativa, Long> {
    List<TransaccionOperativa> findByProcessInstanceIdOrderByFechaCreacionDesc(String processInstanceId);
    List<TransaccionOperativa> findByIdContratoOrderByFechaCreacionDesc(Long idContrato);
}
