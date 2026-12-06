package com.talan.backend.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "deployments")
public class Deployment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String status = "IN_PROGRESS"; // IN_PROGRESS, SUCCESS, FAILED, ROLLED_BACK

    @Column(name = "aws_resource_ids", columnDefinition = "TEXT")
    private String awsResourceIds;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt = LocalDateTime.now();

    @Column(name = "finished_at")
    private LocalDateTime finishedAt;

    @OneToOne
    @JoinColumn(name = "generated_code_id", nullable = false)
    private GeneratedCode generatedCode;

    public Deployment() {
    }

    public Deployment(GeneratedCode generatedCode) {
        this.generatedCode = generatedCode;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getAwsResourceIds() {
        return awsResourceIds;
    }

    public void setAwsResourceIds(String awsResourceIds) {
        this.awsResourceIds = awsResourceIds;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(LocalDateTime startedAt) {
        this.startedAt = startedAt;
    }

    public LocalDateTime getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(LocalDateTime finishedAt) {
        this.finishedAt = finishedAt;
    }

    public GeneratedCode getGeneratedCode() {
        return generatedCode;
    }

    public void setGeneratedCode(GeneratedCode generatedCode) {
        this.generatedCode = generatedCode;
    }
}
