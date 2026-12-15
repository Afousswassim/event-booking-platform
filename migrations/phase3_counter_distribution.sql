-- =====================================================================
-- MIGRATION PHASE 3 (NON DESTRUCTIVE) : Distribution au guichet & traçabilité
-- Compatible MySQL 8.0+ et MariaDB 10.4+
-- Préserve intégralement les réservations, tickets et règles existants.
-- =====================================================================

USE `event_booking`;

ALTER TABLE `reservations`
    MODIFY COLUMN `user_id` BIGINT NULL,
    ADD COLUMN `source` ENUM('ONLINE', 'GUICHET', 'INVITATION') NOT NULL DEFAULT 'ONLINE' AFTER `statut`,
    ADD COLUMN `agent_id` BIGINT NULL AFTER `user_id`,
    ADD COLUMN `beneficiary_name` VARCHAR(100) NULL AFTER `agent_id`,
    ADD COLUMN `beneficiary_email` VARCHAR(150) NULL AFTER `beneficiary_name`,
    ADD COLUMN `beneficiary_phone` VARCHAR(30) NULL AFTER `beneficiary_email`,
    ADD CONSTRAINT `fk_reservations_agent` FOREIGN KEY (`agent_id`)
        REFERENCES `users` (`id`)
        ON DELETE RESTRICT
        ON UPDATE CASCADE;

CREATE INDEX `idx_reservation_source` ON `reservations` (`source`);
CREATE INDEX `idx_reservation_agent` ON `reservations` (`agent_id`);

-- Rétro-remplissage non destructif des noms/emails pour les réservations existantes
UPDATE `reservations` r
JOIN `users` u ON r.`user_id` = u.`id`
SET r.`beneficiary_name` = COALESCE(r.`beneficiary_name`, u.`nom`),
    r.`beneficiary_email` = COALESCE(r.`beneficiary_email`, u.`email`),
    r.`source` = 'ONLINE'
WHERE r.`beneficiary_name` IS NULL;
