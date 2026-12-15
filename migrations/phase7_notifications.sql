-- =====================================================================
-- MIGRATION PHASE 7 (NON DESTRUCTIVE) : Notifications E-mail & SMS + Outbox
-- Compatible MariaDB 10.4+ / MySQL 8.0+
-- Préserve intégralement les données existantes des phases 1 à 6.
-- Ne génère aucune notification rétroactive pour les anciennes réservations.
-- =====================================================================

USE `event_booking`;

-- 1. Numéro de téléphone facultatif sur les utilisateurs (pour SMS client / guichet lié)
ALTER TABLE `users`
    ADD COLUMN IF NOT EXISTS `telephone` VARCHAR(30) NULL AFTER `email`;

-- 2. Paramètres métier granulaires de notification dans booking_rules
ALTER TABLE `booking_rules`
    ADD COLUMN IF NOT EXISTS `notifications_enabled` TINYINT(1) NOT NULL DEFAULT 1 AFTER `priority_window_hours`,
    ADD COLUMN IF NOT EXISTS `booking_confirmation_notif_enabled` TINYINT(1) NOT NULL DEFAULT 1 AFTER `sms_notifications_enabled`,
    ADD COLUMN IF NOT EXISTS `counter_notif_enabled` TINYINT(1) NOT NULL DEFAULT 1 AFTER `booking_confirmation_notif_enabled`,
    ADD COLUMN IF NOT EXISTS `invitation_notif_enabled` TINYINT(1) NOT NULL DEFAULT 1 AFTER `counter_notif_enabled`,
    ADD COLUMN IF NOT EXISTS `cancellation_notif_enabled` TINYINT(1) NOT NULL DEFAULT 1 AFTER `invitation_notif_enabled`,
    ADD COLUMN IF NOT EXISTS `event_change_notif_enabled` TINYINT(1) NOT NULL DEFAULT 1 AFTER `cancellation_notif_enabled`,
    ADD COLUMN IF NOT EXISTS `priority_notif_enabled` TINYINT(1) NOT NULL DEFAULT 0 AFTER `event_change_notif_enabled`,
    ADD COLUMN IF NOT EXISTS `reminders_enabled` TINYINT(1) NOT NULL DEFAULT 0 AFTER `priority_notif_enabled`,
    ADD COLUMN IF NOT EXISTS `reminder_hours_before` INT NOT NULL DEFAULT 24 AFTER `reminders_enabled`;

-- 3. Configuration technique non sensible (mode DEMO / REAL, URL de base, plafond de tentatives)
-- Aucun mot de passe, clé API ou jeton secret n'est stocké dans cette table.
CREATE TABLE IF NOT EXISTS `notification_settings` (
    `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `setting_key` VARCHAR(32) NOT NULL UNIQUE,
    `mode` ENUM('DEMO', 'REAL') NOT NULL DEFAULT 'DEMO',
    `base_url` VARCHAR(255) NULL,
    `max_retry_attempts` INT NOT NULL DEFAULT 4,
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT `chk_notif_settings_retries` CHECK (`max_retry_attempts` BETWEEN 1 AND 10)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT IGNORE INTO `notification_settings` (`setting_key`, `mode`, `base_url`, `max_retry_attempts`)
VALUES ('GLOBAL', 'DEMO', 'http://localhost:8081/event-booking-platform', 4);

-- 4. File transactionnelle Outbox & historique des notifications (notifications)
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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
