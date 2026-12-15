-- =====================================================================
-- MIGRATION PHASE 4 (NON DESTRUCTIVE) : Liens d'invitation
-- Compatible MySQL 8.0+ et MariaDB 10.4+
-- Préserve intégralement les réservations ONLINE et GUICHET existantes.
-- =====================================================================

USE `event_booking`;

CREATE TABLE IF NOT EXISTS `invitations` (
    `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `token` VARCHAR(64) NOT NULL UNIQUE,
    `label` VARCHAR(120) NOT NULL,
    `event_id` BIGINT NOT NULL,
    `created_by` BIGINT NOT NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `expires_at` DATETIME NOT NULL,
    `max_uses` INT NOT NULL,
    `used_count` INT NOT NULL DEFAULT 0,
    `revoked` TINYINT(1) NOT NULL DEFAULT 0,
    `revoked_at` DATETIME NULL,
    KEY `idx_invitations_event` (`event_id`),
    KEY `idx_invitations_expires` (`expires_at`),
    CONSTRAINT `fk_invitations_event` FOREIGN KEY (`event_id`)
        REFERENCES `events` (`id`)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    CONSTRAINT `fk_invitations_creator` FOREIGN KEY (`created_by`)
        REFERENCES `users` (`id`)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    CONSTRAINT `chk_invitations_max_uses` CHECK (`max_uses` >= 1),
    CONSTRAINT `chk_invitations_used_count` CHECK (`used_count` >= 0 AND `used_count` <= `max_uses`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE `reservations`
    ADD COLUMN `invitation_id` BIGINT NULL AFTER `agent_id`,
    ADD CONSTRAINT `fk_reservations_invitation` FOREIGN KEY (`invitation_id`)
        REFERENCES `invitations` (`id`)
        ON DELETE RESTRICT
        ON UPDATE CASCADE;

CREATE INDEX `idx_reservation_invitation` ON `reservations` (`invitation_id`);
CREATE UNIQUE INDEX `uk_reservations_invitation_user` ON `reservations` (`invitation_id`, `user_id`);
