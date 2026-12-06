package com.talan.backend.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

@Service
public class ValidationService {

    public static class ToolResult {
        public boolean passed;
        public String issuesJson;
    }

    public File writeTerraformFile(Long requestId, String terraformCode) throws Exception {
        Path dir = Path.of(System.getProperty("java.io.tmpdir"), "iac-platform", "request-" + requestId);
        Files.createDirectories(dir);
        Path file = dir.resolve("main.tf");
        Files.writeString(file, terraformCode, StandardCharsets.UTF_8);
        return dir.toFile();
    }

    public ToolResult runTflint(File dir) {
        ToolResult result = new ToolResult();
        try {
            ProcessBuilder pb = new ProcessBuilder("tflint", "--format=json");
            pb.directory(dir);
            pb.redirectErrorStream(true);
            Process process = pb.start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            process.waitFor(60, TimeUnit.SECONDS);

            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(output);
            JsonNode issues = root.get("issues");

            result.passed = issues == null || issues.isEmpty();
            result.issuesJson = issues != null ? issues.toString() : "[]";
        } catch (Exception e) {
            result.passed = false;
            result.issuesJson = "[{\"error\":\"tflint a échoué : " + e.getMessage().replace("\"", "'") + "\"}]";
        }
        return result;
    }

    public ToolResult runCheckov(File dir) {
        ToolResult result = new ToolResult();
        try {
            ProcessBuilder pb = new ProcessBuilder(
                    "cmd.exe", "/c",
                    "C:\\Users\\atala\\AppData\\Roaming\\Python\\Python313\\Scripts\\checkov.cmd",
                    "-d", dir.getAbsolutePath(), "--compact", "--output", "json");
            pb.redirectErrorStream(false);
            Process process = pb.start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            process.waitFor(120, TimeUnit.SECONDS);

            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(output);
            JsonNode results = root.get("results");
            JsonNode failedChecks = results != null ? results.get("failed_checks") : null;

            result.passed = failedChecks == null || failedChecks.isEmpty();
            result.issuesJson = failedChecks != null ? failedChecks.toString() : "[]";
        } catch (Exception e) {
            result.passed = false;
            result.issuesJson = "[{\"error\":\"checkov a échoué : " + e.getMessage().replace("\"", "'") + "\"}]";
        }
        return result;
    }
}