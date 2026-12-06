-- V4__add_cost_estimate_json.sql
-- Ajoute la colonne stockant l'estimation de coût mensuel générée par l'IA
-- (fourchette + détail par ressource) pour chaque code Terraform généré.

ALTER TABLE generated_codes
    ADD COLUMN cost_estimate_json TEXT;
