package com.talan.backend.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "validation_results")
public class ValidationResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String tool; // "tflint" ou "checkov"

    @Column(nullable = false)
    private Boolean passed;

    @Column(columnDefinition = "TEXT")
    private String issues;

    @Column(name = "checked_at", nullable = false)
    private LocalDateTime checkedAt = LocalDateTime.now();

    @ManyToOne
    @JoinColumn(name = "generated_code_id", nullable = false)
    private GeneratedCode generatedCode;

    public ValidationResult() {
    }

    public ValidationResult(String tool, Boolean passed, String issues, GeneratedCode generatedCode) {
        this.tool = tool;
        this.passed = passed;
        this.issues = issues;
        this.generatedCode = generatedCode;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTool() {
        return tool;
    }

    public void setTool(String tool) {
        this.tool = tool;
    }

    public Boolean getPassed() {
        return passed;
    }

    public void setPassed(Boolean passed) {
        this.passed = passed;
    }

    public String getIssues() {
        return issues;
    }

    public void setIssues(String issues) {
        this.issues = issues;
    }

    public LocalDateTime getCheckedAt() {
        return checkedAt;
    }

    public void setCheckedAt(LocalDateTime checkedAt) {
        this.checkedAt = checkedAt;
    }

    public GeneratedCode getGeneratedCode() {
        return generatedCode;
    }

    public void setGeneratedCode(GeneratedCode generatedCode) {
        this.generatedCode = generatedCode;
    }
}