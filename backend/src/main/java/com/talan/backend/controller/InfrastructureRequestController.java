package com.talan.backend.controller;

import com.talan.backend.model.GeneratedCode;
import com.talan.backend.model.InfrastructureRequest;
import com.talan.backend.model.User;
import com.talan.backend.model.ValidationResult;
import com.talan.backend.repository.GeneratedCodeRepository;
import com.talan.backend.repository.InfrastructureRequestRepository;
import com.talan.backend.repository.UserRepository;
import com.talan.backend.repository.ValidationResultRepository;
import com.talan.backend.service.AiGenerationService;
import com.talan.backend.service.AiQuotaExceededException;
import com.talan.backend.service.ValidationService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.ObjectMapper;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@RestController
@RequestMapping("/api/requests")
@CrossOrigin(origins = "http://localhost:4200")
public class InfrastructureRequestController {

    private final InfrastructureRequestRepository requestRepository;
    private final UserRepository userRepository;
    private final GeneratedCodeRepository generatedCodeRepository;
    private final ValidationResultRepository validationResultRepository;
    private final AiGenerationService aiGenerationService;
    private final ValidationService validationService;

    // Pool dédié à l'exécution du pipeline de génération en arrière-plan (déclenché
    // par la connexion SSE). Simple newCachedThreadPool pour un projet de cette taille ;
    // en prod on utiliserait un pool borné (ThreadPoolTaskExecutor) pour éviter un
    // emballement si beaucoup de générations tournent en parallèle.
    private final ExecutorService pipelineExecutor = Executors.newCachedThreadPool();

    public InfrastructureRequestController(InfrastructureRequestRepository requestRepository,
                                           UserRepository userRepository,
                                           GeneratedCodeRepository generatedCodeRepository,
                                           ValidationResultRepository validationResultRepository,
                                           AiGenerationService aiGenerationService,
                                           ValidationService validationService) {
        this.requestRepository = requestRepository;
        this.userRepository = userRepository;
        this.generatedCodeRepository = generatedCodeRepository;
        this.validationResultRepository = validationResultRepository;
        this.aiGenerationService = aiGenerationService;
        this.validationService = validationService;
    }

    /**
     * Crée la demande et sauvegarde immédiatement une ligne en base avec le statut
     * GENERATING — ne lance PAS le pipeline IA. Le frontend doit ensuite ouvrir une
     * connexion SSE sur GET /{id}/stream pour déclencher la génération et suivre sa
     * progression en direct.
     */
    @SuppressWarnings("unchecked")
    @PostMapping
    public Map<String, Object> createRequest(@RequestBody Map<String, Object> body) {
        String rawDescription = (String) body.get("description");
        Long userId = Long.valueOf(body.get("userId").toString());
        Map<String, Object> filters = (Map<String, Object>) body.get("filters");

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("Utilisateur introuvable"));

        String description = buildEnrichedDescription(rawDescription, filters);

        InfrastructureRequest request = new InfrastructureRequest(description, user);
        request.setStatus("GENERATING");

        if (filters != null && !filters.isEmpty()) {
            try {
                request.setFiltersJson(new ObjectMapper().writeValueAsString(filters));
            } catch (Exception e) {
                System.err.println("Impossible de sérialiser les filtres : " + e.getMessage());
            }
        }

        request = requestRepository.save(request);

        return Map.of("id", request.getId(), "description", request.getDescription());
    }

    /**
     * Flux SSE : exécute le pipeline de génération en arrière-plan et pousse un
     * événement "step" à chaque étape (architecture, génération, sécurité, coût,
     * validation), puis un événement final "done" avec le résultat complet — au
     * même format que l'ancienne réponse synchrone du POST, pour ne rien casser
     * côté consommateurs de ces champs.
     */
    @GetMapping(value = "/{id}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamGeneration(@PathVariable Long id) {
        SseEmitter emitter = new SseEmitter(0L); // pas de timeout : la génération peut prendre 30-60s+

        InfrastructureRequest request = requestRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Demande introuvable"));

        pipelineExecutor.execute(() -> runPipeline(request, emitter));

        return emitter;
    }

    private void sendEvent(SseEmitter emitter, String name, Object data) {
        try {
            emitter.send(SseEmitter.event().name(name).data(data, MediaType.APPLICATION_JSON));
        } catch (IOException e) {
            emitter.completeWithError(e);
        }
    }

    private void runPipeline(InfrastructureRequest request, SseEmitter emitter) {
        String description = request.getDescription();

        String terraformCode = null;
        String resourcesJson = "[]";
        String explanation = "";
        String securityIssues = "[]";
        boolean securityPassed = true;
        boolean wasAutoFixed = false;
        boolean tflintPassed = true;
        boolean checkovPassed = true;
        String tflintIssues = "[]";
        String checkovIssues = "[]";
        String architectureAnalysis = "";
        String costEstimateJson = null;
        String errorMessage = null;

        try {
            sendEvent(emitter, "step", Map.of("step", "architecture", "status", "running"));
            architectureAnalysis = aiGenerationService.analyzeArchitecture(description);
            request.setArchitectureAnalysis(architectureAnalysis);
            sendEvent(emitter, "step", Map.of("step", "architecture", "status", "done"));

            sendEvent(emitter, "step", Map.of("step", "generation", "status", "running"));
            AiGenerationService.GenerationResult result =
                    aiGenerationService.generateInfrastructure(description, architectureAnalysis);

            if (result.terraformCode == null) {
                request.setStatus("UNCLEAR");
                sendEvent(emitter, "step", Map.of("step", "generation", "status", "unclear"));
            } else {
                String currentCode = result.terraformCode;
                explanation = result.explanation;
                resourcesJson = result.resourcesJson;
                sendEvent(emitter, "step", Map.of("step", "generation", "status", "done"));

                sendEvent(emitter, "step", Map.of("step", "security", "status", "running"));
                securityIssues = aiGenerationService.analyzeSecurity(currentCode);

                if (hasSeriousIssues(securityIssues)) {
                    sendEvent(emitter, "step", Map.of("step", "security", "status", "fixing"));
                    String fixedCode = aiGenerationService.fixSecurityIssues(currentCode, securityIssues);
                    if (fixedCode != null && !fixedCode.isBlank()) {
                        currentCode = fixedCode;
                        wasAutoFixed = true;
                        securityIssues = aiGenerationService.analyzeSecurity(currentCode);
                    }
                }

                securityPassed = !hasSeriousIssues(securityIssues);
                terraformCode = currentCode;
                sendEvent(emitter, "step", Map.of("step", "security", "status", "done", "passed", securityPassed));

                GeneratedCode generatedCode = new GeneratedCode(terraformCode, "", resourcesJson, request);
                generatedCode = generatedCodeRepository.save(generatedCode);

                ValidationResult securityReview = new ValidationResult(
                        "gemini-security-agent", securityPassed, securityIssues, generatedCode);
                validationResultRepository.save(securityReview);

                sendEvent(emitter, "step", Map.of("step", "cost", "status", "running"));
                try {
                    costEstimateJson = aiGenerationService.estimateCost(terraformCode, resourcesJson);
                    generatedCode.setCostEstimateJson(costEstimateJson);
                    generatedCode = generatedCodeRepository.save(generatedCode);
                    sendEvent(emitter, "step", Map.of("step", "cost", "status", "done"));
                } catch (Exception e) {
                    System.err.println("Erreur estimation de coût : " + e.getMessage());
                    sendEvent(emitter, "step", Map.of("step", "cost", "status", "skipped"));
                }

                sendEvent(emitter, "step", Map.of("step", "validation", "status", "running"));
                try {
                    File tfDir = validationService.writeTerraformFile(generatedCode.getId(), terraformCode);

                    ValidationService.ToolResult tflintResult = validationService.runTflint(tfDir);
                    tflintPassed = tflintResult.passed;
                    tflintIssues = tflintResult.issuesJson;
                    validationResultRepository.save(new ValidationResult(
                            "tflint", tflintPassed, tflintIssues, generatedCode));

                    ValidationService.ToolResult checkovResult = validationService.runCheckov(tfDir);
                    checkovPassed = checkovResult.passed;
                    checkovIssues = checkovResult.issuesJson;
                    validationResultRepository.save(new ValidationResult(
                            "checkov", checkovPassed, checkovIssues, generatedCode));

                    sendEvent(emitter, "step", Map.of("step", "validation", "status", "done"));
                } catch (Exception e) {
                    System.err.println("Erreur validation tflint/checkov : " + e.getMessage());
                    sendEvent(emitter, "step", Map.of("step", "validation", "status", "skipped"));
                }

                request.setStatus("GENERATED");
            }
        } catch (AiQuotaExceededException e) {
            request.setStatus("QUOTA_EXCEEDED");
            errorMessage = e.getMessage();
            System.err.println("Quota IA journalier atteint : " + e.getMessage());
        } catch (Exception e) {
            request.setStatus("FAILED");
            errorMessage = "Une erreur est survenue pendant la génération.";
            System.err.println("Erreur génération IA");
            e.printStackTrace();
        }

        request = requestRepository.save(request);

        Map<String, Object> response = new java.util.HashMap<>();
        response.put("id", request.getId());
        response.put("description", request.getDescription());
        response.put("status", request.getStatus());
        response.put("terraformCode", terraformCode);
        response.put("resourcesJson", resourcesJson);
        response.put("explanation", explanation);
        response.put("securityIssues", securityIssues);
        response.put("securityPassed", securityPassed);
        response.put("wasAutoFixed", wasAutoFixed);
        response.put("tflintPassed", tflintPassed);
        response.put("tflintIssues", tflintIssues);
        response.put("checkovPassed", checkovPassed);
        response.put("checkovIssues", checkovIssues);
        response.put("architectureAnalysis", architectureAnalysis);
        response.put("filtersJson", request.getFiltersJson());
        response.put("costEstimateJson", costEstimateJson);
        response.put("errorMessage", errorMessage);

        sendEvent(emitter, "done", response);
        emitter.complete();
    }

    /**
     * Fusionne les filtres du wizard (type d'app, base de données, trafic, contraintes)
     * avec le texte libre optionnel de l'utilisateur en une seule description enrichie,
     * envoyée telle quelle au pipeline IA existant (analyzeArchitecture / generateInfrastructure).
     * Aucun des deux (filtres seuls, texte libre seul, ou les deux) n'est obligatoire.
     */
    @SuppressWarnings("unchecked")
    private String buildEnrichedDescription(String rawDescription, Map<String, Object> filters) {
        List<String> parts = new ArrayList<>();

        if (filters != null && !filters.isEmpty()) {
            Object appType = filters.get("appType");
            Object hasDatabase = filters.get("hasDatabase");
            Object trafficLevel = filters.get("trafficLevel");
            Object constraints = filters.get("constraints");

            if (appType != null && !appType.toString().isBlank()) {
                parts.add("Type d'application : " + appType);
            }

            if (hasDatabase != null && !hasDatabase.toString().isBlank()) {
                String normalized = hasDatabase.toString().trim().toLowerCase();
                if (normalized.equals("true") || normalized.equals("oui")) {
                    parts.add("nécessite une base de données");
                } else if (normalized.equals("false") || normalized.equals("non")) {
                    parts.add("ne nécessite pas de base de données");
                }
                // "je ne sais pas" : volontairement ignoré, laisse l'IA décider
            }

            if (trafficLevel != null && !trafficLevel.toString().isBlank()) {
                parts.add("trafic attendu : " + trafficLevel);
            }

            if (constraints instanceof List<?> constraintList && !constraintList.isEmpty()) {
                List<String> cleaned = new ArrayList<>();
                for (Object c : constraintList) {
                    if (c != null && !c.toString().isBlank()) {
                        cleaned.add(c.toString());
                    }
                }
                if (!cleaned.isEmpty()) {
                    parts.add("contraintes particulières : " + String.join(", ", cleaned));
                }
            }

            Object awsServices = filters.get("awsServices");
            if (awsServices instanceof List<?> serviceList && !serviceList.isEmpty()) {
                List<String> cleaned = new ArrayList<>();
                for (Object s : serviceList) {
                    if (s != null && !s.toString().isBlank()) {
                        cleaned.add(s.toString());
                    }
                }
                if (!cleaned.isEmpty()) {
                    // Formulé comme une préférence, pas une contrainte stricte : l'utilisateur
                    // "normal" ne remplit jamais ce champ, il est réservé aux profils avancés.
                    parts.add("préférence pour les services AWS suivants si pertinent : " + String.join(", ", cleaned));
                }
            }
        }

        StringBuilder enriched = new StringBuilder();
        if (!parts.isEmpty()) {
            enriched.append(String.join(", ", parts));
        }

        if (rawDescription != null && !rawDescription.isBlank()) {
            if (enriched.length() > 0) {
                enriched.append(". ");
            }
            enriched.append(rawDescription.trim());
        }

        String result = enriched.toString().trim();
        return result.isEmpty() ? rawDescription : result;
    }

    private boolean hasSeriousIssues(String issuesJson) {
        String lower = issuesJson.toLowerCase();
        return lower.contains("\"severity\":\"high\"") || lower.contains("\"severity\":\"critical\"");
    }

    @GetMapping
    public List<InfrastructureRequest> getAllRequests() {
        return requestRepository.findAll();
    }

    /**
     * Historique des demandes de l'utilisateur connecté (et seulement les siennes —
     * l'identité vient du token JWT, pas d'un paramètre manipulable par le client).
     * Renvoie un résumé par demande (statut, coût, résultats de validation) sans
     * le code Terraform complet, pour rester léger sur une page de liste.
     */
    @GetMapping("/mine")
    public List<Map<String, Object>> getMyRequests(java.security.Principal principal) {
        User user = userRepository.findByUsername(principal.getName())
                .orElseThrow(() -> new RuntimeException("Utilisateur introuvable"));

        List<InfrastructureRequest> requests = requestRepository.findByUserId(user.getId());
        requests.sort((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()));

        List<Map<String, Object>> summaries = new ArrayList<>();

        for (InfrastructureRequest req : requests) {
            Map<String, Object> summary = new java.util.HashMap<>();
            summary.put("id", req.getId());
            summary.put("description", req.getDescription());
            summary.put("status", req.getStatus());
            summary.put("createdAt", req.getCreatedAt());

            generatedCodeRepository.findByRequestId(req.getId()).ifPresent(code -> {
                summary.put("generatedCodeId", code.getId());
                summary.put("resourcesJson", code.getResourcesJson());
                summary.put("costEstimateJson", code.getCostEstimateJson());
                summary.put("terraformCode", code.getTerraformCode());

                List<ValidationResult> results = validationResultRepository.findByGeneratedCodeId(code.getId());
                summary.put("securityPassed", findToolResult(results, "gemini-security-agent"));
                summary.put("tflintPassed", findToolResult(results, "tflint"));
                summary.put("checkovPassed", findToolResult(results, "checkov"));
            });

            summaries.add(summary);
        }

        return summaries;
    }

    /** Renvoie null si l'outil n'a jamais tourné pour ce code (plutôt qu'un faux "true"/"false"). */
    private Boolean findToolResult(List<ValidationResult> results, String tool) {
        return results.stream()
                .filter(r -> tool.equals(r.getTool()))
                .findFirst()
                .map(ValidationResult::getPassed)
                .orElse(null);
    }

    /**
     * "Mode Explique-moi" : répond à une question en langage naturel sur l'architecture
     * générée pour CETTE demande précise, en se basant sur son analyse d'architecture
     * et son code Terraform réels — pas une réponse générique sur AWS.
     * Vérifie que la demande appartient bien à l'utilisateur connecté avant de répondre,
     * comme pour /mine : l'identité vient du token, jamais d'un paramètre du client.
     */
    @PostMapping("/{id}/explain")
    public Map<String, Object> explainRequest(@PathVariable Long id,
                                              @RequestBody Map<String, Object> body,
                                              java.security.Principal principal) {
        InfrastructureRequest request = requestRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Demande introuvable"));

        User user = userRepository.findByUsername(principal.getName())
                .orElseThrow(() -> new RuntimeException("Utilisateur introuvable"));

        if (!request.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Cette demande ne t'appartient pas");
        }

        String question = (String) body.get("question");
        if (question == null || question.isBlank()) {
            throw new RuntimeException("La question est vide");
        }

        String terraformCode = generatedCodeRepository.findByRequestId(id)
                .map(GeneratedCode::getTerraformCode)
                .orElse("");

        String answer = aiGenerationService.explainArchitecture(
                question, request.getArchitectureAnalysis(), terraformCode);

        return Map.of("answer", answer);
    }
}