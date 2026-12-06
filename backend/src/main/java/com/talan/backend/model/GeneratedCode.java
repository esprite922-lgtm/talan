package com.talan.backend.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "generated_codes")
public class GeneratedCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(columnDefinition = "TEXT")
    private String terraformCode;

    @Column(columnDefinition = "TEXT")
    private String kubernetesYaml;

    @Column(columnDefinition = "TEXT")
    private String resourcesJson;

    @Column(name = "cost_estimate_json", columnDefinition = "TEXT")
    private String costEstimateJson;

    @Column(name = "generated_at", nullable = false)
    private LocalDateTime generatedAt = LocalDateTime.now();

    @OneToOne
    @JoinColumn(name = "request_id", nullable = false)
    private InfrastructureRequest request;

    public GeneratedCode() {
    }

    public GeneratedCode(String terraformCode, String kubernetesYaml, String resourcesJson, InfrastructureRequest request) {
        this.terraformCode = terraformCode;
        this.kubernetesYaml = kubernetesYaml;
        this.resourcesJson = resourcesJson;
        this.request = request;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTerraformCode() {
        return terraformCode;
    }

    public void setTerraformCode(String terraformCode) {
        this.terraformCode = terraformCode;
    }

    public String getKubernetesYaml() {
        return kubernetesYaml;
    }

    public void setKubernetesYaml(String kubernetesYaml) {
        this.kubernetesYaml = kubernetesYaml;
    }

    public String getResourcesJson() {
        return resourcesJson;
    }

    public void setResourcesJson(String resourcesJson) {
        this.resourcesJson = resourcesJson;
    }

    public String getCostEstimateJson() {
        return costEstimateJson;
    }

    public void setCostEstimateJson(String costEstimateJson) {
        this.costEstimateJson = costEstimateJson;
    }

    public LocalDateTime getGeneratedAt() {
        return generatedAt;
    }

    public void setGeneratedAt(LocalDateTime generatedAt) {
        this.generatedAt = generatedAt;
    }

    public InfrastructureRequest getRequest() {
        return request;
    }

    public void setRequest(InfrastructureRequest request) {
        this.request = request;
    }
}