-- =====================================================================
-- MIGRATION PHASE 6 (NON DESTRUCTIVE) : Annulations & Suivi des remboursements
-- Compatible MariaDB 10.4+ / MySQL 8.0+
-- Préserve intégralement les réservations, billets, invitations, priorités et quotas.
-- =====================================================================

USE `event_booking`;

-- 1. Enrichissement des règles d'annulation et politique de remboursement théorique
ALTER TABLE `booking_rules`
    ADD COLUMN IF NOT EXISTS `cancellation_mode` ENUM('AUTOMATIC', 'ADMIN_APPROVAL') NOT NULL DEFAULT 'AUTOMATIC' AFTER `cancellation_cutoff_hours`,
    ADD COLUMN IF NOT EXISTS `cancellation_reason_required` TINYINT(1) NOT NULL DEFAULT 0 AFTER `cancellation_mode`,
    ADD COLUMN IF NOT EXISTS `invitation_cancellations_enabled` TINYINT(1) NOT NULL DEFAULT 1 AFTER `cancellation_reason_required`,
    ADD COLUMN IF NOT EXISTS `refund_policy` ENUM('NONE', 'PARTIAL', 'FULL') NOT NULL DEFAULT 'NONE' AFTER `invitation_cancellations_enabled`,
    ADD COLUMN IF NOT EXISTS `refund_rate_percent` INT NOT NULL DEFAULT 0 AFTER `refund_policy`;

-- 2. Traçabilité tarifaire et d'annulation sur les réservations
ALTER TABLE `reservations`
    ADD COLUMN IF NOT EXISTS `unit_price` DECIMAL(10, 2) NULL AFTER `allocated_public_places`,
    ADD COLUMN IF NOT EXISTS `total_amount` DECIMAL(12, 2) NULL AFTER `unit_price`,
    ADD COLUMN IF NOT EXISTS `cancelled_at` DATETIME NULL AFTER `total_amount`,
    ADD COLUMN IF NOT EXISTS `cancelled_by` BIGINT NULL AFTER `cancelled_at`,
    ADD COLUMN IF NOT EXISTS `cancellation_reason` VARCHAR(500) NULL AFTER `cancelled_by`;

-- Rétro-remplissage du tarif historique pour les réservations existantes sans tarif figé
UPDATE `reservations` r
JOIN `events` e ON e.`id` = r.`event_id`
SET r.`unit_price` = COALESCE(r.`unit_price`, e.`prix`),
    r.`total_amount` = COALESCE(r.`total_amount`, ROUND(e.`prix` * r.`quantite`, 2))
WHERE r.`unit_price` IS NULL OR r.`total_amount` IS NULL;

-- 3. Traçabilité du quota réellement consommé par chaque billet individuel
ALTER TABLE `tickets`
    ADD COLUMN IF NOT EXISTS `consumed_bucket` ENUM('STANDARD', 'PRIORITY', 'VIP') NULL AFTER `date_utilisation`;

-- 4. Table des demandes et décisions d'annulation & suivi des remboursements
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
    CONSTRAINT `fk_cancel_req_reservation` FOREIGN KEY (`reservation_id`)
        REFERENCES `reservations` (`id`)
        ON UPDATE CASCADE,
    CONSTRAINT `fk_cancel_req_event` FOREIGN KEY (`event_id`)
        REFERENCES `events` (`id`)
        ON UPDATE CASCADE,
    CONSTRAINT `fk_cancel_req_beneficiary` FOREIGN KEY (`beneficiary_user_id`)
        REFERENCES `users` (`id`)
        ON UPDATE CASCADE,
    CONSTRAINT `fk_cancel_req_requester` FOREIGN KEY (`requested_by_user_id`)
        REFERENCES `users` (`id`)
        ON UPDATE CASCADE,
    CONSTRAINT `fk_cancel_req_processor` FOREIGN KEY (`processed_by_user_id`)
        REFERENCES `users` (`id`)
        ON UPDATE CASCADE,
    CONSTRAINT `fk_cancel_req_refund_user` FOREIGN KEY (`refund_updated_by_user_id`)
        REFERENCES `users` (`id`)
        ON UPDATE CASCADE,
    CONSTRAINT `chk_cancel_refund_rate` CHECK (`applied_refund_percent` BETWEEN 0 AND 100),
    CONSTRAINT `chk_cancel_amounts` CHECK (`initial_amount` >= 0 AND `refundable_amount` >= 0 AND `non_refundable_amount` >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 5. Intégration non destructive des éventuelles anciennes réservations annulées sans trace (sans inventer de motif/paiement)
INSERT INTO `cancellation_requests` (
    `reservation_id`, `event_id`, `beneficiary_user_id`, `requested_by_user_id`,
    `mode`, `status`, `active_lock`, `created_at`,
    `initial_amount`, `applied_refund_percent`, `refundable_amount`, `non_refundable_amount`, `refund_status`
)
SELECT
    r.`id`,
    r.`event_id`,
    r.`user_id`,
    r.`user_id`,
    'AUTOMATIC',
    'APPROVED',
    NULL,
    r.`date_reservation`,
    COALESCE(r.`total_amount`, ROUND(e.`prix` * r.`quantite`, 2)),
    0,
    0.00,
    COALESCE(r.`total_amount`, ROUND(e.`prix` * r.`quantite`, 2)),
    'NOT_APPLICABLE'
FROM `reservations` r
JOIN `events` e ON e.`id` = r.`event_id`
WHERE r.`statut` = 'ANNULEE'
  AND NOT EXISTS (
      SELECT 1 FROM `cancellation_requests` cr WHERE cr.`reservation_id` = r.`id`
  );
