package com.talan.backend.controller;

import com.talan.backend.model.GeneratedCode;
import com.talan.backend.model.InfrastructureRequest;
import com.talan.backend.repository.GeneratedCodeRepository;
import com.talan.backend.repository.InfrastructureRequestRepository;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/generated-codes")
@CrossOrigin(origins = "http://localhost:4200")
public class GeneratedCodeController {

    private final GeneratedCodeRepository generatedCodeRepository;
    private final InfrastructureRequestRepository requestRepository;

    public GeneratedCodeController(GeneratedCodeRepository generatedCodeRepository,
                                   InfrastructureRequestRepository requestRepository) {
        this.generatedCodeRepository = generatedCodeRepository;
        this.requestRepository = requestRepository;
    }

    @PostMapping
    public GeneratedCode createGeneratedCode(@RequestBody Map<String, Object> body) {
        Long requestId = Long.valueOf(body.get("requestId").toString());
        String terraformCode = (String) body.get("terraformCode");
        String kubernetesYaml = (String) body.get("kubernetesYaml");

        InfrastructureRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new RuntimeException("Demande introuvable"));

        GeneratedCode code = new GeneratedCode(terraformCode, kubernetesYaml, "", request);
        return generatedCodeRepository.save(code);
    }

    @GetMapping
    public List<GeneratedCode> getAllGeneratedCodes() {
        return generatedCodeRepository.findAll();
    }
}