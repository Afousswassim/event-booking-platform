# Schéma relationnel et migrations — Evently

## 1. Vue d'ensemble des 11 tables (`schema.sql`)

| Table | Rôle métier | Clés étrangères / contraintes notables |
|---|---|---|
| `users` | Comptes (`CLIENT`, `ADMIN`, `AGENT`), `email` unique, `telephone` optionnel, `password_hash` BCrypt | `UNIQUE(email)` |
| `categories` | Catégories d'événements | — |
| `events` | Événements (`BROUILLON`, `PUBLIE`, `TERMINE`, `ANNULE`), capacité, prix | `FK category_id -> categories(id) ON DELETE RESTRICT`, `CHECK(capacite > 0)`, `CHECK(prix >= 0)` |
| `reservations` | Réservations `ONLINE`, `GUICHET`, `INVITATION` ; instantanés tarifaires, priorité, quotas alloués, bénéficiaire sans compte | `FK event_id`, `FK user_id` (nullable pour guichet sans compte), `FK agent_id`, `FK invitation_id`, `UNIQUE(invitation_id, user_id)` |
| `invitations` | Liens d'invitation à jeton cryptographique unique (`token`), `max_uses`, `used_count`, `revoked` | `UNIQUE(token)`, `FK event_id`, `FK created_by`, `CHECK(used_count >= 0 AND used_count <= max_uses)` |
| `priority_assignments` | Attributions de priorité `PRIORITY`/`VIP` globales (`event_id IS NULL`) ou ciblées, avec expiration optionnelle | `FK user_id`, `FK event_id`, `FK assigned_by` |
| `tickets` | Billets nominatifs à `code_unique` + suivi de quota consommé (`consumed_bucket`: `STANDARD`, `PRIORITY`, `VIP`) | `UNIQUE(code_unique)`, `FK reservation_id ON DELETE CASCADE` |
| `booking_rules` | Règles globales (`rule_key='GLOBAL'`, `event_id IS NULL`) et surcharges par événement | `UNIQUE(rule_key)`, `UNIQUE(event_id)`, `FK event_id ON DELETE CASCADE` |
| `cancellation_requests` | Demandes & décisions (`AUTOMATIC`, `ADMIN_APPROVAL`, `ADMIN_DIRECT`, `EVENT_CANCELLATION`) et suivi des remboursements | `UNIQUE(reservation_id, active_lock)` (au plus 1 demande active par réservation), `FK` vers `reservations`, `events`, `users` |
| `notification_settings` | Configuration technique non sensible (`setting_key='GLOBAL'`, `mode` `DEMO`/`REAL`, `base_url`, `max_retry_attempts`) | `UNIQUE(setting_key)` |
| `notifications` | File persistante **Transactional Outbox** (`EMAIL`/`SMS`, `initial_mode`, `mode`, `status`, `idempotency_key`, tentatives) | `UNIQUE(idempotency_key)`, index `(status, next_retry_at)`, `(user_id, created_at)` |

---

## 2. Scripts de migration non destructifs (`migrations/`)

| Script | Phase | Évolutions principales |
|---|---|---|
| `migrations/phase2_booking_rules.sql` | Phase 2 | Création de `booking_rules` et initialisation de la règle `GLOBAL` par défaut |
| `migrations/phase3_counter_distribution.sql` | Phase 3 | Extension de `reservations` (`source`, `agent_id`, bénéficiaire sans compte) et règles guichet |
| `migrations/phase4_invitations.sql` | Phase 4 | Création de `invitations`, ajout de `INVITATION` dans `reservations.source` et contrainte `(invitation_id, user_id)` |
| `migrations/phase5_priorities.sql` | Phase 5 | Création de `priority_assignments`, ajout des colonnes de priorité/quotas sur `reservations`, `tickets` et `booking_rules` |
| `migrations/phase6_cancellations.sql` | Phase 6 | Création de `cancellation_requests`, ajout des colonnes tarifaires/annulation sur `reservations` et politiques de remboursement sur `booking_rules` |
| `migrations/phase7_notifications.sql` | Phase 7 | Création de `notification_settings` et `notifications` (Outbox), ajout des paramètres de notification sur `booking_rules` |
| `migrations/phase8_audit_fixes.sql` | Phase 8 | Ajout non destructif de `notifications.initial_mode` (`ENUM('DEMO','REAL')`) et réplication de l'existant (`initial_mode = mode`) |

---

## 3. Compatibilité SGBD et vérification

- **MariaDB 10.4 (environnement local XAMPP port 3307)** : toutes les migrations et `schema.sql` ont été testés avec succès sur MariaDB (`schema.sql` validé sur une base temporaire propre `event_booking_schema_check` puis supprimée, données de `event_booking` préservées).
- **MySQL 8** : syntaxe SQL standard (`ENGINE=InnoDB`, `utf8mb4_unicode_ci`, contraintes `CHECK` et `UNIQUE` compatibles MySQL 8.0.16+). *(Note : aucun serveur MySQL 8 autonome n'étant installé sur la machine locale de soutenance, la compatibilité MySQL 8 est vérifiée statiquement.)*
- **Tests automatisés H2** : les tests JPA utilisent H2 2.4.240 en mode compatibilité SQL via `persistence.xml` de test.
