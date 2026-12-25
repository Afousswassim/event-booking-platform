-- =====================================================================
-- MIGRATION PHASE 5 (NON DESTRUCTIVE) : Priorités & Quotas de réservation
-- Compatible MySQL 8.0+ et MariaDB 10.4+
-- Préserve intégralement les réservations, billets, invitations et règles.
-- =====================================================================

USE `event_booking`;

CREATE TABLE IF NOT EXISTS `priority_assignments` (
    `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `user_id` BIGINT NOT NULL,
    `event_id` BIGINT NULL,
    `level` ENUM('STANDARD', 'PRIORITY', 'VIP') NOT NULL DEFAULT 'STANDARD',
    `assigned_by` BIGINT NOT NULL,
    `assigned_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `expires_at` DATETIME NULL,
    `note` VARCHAR(255) NULL,
    KEY `idx_priority_user_event` (`user_id`, `event_id`),
    KEY `idx_priority_expires` (`expires_at`),
    CONSTRAINT `fk_priority_client` FOREIGN KEY (`user_id`)
        REFERENCES `users` (`id`)
        ON DELETE CASCADE
        ON UPDATE CASCADE,
    CONSTRAINT `fk_priority_event` FOREIGN KEY (`event_id`)
        REFERENCES `events` (`id`)
        ON DELETE CASCADE
        ON UPDATE CASCADE,
    CONSTRAINT `fk_priority_admin` FOREIGN KEY (`assigned_by`)
        REFERENCES `users` (`id`)
        ON DELETE RESTRICT
        ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE `booking_rules`
    ADD COLUMN `priority_vip_quota` INT NOT NULL DEFAULT 0 AFTER `priority_booking_enabled`,
    ADD CONSTRAINT `chk_rules_priority_vip_quota` CHECK (`priority_vip_quota` >= 0);

ALTER TABLE `reservations`
    ADD COLUMN `priority_level` ENUM('STANDARD', 'PRIORITY', 'VIP') NOT NULL DEFAULT 'STANDARD' AFTER `beneficiary_phone`,
    ADD COLUMN `priority_source` VARCHAR(20) NOT NULL DEFAULT 'NONE' AFTER `priority_level`,
    ADD COLUMN `allocated_vip_places` INT NOT NULL DEFAULT 0 AFTER `priority_source`,
    ADD COLUMN `allocated_priority_places` INT NOT NULL DEFAULT 0 AFTER `allocated_vip_places`,
    ADD COLUMN `allocated_public_places` INT NOT NULL DEFAULT 0 AFTER `allocated_priority_places`,
    ADD CONSTRAINT `chk_res_alloc_vip` CHECK (`allocated_vip_places` >= 0),
    ADD CONSTRAINT `chk_res_alloc_priority` CHECK (`allocated_priority_places` >= 0),
    ADD CONSTRAINT `chk_res_alloc_public` CHECK (`allocated_public_places` >= 0);

-- Rétro-remplissage non destructif des réservations existantes en STANDARD / places publiques
UPDATE `reservations`
SET `priority_level` = 'STANDARD',
    `priority_source` = 'NONE',
    `allocated_vip_places` = 0,
    `allocated_priority_places` = 0,
    `allocated_public_places` = `quantite`
WHERE `allocated_vip_places` = 0
  AND `allocated_priority_places` = 0
  AND `allocated_public_places` = 0;

CREATE INDEX `idx_reservation_priority_level` ON `reservations` (`priority_level`);
