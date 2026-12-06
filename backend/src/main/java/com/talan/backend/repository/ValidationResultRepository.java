package com.talan.backend.repository;

import com.talan.backend.model.ValidationResult;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ValidationResultRepository extends JpaRepository<ValidationResult, Long> {
    List<ValidationResult> findByGeneratedCodeId(Long generatedCodeId);
}