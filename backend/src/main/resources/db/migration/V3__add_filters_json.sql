-- V3__add_filters_json.sql
-- Ajoute la colonne stockant les filtres bruts sélectionnés dans le wizard
-- guidé (type d'app, base de données, trafic, contraintes, services AWS).

ALTER TABLE infrastructure_requests
    ADD COLUMN filters_json TEXT;
