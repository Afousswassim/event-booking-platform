-- =====================================================================
-- EVENT BOOKING PLATFORM — SCHÉMA OFFICIEL MYSQL 8
-- Base de données : event_booking
-- Développeur 2 : Responsable Backend et Base de données
-- =====================================================================

CREATE DATABASE IF NOT EXISTS `event_booking`
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE `event_booking`;

-- 1. Table users (Contrat partagé avec Développeur 1)
CREATE TABLE IF NOT EXISTS `users` (
    `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `nom` VARCHAR(100) NOT NULL,
    `email` VARCHAR(150) NOT NULL UNIQUE,
    `telephone` VARCHAR(30) NULL,
    `password_hash` VARCHAR(255) NOT NULL,
    `role` ENUM('CLIENT', 'ADMIN', 'AGENT') NOT NULL DEFAULT 'CLIENT'
) ENGINE=InnoDB;

-- 2. Table categories
CREATE TABLE IF NOT EXISTS `categories` (
    `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `nom` VARCHAR(100) NOT NULL,
    `description` TEXT NULL
) ENGINE=InnoDB;

-- 3. Table events
CREATE TABLE IF NOT EXISTS `events` (
    `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `titre` VARCHAR(200) NOT NULL,
    `description` TEXT NULL,
    `date_debut` DATETIME NOT NULL,
    `lieu` VARCHAR(255) NOT NULL,
    `capacite` INT NOT NULL,
    `prix` DECIMAL(10, 2) NOT NULL,
    `statut` ENUM('BROUILLON', 'PUBLIE', 'TERMINE', 'ANNULE') NOT NULL DEFAULT 'BROUILLON',
    `category_id` BIGINT NOT NULL,
    CONSTRAINT `chk_event_capacite` CHECK (`capacite` > 0),
    CONSTRAINT `chk_event_prix` CHECK (`prix` >= 0),
    CONSTRAINT `fk_events_category` FOREIGN KEY (`category_id`)
        REFERENCES `categories` (`id`)
        ON DELETE RESTRICT
        ON UPDATE CASCADE
) ENGINE=InnoDB;

-- 4. Table reservations
CREATE TABLE IF NOT EXISTS `reservations` (
    `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `date_reservation` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `quantite` INT NOT NULL,
    `statut` ENUM('CONFIRMEE', 'ANNULEE') NOT NULL DEFAULT 'CONFIRMEE',
    `source` ENUM('ONLINE', 'GUICHET', 'INVITATION') NOT NULL DEFAULT 'ONLINE',
    `user_id` BIGINT NULL,
    `agent_id` BIGINT NULL,
    `invitation_id` BIGINT NULL,
    `beneficiary_name` VARCHAR(100) NULL,
    `beneficiary_email` VARCHAR(150) NULL,
    `beneficiary_phone` VARCHAR(30) NULL,
    `priority_level` ENUM('STANDARD', 'PRIORITY', 'VIP') NOT NULL DEFAULT 'STANDARD',
    `priority_source` VARCHAR(20) NOT NULL DEFAULT 'NONE',
    `allocated_vip_places` INT NOT NULL DEFAULT 0,
    `allocated_priority_places` INT NOT NULL DEFAULT 0,
    `allocated_public_places` INT NOT NULL DEFAULT 0,
    `unit_price` DECIMAL(10, 2) NULL,
    `total_amount` DECIMAL(12, 2) NULL,
    `cancelled_at` DATETIME NULL,
    `cancelled_by` BIGINT NULL,
    `cancellation_reason` VARCHAR(500) NULL,
    `event_id` BIGINT NOT NULL,
    CONSTRAINT `chk_reservation_quantite` CHECK (`quantite` > 0),
    CONSTRAINT `fk_reservations_user` FOREIGN KEY (`user_id`)
        REFERENCES `users` (`id`)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    CONSTRAINT `fk_reservations_agent` FOREIGN KEY (`agent_id`)
        REFERENCES `users` (`id`)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    CONSTRAINT `fk_reservations_event` FOREIGN KEY (`event_id`)
        REFERENCES `events` (`id`)
        ON DELETE RESTRICT
        ON UPDATE CASCADE
) ENGINE=InnoDB;

-- Index sur les réservations par événement et statut (concurrence & calcul des places)
CREATE INDEX `idx_reservation_event_statut` ON `reservations` (`event_id`, `statut`);
CREATE INDEX `idx_reservation_source` ON `reservations` (`source`);
CREATE INDEX `idx_reservation_agent` ON `reservations` (`agent_id`);

-- 4b. Table invitations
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
) ENGINE=InnoDB;

ALTER TABLE `reservations`
    ADD CONSTRAINT `fk_reservations_invitation` FOREIGN KEY (`invitation_id`)
        REFERENCES `invitations` (`id`)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    ADD UNIQUE KEY `uk_reservations_invitation_user` (`invitation_id`, `user_id`),
    ADD KEY `idx_reservation_invitation` (`invitation_id`),
    ADD KEY `idx_reservation_priority_level` (`priority_level`);

-- 4c. Table priority_assignments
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
) ENGINE=InnoDB;

-- 5. Table tickets
CREATE TABLE IF NOT EXISTS `tickets` (
    `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `code_unique` VARCHAR(100) NOT NULL UNIQUE,
    `statut` ENUM('VALIDE', 'UTILISE', 'ANNULE') NOT NULL DEFAULT 'VALIDE',
    `date_utilisation` DATETIME NULL,
    `consumed_bucket` ENUM('STANDARD', 'PRIORITY', 'VIP') NULL,
    `reservation_id` BIGINT NOT NULL,
    CONSTRAINT `fk_tickets_reservation` FOREIGN KEY (`reservation_id`)
        REFERENCES `reservations` (`id`)
        ON DELETE CASCADE
        ON UPDATE CASCADE
) ENGINE=InnoDB;

-- 6. Table booking_rules (Règles globales par défaut et surcharges par événement)
CREATE TABLE IF NOT EXISTS `booking_rules` (
    `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `rule_key` VARCHAR(64) NOT NULL UNIQUE,
    `event_id` BIGINT NULL UNIQUE,
    `reservations_enabled` TINYINT(1) NOT NULL DEFAULT 1,
    `max_tickets_per_reservation` INT NOT NULL DEFAULT 8,
    `reservation_cutoff_hours` INT NOT NULL DEFAULT 0,
    `cancellations_enabled` TINYINT(1) NOT NULL DEFAULT 1,
    `cancellation_cutoff_hours` INT NOT NULL DEFAULT 0,
    `cancellation_mode` ENUM('AUTOMATIC', 'ADMIN_APPROVAL') NOT NULL DEFAULT 'AUTOMATIC',
    `cancellation_reason_required` TINYINT(1) NOT NULL DEFAULT 0,
    `invitation_cancellations_enabled` TINYINT(1) NOT NULL DEFAULT 1,
    `refund_policy` ENUM('NONE', 'PARTIAL', 'FULL') NOT NULL DEFAULT 'NONE',
    `refund_rate_percent` INT NOT NULL DEFAULT 0,
    `counter_distribution_enabled` TINYINT(1) NOT NULL DEFAULT 0,
    `counter_max_tickets_per_operation` INT NOT NULL DEFAULT 8,
    `invitations_enabled` TINYINT(1) NOT NULL DEFAULT 0,
    `invitation_validity_hours` INT NOT NULL DEFAULT 48,
    `invitation_max_uses` INT NOT NULL DEFAULT 1,
    `priority_booking_enabled` TINYINT(1) NOT NULL DEFAULT 0,
    `priority_vip_quota` INT NOT NULL DEFAULT 0,
    `priority_quota` INT NOT NULL DEFAULT 0,
    `priority_window_hours` INT NOT NULL DEFAULT 24,
    `notifications_enabled` TINYINT(1) NOT NULL DEFAULT 1,
    `email_notifications_enabled` TINYINT(1) NOT NULL DEFAULT 0,
    `sms_notifications_enabled` TINYINT(1) NOT NULL DEFAULT 0,
    `booking_confirmation_notif_enabled` TINYINT(1) NOT NULL DEFAULT 1,
    `counter_notif_enabled` TINYINT(1) NOT NULL DEFAULT 1,
    `invitation_notif_enabled` TINYINT(1) NOT NULL DEFAULT 1,
    `cancellation_notif_enabled` TINYINT(1) NOT NULL DEFAULT 1,
    `event_change_notif_enabled` TINYINT(1) NOT NULL DEFAULT 1,
    `priority_notif_enabled` TINYINT(1) NOT NULL DEFAULT 0,
    `reminders_enabled` TINYINT(1) NOT NULL DEFAULT 0,
    `reminder_hours_before` INT NOT NULL DEFAULT 24,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT `chk_rules_max_tickets` CHECK (`max_tickets_per_reservation` BETWEEN 1 AND 100),
    CONSTRAINT `chk_rules_res_cutoff` CHECK (`reservation_cutoff_hours` >= 0),
    CONSTRAINT `chk_rules_cancel_cutoff` CHECK (`cancellation_cutoff_hours` >= 0),
    CONSTRAINT `chk_rules_counter_max` CHECK (`counter_max_tickets_per_operation` >= 1),
    CONSTRAINT `chk_rules_inv_validity` CHECK (`invitation_validity_hours` >= 1),
    CONSTRAINT `chk_rules_inv_uses` CHECK (`invitation_max_uses` >= 1),
    CONSTRAINT `chk_rules_priority_vip_quota` CHECK (`priority_vip_quota` >= 0),
    CONSTRAINT `chk_rules_priority_quota` CHECK (`priority_quota` >= 0),
    CONSTRAINT `chk_rules_priority_window` CHECK (`priority_window_hours` >= 0),
    CONSTRAINT `chk_rules_reminder_hours` CHECK (`reminder_hours_before` >= 0),
    CONSTRAINT `fk_booking_rules_event` FOREIGN KEY (`event_id`)
        REFERENCES `events` (`id`)
        ON DELETE CASCADE
        ON UPDATE CASCADE
) ENGINE=InnoDB;

INSERT IGNORE INTO `booking_rules` (
    `rule_key`, `event_id`, `reservations_enabled`, `max_tickets_per_reservation`,
    `reservation_cutoff_hours`, `cancellations_enabled`, `cancellation_cutoff_hours`
) VALUES ('GLOBAL', NULL, 1, 8, 0, 1, 0);

-- 7. Table cancellation_requests (Demandes et décisions d'annulation + suivi des remboursements)
CREATE TABLE IF NOT EXISTS `cancellation_requests` (
    `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `reservation_id` BIGINT NOT NULL,
    `event_id` BIGINT NOT NULL,
    `beneficiary_user_id` BIGINT NULL,
    `requested_by_user_id` BIGINT NULL,
    `mode` ENUM('AUTOMATIC', 'ADMIN_APPROVAL', 'ADMIN_DIRECT', 'EVENT_CANCELLATION') NOT NULL DEFAULT 'AUTOMATIC',
    `status` ENUM('PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN', 'EXPIRED') NOT NULL DEFAULT 'PENDING',
    `active_lock` VARCHAR(20) NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `client_reason` VARCHAR(500) NULL,
    `admin_override` TINYINT(1) NOT NULL DEFAULT 0,
    `override_reason` VARCHAR(500) NULL,
    `processed_by_user_id` BIGINT NULL,
    `processed_at` DATETIME NULL,
    `admin_comment` VARCHAR(500) NULL,
    `initial_amount` DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    `applied_refund_percent` INT NOT NULL DEFAULT 0,
    `refundable_amount` DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    `non_refundable_amount` DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    `refund_status` ENUM('NOT_APPLICABLE', 'PENDING', 'PROCESSED_MANUALLY', 'NOT_REFUNDABLE') NOT NULL DEFAULT 'NOT_APPLICABLE',
    `refund_reference` VARCHAR(120) NULL,
    `refund_note` VARCHAR(255) NULL,
    `refund_updated_by_user_id` BIGINT NULL,
    `refund_updated_at` DATETIME NULL,
    UNIQUE KEY `uk_cancellation_active` (`reservation_id`, `active_lock`),
    KEY `idx_cancel_req_reservation` (`reservation_id`),
    KEY `idx_cancel_req_event_status` (`event_id`, `status`),
    KEY `idx_cancel_req_status_created` (`status`, `created_at`),
    KEY `idx_cancel_req_refund_status` (`refund_status`),
    CONSTRAINT `fk_cancel_req_reservation` FOREIGN KEY (`reservation_id`) REFERENCES `reservations` (`id`) ON UPDATE CASCADE,
    CONSTRAINT `fk_cancel_req_event` FOREIGN KEY (`event_id`) REFERENCES `events` (`id`) ON UPDATE CASCADE,
    CONSTRAINT `fk_cancel_req_beneficiary` FOREIGN KEY (`beneficiary_user_id`) REFERENCES `users` (`id`) ON UPDATE CASCADE,
    CONSTRAINT `fk_cancel_req_requester` FOREIGN KEY (`requested_by_user_id`) REFERENCES `users` (`id`) ON UPDATE CASCADE,
    CONSTRAINT `fk_cancel_req_processor` FOREIGN KEY (`processed_by_user_id`) REFERENCES `users` (`id`) ON UPDATE CASCADE,
    CONSTRAINT `fk_cancel_req_refund_user` FOREIGN KEY (`refund_updated_by_user_id`) REFERENCES `users` (`id`) ON UPDATE CASCADE,
    CONSTRAINT `chk_cancel_refund_rate` CHECK (`applied_refund_percent` BETWEEN 0 AND 100),
    CONSTRAINT `chk_cancel_amounts` CHECK (`initial_amount` >= 0 AND `refundable_amount` >= 0 AND `non_refundable_amount` >= 0)
) ENGINE=InnoDB;

-- 8. Table notification_settings (Paramètres techniques non sensibles : mode DEMO/REAL, URL de base)
CREATE TABLE IF NOT EXISTS `notification_settings` (
    `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `setting_key` VARCHAR(32) NOT NULL UNIQUE,
    `mode` ENUM('DEMO', 'REAL') NOT NULL DEFAULT 'REAL',
    `base_url` VARCHAR(255) NULL,
    `max_retry_attempts` INT NOT NULL DEFAULT 4,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT `chk_notif_settings_retries` CHECK (`max_retry_attempts` BETWEEN 1 AND 10)
) ENGINE=InnoDB;

INSERT IGNORE INTO `notification_settings` (`setting_key`, `mode`, `base_url`, `max_retry_attempts`)
VALUES ('GLOBAL', 'REAL', 'http://localhost:8081/event-booking-platform', 4);

-- 9. Table notifications (Transactional Outbox & historique e-mail/SMS)
CREATE TABLE IF NOT EXISTS `notifications` (
    `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `type` ENUM(
        'BOOKING_CONFIRMED',
        'COUNTER_TICKETS_ISSUED',
        'INVITATION_SENT',
        'INVITATION_BOOKING_CONFIRMED',
        'EVENT_REMINDER',
        'EVENT_UPDATED',
        'CANCELLATION_REQUESTED',
        'CANCELLATION_APPROVED',
        'CANCELLATION_REJECTED',
        'CANCELLATION_WITHDRAWN',
        'RESERVATION_CANCELLED',
        'EVENT_CANCELLED',
        'REFUND_STATUS_UPDATED',
        'PRIORITY_ASSIGNED'
    ) NOT NULL,
    `channel` ENUM('EMAIL', 'SMS') NOT NULL,
    `recipient` VARCHAR(180) NULL,
    `recipient_name` VARCHAR(120) NULL,
    `user_id` BIGINT NULL,
    `event_id` BIGINT NULL,
    `reservation_id` BIGINT NULL,
    `invitation_id` BIGINT NULL,
    `cancellation_request_id` BIGINT NULL,
    `reference_code` VARCHAR(80) NULL,
    `subject` VARCHAR(255) NULL,
    `text_content` TEXT NOT NULL,
    `html_content` MEDIUMTEXT NULL,
    `initial_mode` ENUM('DEMO', 'REAL') NOT NULL DEFAULT 'DEMO',
    `mode` ENUM('DEMO', 'REAL') NOT NULL DEFAULT 'DEMO',
    `status` ENUM('PENDING', 'PROCESSING', 'SENT', 'DELIVERED', 'FAILED', 'SIMULATED', 'SKIPPED', 'CANCELLED') NOT NULL DEFAULT 'PENDING',
    `idempotency_key` VARCHAR(160) NOT NULL,
    `attempts` INT NOT NULL DEFAULT 0,
    `max_attempts` INT NOT NULL DEFAULT 4,
    `next_retry_at` DATETIME NULL,
    `processing_started_at` DATETIME NULL,
    `last_error` VARCHAR(500) NULL,
    `provider_message_id` VARCHAR(160) NULL,
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `sent_at` DATETIME NULL,
    `read_at` DATETIME NULL,
    UNIQUE KEY `uk_notification_idempotency` (`idempotency_key`),
    KEY `idx_notif_status_retry` (`status`, `next_retry_at`),
    KEY `idx_notif_user_created` (`user_id`, `created_at`),
    KEY `idx_notif_event` (`event_id`),
    KEY `idx_notif_res` (`reservation_id`),
    KEY `idx_notif_type_channel` (`type`, `channel`),
    CONSTRAINT `fk_notif_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT `fk_notif_event` FOREIGN KEY (`event_id`) REFERENCES `events` (`id`) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT `fk_notif_reservation` FOREIGN KEY (`reservation_id`) REFERENCES `reservations` (`id`) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT `fk_notif_invitation` FOREIGN KEY (`invitation_id`) REFERENCES `invitations` (`id`) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT `fk_notif_cancellation` FOREIGN KEY (`cancellation_request_id`) REFERENCES `cancellation_requests` (`id`) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT `chk_notif_attempts` CHECK (`attempts` >= 0 AND `max_attempts` >= 1)
) ENGINE=InnoDB;
