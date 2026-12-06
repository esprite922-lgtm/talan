package com.talan.backend.controller;

import com.talan.backend.model.Deployment;
import com.talan.backend.model.GeneratedCode;
import com.talan.backend.model.ValidationResult;
import com.talan.backend.repository.DeploymentRepository;
import com.talan.backend.repository.GeneratedCodeRepository;
import com.talan.backend.repository.ValidationResultRepository;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/deployments")
@CrossOrigin(origins = "http://localhost:4200")
public class DeploymentController {

    private final DeploymentRepository deploymentRepository;
    private final GeneratedCodeRepository generatedCodeRepository;
    private final ValidationResultRepository validationResultRepository;

    public DeploymentController(DeploymentRepository deploymentRepository,
                                GeneratedCodeRepository generatedCodeRepository,
                                ValidationResultRepository validationResultRepository) {
        this.deploymentRepository = deploymentRepository;
        this.generatedCodeRepository = generatedCodeRepository;
        this.validationResultRepository = validationResultRepository;
    }

    @PostMapping
    public Deployment createDeployment(@RequestBody Map<String, Object> body) {
        Long generatedCodeId = Long.valueOf(body.get("generatedCodeId").toString());

        GeneratedCode code = generatedCodeRepository.findById(generatedCodeId)
                .orElseThrow(() -> new RuntimeException("Code généré introuvable"));

        List<ValidationResult> results = validationResultRepository.findByGeneratedCodeId(generatedCodeId);

        if (results.isEmpty()) {
            throw new RuntimeException("Impossible de déployer : aucune validation n'a été effectuée sur ce code");
        }

        boolean allPassed = results.stream().allMatch(ValidationResult::getPassed);
        if (!allPassed) {
            throw new RuntimeException("Impossible de déployer : la validation a échoué pour ce code");
        }

        Deployment deployment = new Deployment(code);
        return deploymentRepository.save(deployment);
    }

    @GetMapping
    public List<Deployment> getAllDeployments() {
        return deploymentRepository.findAll();
    }
}