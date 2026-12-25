-- =====================================================================
-- MIGRATION PHASE 8 (NON DESTRUCTIVE) : Traçabilité stricte DEMO vs REAL
-- Compatible MariaDB 10.4+ / MySQL 8.0+
-- Préserve intégralement les données existantes des phases 1 à 7.
-- =====================================================================

USE `event_booking`;

ALTER TABLE `notifications`
    ADD COLUMN IF NOT EXISTS `initial_mode` ENUM('DEMO', 'REAL') NOT NULL DEFAULT 'DEMO' AFTER `html_content`;

-- Rétro-remplissage exact à partir du mode enregistré (ne modifie aucune notification existante autrement)
UPDATE `notifications`
SET `initial_mode` = `mode`
WHERE `initial_mode` <> `mode`;
