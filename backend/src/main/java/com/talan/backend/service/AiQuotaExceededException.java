package com.talan.backend.service;

/**
 * Levée quand l'API Gemini renvoie 429 avec un quota JOURNALIER épuisé
 * (par opposition à un rate-limit temporaire ou une surcharge 503).
 * Contrairement aux autres erreurs, ce cas n'est jamais retenté : attendre
 * quelques secondes ne sert à rien tant que le quota du jour n'est pas remis à zéro.
 */
public class AiQuotaExceededException extends RuntimeException {
    public AiQuotaExceededException(String message) {
        super(message);
    }
}
