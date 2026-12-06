package com.talan.backend.repository;

import com.talan.backend.model.InfrastructureRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface InfrastructureRequestRepository extends JpaRepository<InfrastructureRequest, Long> {
    List<InfrastructureRequest> findByUserId(Long userId);
}