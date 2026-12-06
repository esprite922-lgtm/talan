-- V2__add_architecture_analysis.sql
-- Ajoute la colonne stockant l'analyse d'architecture produite par l'agent
-- "Architecte AWS Senior" avant la génération du code Terraform.

ALTER TABLE infrastructure_requests
    ADD COLUMN architecture_analysis TEXT;
