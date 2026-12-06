package com.talan.backend.repository;

import com.talan.backend.model.GeneratedCode;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface GeneratedCodeRepository extends JpaRepository<GeneratedCode, Long> {
    Optional<GeneratedCode> findByRequestId(Long requestId);
}