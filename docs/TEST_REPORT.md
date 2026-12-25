# Rapport des tests automatisés et vérifications — Evently

## 1. Synthèse de l'exécution `mvn clean package` (Phase 8)

- **Commande exécutée** : `mvn clean package` (Java 21, Maven Surefire 3.2.5, JUnit 5.11.4, H2 2.4.240 en mode compatibilité MySQL)
- **Résultat global** : **`Tests run: 130, Failures: 0, Errors: 0, Skipped: 0`** — **BUILD SUCCESS** (WAR généré dans `target/event-booking-platform.war`).

---

## 2. Détail par classe de test

| Classe de test | Tests | Échecs | Erreurs | Ignorés | Domaine couvert |
|---|---|---|---|---|---|
| `com.eventbooking.controller.AdminServletTest` | 10 | 0 | 0 | 0 | Contrôleurs admin (événements, catégories, réservations, règles, invitations, priorités, annulations, notifications) |
| `com.eventbooking.controller.AgentServletTest` | 3 | 0 | 0 | 0 | Tableau de bord agent, distribution au guichet (idempotence), historique & impression |
| `com.eventbooking.controller.AuthServletTest` | 17 | 0 | 0 | 0 | Connexion, inscription, déconnexion, profil client, anti-open-redirect |
| `com.eventbooking.controller.InviteServletTest` | 4 | 0 | 0 | 0 | Parcours public `/invite/{token}`, préservation contexte avant auth, refus non-CLIENT |
| `com.eventbooking.security.AuthFilterTest` | 32 | 0 | 0 | 0 | Restriction par rôle (`CLIENT`/`AGENT`/`ADMIN`), redirections, page 403 vs JSON, CSRF |
| `com.eventbooking.service.AdminServicesTest` | 3 | 0 | 0 | 0 | Agrégations KPI réelles du tableau de bord administrateur & recherche |
| `com.eventbooking.service.BookingRulesServiceTest` | 5 | 0 | 0 | 0 | Règle globale, surcharges événement, rétablissement global, validation bornes |
| `com.eventbooking.service.CancellationServiceTest` | 7 | 0 | 0 | 0 | Modes `AUTOMATIC`/`ADMIN_APPROVAL`, retrait, refus motivé, annulation directe/événement, suivi remboursements |
| `com.eventbooking.service.ConcurrencyTest` | 1 | 0 | 0 | 0 | Transactions concurrentes de réservation contre surbooking |
| `com.eventbooking.service.CounterDistributionTest` | 4 | 0 | 0 | 0 | Distribution guichet (client existant & sans compte), plafonds, traçabilité `GUICHET` |
| `com.eventbooking.service.EventServiceTest` | 6 | 0 | 0 | 0 | CRUD événements, statuts, blocage réduction capacité, suppression sécurisée |
| `com.eventbooking.service.InvitationServiceTest` | 5 | 0 | 0 | 0 | Jetons cryptographiques, expiration, épuisement, révocation, unicité par client |
| `com.eventbooking.service.NotificationServiceTest` | 8 | 0 | 0 | 0 | Outbox transactionnel, rollback, backoff `1m/5m/15m`, reprise crash `PROCESSING`, concurrence batch, rappels, isolation stricte `DEMO`/`REAL` (`initialMode`), contrat HTTP loopback `TwilioSmsProvider`, garde SMTP/SMS |
| `com.eventbooking.service.Phase8IntegrationAuditTest` | 2 | 0 | 0 | 0 | Concurrence `ONLINE` vs `GUICHET`, `ONLINE` vs `INVITATION`, double usage d'invitation unique, double réservation quota `VIP`, double validation QR `TicketService`, réduction concurrente de capacité |
| `com.eventbooking.service.PriorityServiceTest` | 6 | 0 | 0 | 0 | Niveaux `STANDARD`/`PRIORITY`/`VIP`, surcharge événement > globale, expiration, libération auto des quotas |
| `com.eventbooking.service.ReservationServiceTest` | 6 | 0 | 0 | 0 | Création centralisée `createBooking(...)`, capacités, délais limites, intégrité billets |
| `com.eventbooking.service.TicketServiceTest` | 4 | 0 | 0 | 0 | Génération codes uniques, validation à l'entrée, refus `UTILISE` / `ANNULE` |
| `com.eventbooking.service.UserServiceTest` | 5 | 0 | 0 | 0 | Profil client, téléphone E.164, mots de passe BCrypt, unicité e-mail |
| `com.eventbooking.util.QrCodeServiceTest` | 2 | 0 | 0 | 0 | Génération matrice QR Code ZXing et unicité |
| **Total** | **130** | **0** | **0** | **0** | **100 % de réussite sur la suite automatisée** |

---

## 3. Vérifications complémentaires (Base de données & Sécurité)

- **Installation propre `schema.sql`** : exécutée et validée sur une base temporaire MariaDB `event_booking_schema_check` (11 tables créées sans erreur, puis base temporaire supprimée).
- **Migration non destructive Phase 8** : `migrations/phase8_audit_fixes.sql` appliquée sur la base locale `event_booking` (MariaDB port 3307) avec conservation intégrale des données existantes.
- **Limites explicitement documentées** :
  - L'envoi réel SMTP et Twilio n'a pas été exécuté contre de véritables comptes externes payants lors de la soutenance : `SmtpEmailProvider` et `TwilioSmsProvider` ont été validés unitairement et sur serveur HTTP loopback local (`127.0.0.1`), et la plateforme fonctionne en mode `DEMO` (`SIMULATED`) en environnement local.
  - La compatibilité MySQL 8 du schéma DDL est vérifiée statiquement ; l'exécution locale en direct s'appuie sur MariaDB 10.4 (XAMPP, port 3307) et H2 2.4.240 (tests).
