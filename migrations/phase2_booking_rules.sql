-- =====================================================================
-- MIGRATION PHASE 2 (NON DESTRUCTIVE) : Gestion dynamique des règles métier
-- Compatible MySQL 8.0+ et MariaDB 10.4+
-- Préserve toutes les tables et données existantes.
-- =====================================================================

USE `event_booking`;

CREATE TABLE IF NOT EXISTS `booking_rules` (
    `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `rule_key` VARCHAR(64) NOT NULL UNIQUE,
    `event_id` BIGINT NULL UNIQUE,
    `reservations_enabled` TINYINT(1) NOT NULL DEFAULT 1,
    `max_tickets_per_reservation` INT NOT NULL DEFAULT 8,
    `reservation_cutoff_hours` INT NOT NULL DEFAULT 0,
    `cancellations_enabled` TINYINT(1) NOT NULL DEFAULT 1,
    `cancellation_cutoff_hours` INT NOT NULL DEFAULT 0,
    `counter_distribution_enabled` TINYINT(1) NOT NULL DEFAULT 0,
    `counter_max_tickets_per_operation` INT NOT NULL DEFAULT 8,
    `invitations_enabled` TINYINT(1) NOT NULL DEFAULT 0,
    `invitation_validity_hours` INT NOT NULL DEFAULT 48,
    `invitation_max_uses` INT NOT NULL DEFAULT 1,
    `priority_booking_enabled` TINYINT(1) NOT NULL DEFAULT 0,
    `priority_quota` INT NOT NULL DEFAULT 0,
    `priority_window_hours` INT NOT NULL DEFAULT 24,
    `email_notifications_enabled` TINYINT(1) NOT NULL DEFAULT 0,
    `sms_notifications_enabled` TINYINT(1) NOT NULL DEFAULT 0,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT `chk_rules_max_tickets` CHECK (`max_tickets_per_reservation` BETWEEN 1 AND 100),
    CONSTRAINT `chk_rules_res_cutoff` CHECK (`reservation_cutoff_hours` >= 0),
    CONSTRAINT `chk_rules_cancel_cutoff` CHECK (`cancellation_cutoff_hours` >= 0),
    CONSTRAINT `chk_rules_counter_max` CHECK (`counter_max_tickets_per_operation` >= 1),
    CONSTRAINT `chk_rules_inv_validity` CHECK (`invitation_validity_hours` >= 1),
    CONSTRAINT `chk_rules_inv_uses` CHECK (`invitation_max_uses` >= 1),
    CONSTRAINT `chk_rules_priority_quota` CHECK (`priority_quota` >= 0),
    CONSTRAINT `chk_rules_priority_window` CHECK (`priority_window_hours` >= 0),
    CONSTRAINT `fk_booking_rules_event` FOREIGN KEY (`event_id`)
        REFERENCES `events` (`id`)
        ON DELETE CASCADE
        ON UPDATE CASCADE
) ENGINE=InnoDB;

INSERT IGNORE INTO `booking_rules` (
    `rule_key`, `event_id`, `reservations_enabled`, `max_tickets_per_reservation`,
    `reservation_cutoff_hours`, `cancellations_enabled`, `cancellation_cutoff_hours`
) VALUES ('GLOBAL', NULL, 1, 8, 0, 1, 0);
