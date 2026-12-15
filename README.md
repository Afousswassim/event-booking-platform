# Evently — Plateforme de réservation d'événements (`event-booking-platform`)

Application web académique développée en **Java 21** et **Jakarta EE 11** suivant une architecture MVC en couches (**JSP / JSTL → AuthFilter → Servlets → Services → Repositories JPA → MariaDB / MySQL**), déployée sur **WildFly 41**.

---

## 1. Fonctionnalités principales

- **Catalogue public & Authentification** : recherche et filtrage d'événements publiés, pages détails avec jauge de capacité, inscription/connexion sécurisée BCrypt, protection CSRF et pages d'erreur thématiques (`403`, `404`, `500`).
- **Espace administrateur complet (`/admin`)** : tableau de bord KPI temps réel, gestion des événements et catégories, suivi des réservations, **règles métier dynamiques globales et par événement** (`/admin/rules`).
- **Distribution au guichet & Espace agent (`/agent`)** : distribution de billets pour clients existants ou bénéficiaires sans compte (`GUICHET`), protection d'idempotence, impression individuelle/groupée et validation par QR Code (`/agent/tickets`).
- **Liens d'invitation (`/admin/invitations`, `/invite/{token}`)** : jetons cryptographiques aléatoires, suivi d'utilisations, révocation sans impact sur les réservations confirmées, reprise fluide après connexion.
- **Priorités et quotas (`/admin/priorities`)** : niveaux `STANDARD`, `PRIORITY`, `VIP` (globaux ou ciblés par événement), quotas protégés, consommation déterministe (`VIP → PRIORITY → PUBLIC`) et libération automatique avant l'événement.
- **Annulations et suivi des remboursements (`/admin/cancellations`, `/client/cancellations`)** : modes `AUTOMATIC` et `ADMIN_APPROVAL`, motif obligatoire paramétrable, retrait client, annulation administrative directe/complète d'événement et suivi administratif des remboursements théoriques.
- **Notifications E-mail et SMS (`/admin/notifications`, `/client/notifications`)** : file persistante **Transactional Outbox**, traitement asynchrone géré (`ManagedScheduledExecutorService` + timer `@Singleton` `NotificationScheduler`), boîte de démonstration `DEMO` (`SIMULATED`), fournisseurs `REAL` (`SmtpEmailProvider` & `TwilioSmsProvider`) sans secrets stockés en base et isolation stricte via `initial_mode`.

---

## 2. Prérequis et installation locale

- **JDK** : Java 21 (Eclipse Adoptium 21)
- **Build** : Maven 3.9+
- **Serveur** : WildFly 41.0.1.Final (port HTTP configuré localement sur `8081`)
- **Base de données** : MariaDB (XAMPP, port `3307`, base `event_booking`, compatible MySQL 8)

### Initialisation de la base de données
```sql
-- Nouvelle installation complète :
SOURCE schema.sql;

-- Ou mise à jour non destructive d'une base existante (Phases 2 → 8) :
SOURCE migrations/phase2_booking_rules.sql;
SOURCE migrations/phase3_counter_distribution.sql;
SOURCE migrations/phase4_invitations.sql;
SOURCE migrations/phase5_priorities.sql;
SOURCE migrations/phase6_cancellations.sql;
SOURCE migrations/phase7_notifications.sql;
SOURCE migrations/phase8_audit_fixes.sql;
```

### Compilation, tests et packaging
```powershell
mvn clean package
```
- Dernière exécution complète vérifiée : **130 tests automatisés** (`Failures: 0, Errors: 0, Skipped: 0`) et génération du WAR `target/event-booking-platform.war`.

### Déploiement sur WildFly
1. Copier `target/event-booking-platform.war` vers `<WILDFLY_HOME>/standalone/deployments/`.
2. Démarrer WildFly (`standalone.bat`) avec la datasource configurée sur `event_booking` (`127.0.0.1:3307`).
3. Accéder à l'application : **http://localhost:8081/event-booking-platform/**

*(Pour activer les envois réels SMTP/Twilio, consulter [NOTIFICATIONS.md](NOTIFICATIONS.md) et [`.env.notifications.example`](.env.notifications.example).)*

---

## 3. Documentation détaillée (`docs/`)

- [Architecture technique (`docs/ARCHITECTURE.md`)](docs/ARCHITECTURE.md)
- [Catalogue des fonctionnalités (`docs/FUNCTIONALITIES.md`)](docs/FUNCTIONALITIES.md)
- [Schéma & migrations (`docs/DATABASE.md`)](docs/DATABASE.md)
- [Rapport de tests automatisés (`docs/TEST_REPORT.md`)](docs/TEST_REPORT.md)
- [Guide de soutenance (`docs/DEMO_GUIDE.md`)](docs/DEMO_GUIDE.md)
- [Matrice de traçabilité (`docs/REQUIREMENTS_TRACEABILITY.md`)](docs/REQUIREMENTS_TRACEABILITY.md)
- [Système de notifications (`NOTIFICATIONS.md`)](NOTIFICATIONS.md)
- **Diagrammes UML & Architecture (`docs/uml/`)** :
  - `01-use-cases.mmd` (Cas d'utilisation)
  - `02-er-database.mmd` (Modèle Entité-Association)
  - `03-domain-classes.mmd` (Diagramme de classes)
  - `04-architecture-layers.mmd` (Architecture en couches)
  - `05-booking-sequence.mmd` (Séquence de réservation centralisée)
  - `06-counter-validation-sequence.mmd` (Séquence guichet & contrôle QR)
  - `07-invitation-sequence.mmd` (Séquence invitation & reprise après auth)
  - `08-cancellation-refund-sequence.mmd` (Séquence annulation & remboursement)
  - `09-notification-outbox-sequence.mmd` (Séquence Outbox e-mail/SMS)
  - `10-priority-quota-activity.mmd` (Algorithme d'allocation des quotas)
  - `11-ticket-state.mmd` (Cycle de vie d'un billet)
  - `12-cancellation-state.mmd` (Cycle de vie d'une demande d'annulation)
