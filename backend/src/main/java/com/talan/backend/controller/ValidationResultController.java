package com.talan.backend;

import com.talan.backend.model.GeneratedCode;
import com.talan.backend.model.ValidationResult;
import com.talan.backend.repository.GeneratedCodeRepository;
import com.talan.backend.repository.ValidationResultRepository;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/validation-results")
@CrossOrigin(origins = "http://localhost:4200")
public class ValidationResultController {

    private final ValidationResultRepository validationResultRepository;
    private final GeneratedCodeRepository generatedCodeRepository;

    public ValidationResultController(ValidationResultRepository validationResultRepository,
                                      GeneratedCodeRepository generatedCodeRepository) {
        this.validationResultRepository = validationResultRepository;
        this.generatedCodeRepository = generatedCodeRepository;
    }

    @PostMapping
    public ValidationResult createValidationResult(@RequestBody Map<String, Object> body) {
        Long generatedCodeId = Long.valueOf(body.get("generatedCodeId").toString());
        String tool = (String) body.get("tool");
        Boolean passed = (Boolean) body.get("passed");
        String issues = (String) body.get("issues");

        GeneratedCode code = generatedCodeRepository.findById(generatedCodeId)
                .orElseThrow(() -> new RuntimeException("Code généré introuvable"));

        ValidationResult result = new ValidationResult(tool, passed, issues, code);
        return validationResultRepository.save(result);
    }

    @GetMapping
    public List<ValidationResult> getAllValidationResults() {
        return validationResultRepository.findAll();
    }
}