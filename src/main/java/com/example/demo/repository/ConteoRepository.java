package com.example.demo.repository;

import com.example.demo.model.Conteo;
import com.example.demo.model.EstadoConteo;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ConteoRepository extends JpaRepository<Conteo, Long> {

    List<Conteo> findAllByOrderByIdDesc();

    boolean existsByEstado(EstadoConteo estado);

    /** Bloquea el conteo para que no se guarde ni se apruebe dos veces a la vez. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Conteo c WHERE c.id = :id")
    Optional<Conteo> bloquear(@Param("id") Long id);
}
