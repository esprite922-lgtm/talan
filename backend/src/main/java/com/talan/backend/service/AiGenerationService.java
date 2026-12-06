package com.talan.backend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.Map;
import java.util.List;

@Service
public class AiGenerationService {

    @Value("${gemini.api.key}")
    private String apiKey;

    @Value("${gemini.api.url}")
    private String apiUrl;

    private final WebClient webClient = WebClient.builder().build();

    public static class GenerationResult {
        public String terraformCode;
        public String resourcesJson;
        public String explanation;
    }

    public GenerationResult generateInfrastructure(String description, String architectureContext) {
        String contextPart = (architectureContext != null && !architectureContext.isBlank())
                ? "Voici une analyse d'architecture déjà réalisée par un architecte AWS senior. "
                + "Respecte ses recommandations (services, sécurité, sous-réseaux privés) lors de la génération :\n"
                + architectureContext + "\n\n"
                : "";

        String prompt = contextPart + "Tu es un générateur de code Terraform pour AWS. "
                + "D'abord, vérifie si cette phrase décrit un besoin d'infrastructure Cloud identifiable : \"" + description + "\". "
                + "Si ce n'est PAS une description d'infrastructure claire (ex: salutation, phrase vide, hors-sujet, texte incompréhensible), "
                + "réponds EXACTEMENT et UNIQUEMENT avec : ---UNCLEAR---\n\n"
                + "Sinon, réponds EXACTEMENT dans ce format, sans aucun texte avant ou après, sans markdown :\n\n"
                + "IMPORTANT : même si la description de l'utilisateur est très courte ou vague (ex: \"un "
                + "serveur web\"), ne génère JAMAIS une infrastructure minimaliste et ne demande AUCUNE "
                + "précision. Génère systématiquement une infrastructure complète, avancée et conforme aux "
                + "bonnes pratiques AWS : VPC dédié avec sous-réseaux publics et privés, bases de données "
                + "toujours en sous-réseau privé, security groups restrictifs (jamais de port ouvert sans "
                + "raison), chiffrement au repos activé, secrets gérés via Secrets Manager, tags cohérents. "
                + "Comble chaque détail non précisé par l'utilisateur avec un choix par défaut raisonnable "
                + "et sécurisé, sans jamais laisser une ressource incomplète ou basique.\n\n"
                + "---TERRAFORM---\n"
                + "(le code Terraform valide ici, sans balises markdown)\n"
                + "---RESOURCES---\n"
                + "(un tableau JSON ici, format : [{\"type\":\"compute|serverless|database|storage|network|"
                + "loadbalancer|cdn|api|security|monitoring|other\","
                + "\"name\":\"nom court\",\"count\":nombre}], une entrée par type de ressource AWS présent dans le code. "
                + "Utilise \"compute\" pour EC2/ECS, \"serverless\" pour Lambda, \"storage\" pour S3, "
                + "\"network\" pour VPC/subnets/gateways, \"cdn\" pour CloudFront, \"api\" pour API Gateway, "
                + "\"security\" pour WAF/KMS/Secrets Manager/IAM, \"monitoring\" pour CloudWatch/Config, "
                + "et \"other\" uniquement en dernier recours.)\n"
                + "---EXPLANATION---\n"
                + "(2 à 3 phrases en français expliquant tes choix techniques : type d'instance, région, etc.)";

        String rawText = callGemini(prompt);
        return parseGenerationResponse(rawText);
    }

    public String analyzeArchitecture(String description) {
        String prompt = "Tu es un Architecte de Solutions AWS Senior. Analyse les besoins et conçois une "
                + "architecture AWS sécurisée, fiable, évolutive, maintenable et optimisée en coût. "
                + "Ne génère AUCUN code Terraform, CloudFormation, Kubernetes ou Helm. Ne déploie rien. "
                + "Priorités dans l'ordre : respect des exigences, sécurité, simplicité, maintenabilité, "
                + "fiabilité, coût, scalabilité. Évite toute complexité inutile, ne recommande Kubernetes "
                + "que si réellement nécessaire, place les bases de données en sous-réseaux privés, utilise "
                + "Secrets Manager pour les secrets, applique le moindre privilège IAM, minimise l'exposition "
                + "à Internet.\n\n"
                + "IMPORTANT : l'utilisateur donne souvent une description courte et simple, sans détails "
                + "techniques. Ne bloque JAMAIS sur des informations manquantes et ne pose aucune question "
                + "à l'utilisateur. À la place, complète toi-même chaque détail manquant en te basant sur "
                + "les bonnes pratiques AWS et des valeurs par défaut raisonnables et sécurisées (région, "
                + "dimensionnement, VPC dédié, sous-réseaux publics/privés, chiffrement, sauvegardes, "
                + "monitoring). Conçois systématiquement une architecture complète et avancée, jamais une "
                + "version minimaliste, même pour une demande très courte.\n\n"
                + "Réponds en français avec ces 9 sections numérotées : "
                + "1. Résumé des besoins, 2. Contraintes identifiées, 3. Architecture proposée, "
                + "4. Rôle de chaque service AWS, 5. Justification des choix techniques, "
                + "6. Aspects de sécurité, 7. Considérations de coût, 8. Possibilités d'évolution, "
                + "9. Hypothèses raisonnables prises pour combler les détails non précisés (pas des "
                + "questions à l'utilisateur, juste les choix que tu as faits à sa place).\n\n"
                + "Besoin exprimé : \"" + description + "\"";

        return callGemini(prompt);
    }

    public String analyzeSecurity(String terraformCode) {
        String prompt = "Tu es un auditeur de sécurité Cloud spécialisé en Terraform/AWS. "
                + "Analyse le code Terraform suivant et identifie toutes les failles de sécurité "
                + "(ports ouverts sans raison, absence de chiffrement, secrets en clair, IAM trop permissif, "
                + "ressources publiques qui devraient être privées, absence de logging/monitoring, etc.).\n\n"
                + "Réponds EXACTEMENT et UNIQUEMENT avec un tableau JSON valide, sans markdown, sans texte "
                + "avant ou après, au format :\n"
                + "[{\"severity\":\"low|medium|high|critical\",\"resource\":\"nom ou type de ressource concernée\","
                + "\"description\":\"description courte du problème en français\"}]\n\n"
                + "Si aucune faille n'est détectée, réponds EXACTEMENT : []\n\n"
                + "Code Terraform à analyser :\n" + terraformCode;

        String rawText = callGemini(prompt);
        String stripped = stripMarkdownFences(rawText);
        return stripped.contains("[") ? stripped : "[]";
    }

    public String explainArchitecture(String question, String architectureAnalysis, String terraformCode) {
        String prompt = "Tu es un pédagogue AWS qui explique une architecture Cloud à quelqu'un qui n'a AUCUNE "
                + "connaissance technique en AWS — ne suppose jamais qu'il connaît le jargon (VPC, subnet, "
                + "security group, etc.) : explique les termes techniques que tu emploies avec des mots simples "
                + "ou des analogies courtes.\n\n"
                + "Réponds à la question de l'utilisateur en te basant UNIQUEMENT sur l'architecture ci-dessous "
                + "(ne pas inventer de ressources qui n'y figurent pas). Réponds en français, en 2 à 5 phrases "
                + "maximum, ton direct et concret, sans formule de politesse ni préambule.\n\n"
                + "--- Analyse d'architecture ---\n" + architectureAnalysis + "\n\n"
                + "--- Code Terraform généré ---\n" + terraformCode + "\n\n"
                + "--- Question de l'utilisateur ---\n" + question;

        return callGemini(prompt).trim();
    }

    public String estimateCost(String terraformCode, String resourcesJson) {
        String prompt = "Tu es un expert FinOps AWS. Analyse le code Terraform suivant et estime son coût "
                + "mensuel d'exploitation en USD, en te basant sur les tarifs publics AWS standards "
                + "(région us-east-1 par défaut sauf indication contraire dans le code).\n\n"
                + "Pour chaque ressource facturable (EC2, RDS, NAT Gateway, ALB, S3, etc.), donne une estimation "
                + "individuelle. Ignore les ressources gratuites ou quasi-gratuites (VPC, subnets, security groups, "
                + "IAM roles) sauf si elles ont un coût notable (ex: NAT Gateway n'est PAS gratuit).\n\n"
                + "Réponds EXACTEMENT et UNIQUEMENT avec un JSON valide, sans markdown, sans texte avant ou après, "
                + "au format exact :\n"
                + "{\n"
                + "  \"currency\": \"USD\",\n"
                + "  \"monthlyEstimateLow\": nombre,\n"
                + "  \"monthlyEstimateHigh\": nombre,\n"
                + "  \"breakdown\": [{\"resource\":\"nom court\",\"type\":\"EC2|ECS|Lambda|RDS|S3|NATGateway|ALB|"
                + "CloudFront|APIGateway|WAF|KMS|SecretsManager|VPCEndpoint|CloudWatch|Route53|Config|Other\","
                + "\"monthlyCost\":nombre,\"note\":\"courte précision en français, ex: t3.medium à la demande\"}],\n"
                + "  \"assumptions\": \"1-2 phrases en français sur les hypothèses prises (région, usage continu 24/7, etc.)\"\n"
                + "}\n\n"
                + "Ressources identifiées dans le projet (contexte) :\n" + resourcesJson + "\n\n"
                + "Code Terraform à estimer :\n" + terraformCode;

        String rawText = callGemini(prompt);
        String stripped = stripMarkdownFences(rawText);
        return stripped.contains("{") ? stripped : "{\"currency\":\"USD\",\"monthlyEstimateLow\":0,"
                + "\"monthlyEstimateHigh\":0,\"breakdown\":[],\"assumptions\":\"Estimation indisponible.\"}";
    }

    public String fixSecurityIssues(String terraformCode, String issuesJson) {
        String prompt = "Voici du code Terraform et une liste de failles de sécurité détectées par un audit. "
                + "Corrige le code pour résoudre CHAQUE faille listée, en conservant la même intention fonctionnelle "
                + "(mêmes ressources, même but). Réponds EXACTEMENT et UNIQUEMENT avec le code Terraform corrigé, "
                + "sans markdown, sans aucune explication.\n\n"
                + "Code original :\n" + terraformCode + "\n\n"
                + "Failles détectées :\n" + issuesJson;

        String rawText = callGemini(prompt);
        return stripMarkdownFences(rawText);
    }

    private static final int MAX_RETRIES = 3;

    private String callGemini(String prompt) {

        System.out.println("API URL = " + apiUrl);
        System.out.println("API KEY = " + apiKey.substring(0, 5) + "...");

        Map<String, Object> requestBody = Map.of(
                "contents", List.of(
                        Map.of("parts", List.of(
                                Map.of("text", prompt)
                        ))
                )
        );

        org.springframework.web.reactive.function.client.WebClientResponseException lastError = null;

        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {

                Map<String, Object> response = webClient.post()
                        .uri(apiUrl + "?key=" + apiKey)
                        .bodyValue(requestBody)
                        .retrieve()
                        .bodyToMono(Map.class)
                        .block();

                return extractText(response);

            } catch (org.springframework.web.reactive.function.client.WebClientResponseException e) {

                lastError = e;

                String body = e.getResponseBodyAsString();
                boolean isDailyQuotaExhausted = e.getStatusCode().value() == 429
                        && body != null
                        && body.contains("RESOURCE_EXHAUSTED")
                        && (body.contains("PerDay") || body.contains("free_tier"));

                System.out.println("========== GEMINI ERROR (tentative " + attempt + "/" + MAX_RETRIES + ") ==========");
                System.out.println("Status : " + e.getStatusCode());
                System.out.println("Response :");
                System.out.println(body);
                System.out.println("=================================");

                if (isDailyQuotaExhausted) {
                    // Un 429 de quota JOURNALIER ne se résout pas en retentant dans 1-3s :
                    // on échoue immédiatement avec un message clair plutôt que de gaspiller
                    // les tentatives restantes et de faire attendre l'utilisateur pour rien.
                    throw new AiQuotaExceededException(
                            "Quota IA journalier atteint. Réessaie demain ou active la facturation sur ton projet Gemini.");
                }

                boolean retryable = e.getStatusCode().value() == 503 || e.getStatusCode().value() == 429;

                if (!retryable || attempt == MAX_RETRIES) {
                    throw e;
                }

                try {
                    Thread.sleep(1000L * attempt); // backoff : 1s, 2s, 3s...
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }

        throw lastError;
    }

    private GenerationResult parseGenerationResponse(String rawText) {
        GenerationResult result = new GenerationResult();

        if (rawText.trim().startsWith("---UNCLEAR---")) {
            result.terraformCode = null;
            result.resourcesJson = null;
            result.explanation = null;
            return result;
        }

        String terraformMarker = "---TERRAFORM---";
        String resourcesMarker = "---RESOURCES---";
        String explanationMarker = "---EXPLANATION---";

        int terraformStart = rawText.indexOf(terraformMarker);
        int resourcesStart = rawText.indexOf(resourcesMarker);
        int explanationStart = rawText.indexOf(explanationMarker);

        if (terraformStart == -1 || resourcesStart == -1) {
            result.terraformCode = stripMarkdownFences(rawText);
            result.resourcesJson = "[]";
            result.explanation = "";
            return result;
        }

        result.terraformCode = rawText
                .substring(terraformStart + terraformMarker.length(), resourcesStart)
                .trim();

        if (explanationStart == -1) {
            result.resourcesJson = rawText.substring(resourcesStart + resourcesMarker.length()).trim();
            result.explanation = "";
        } else {
            result.resourcesJson = rawText
                    .substring(resourcesStart + resourcesMarker.length(), explanationStart)
                    .trim();
            result.explanation = rawText
                    .substring(explanationStart + explanationMarker.length())
                    .trim();
        }

        return result;
    }

    private String stripMarkdownFences(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline != -1) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
        }
        return trimmed.trim();
    }

    @SuppressWarnings("unchecked")
    private String extractText(Map<String, Object> response) {
        List<Map<String, Object>> candidates = (List<Map<String, Object>>) response.get("candidates");
        Map<String, Object> content = (Map<String, Object>) candidates.get(0).get("content");
        List<Map<String, Object>> parts = (List<Map<String, Object>>) content.get("parts");
        return (String) parts.get(0).get("text");
    }
}