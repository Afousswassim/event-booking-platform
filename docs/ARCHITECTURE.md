# Architecture technique d'Evently (`event-booking-platform`)

## 1. Vue d'ensemble en couches

Evently repose sur une architecture **Jakarta EE 11 / MVC en couches** strictement séparée :

```text
Navigateur (HTML5 / CSS3 / JS)
   │
   ▼  HTTP/HTTPS + Session + CSRF (`X-CSRF-Token` / `csrfToken`)
Filtre de sécurité (`com.eventbooking.security.AuthFilter`)
   │
   ▼
Contrôleurs Servlets (`com.eventbooking.controller.*`)
   │  └─ Redirection ou rendu MVC (`RequestDispatcher.forward("/WEB-INF/views/...")`)
   ▼
Vues JSP / JSTL (`src/main/webapp/WEB-INF/views/...` + `fragments/`)
   │
   ▼
Services métier CDI / JTA (`com.eventbooking.service.*`)
   │  └─ Transactions, verrouillage pessimiste, idempotence, outbox
   ▼
Repositories JPA (`com.eventbooking.repository.*`)
   │  └─ `EntityManager` (`PersistenceUnit` `eventBookingPU`)
   ▼
Base relationnelle MariaDB / MySQL (`schema.sql` + `migrations/`)
```

### Stack technologique (vérifiée dans `pom.xml`)
- **Langage** : Java 21 (`maven.compiler.release = 21`)
- **Plateforme** : Jakarta EE 11 (`jakarta.jakartaee-api:11.0.0`, scope `provided`)
- **Serveur d'applications** : WildFly 41.0.1.Final
- **ORM / Persistance** : JPA / Hibernate (Hibernate ORM 7.4.5.Final en tests H2 ; Hibernate WildFly + Dialect MariaDB en déploiement)
- **Base de données** : MariaDB 10.4 via XAMPP (`127.0.0.1:3307`, base `event_booking`), schéma compatible MySQL 8
- **Sécurité mots de passe** : BCrypt (`at.favre.lib:bcrypt:0.10.2`)
- **QR Codes** : ZXing (`com.google.zxing:core:3.5.4`) via `QrCodeService`
- **Tests** : JUnit 5 (`5.11.4`), Mockito (`5.15.2`), AssertJ (`3.27.3`), H2 (`2.4.240`)

---

## 2. Organisation des packages (`src/main/java/com/eventbooking`)

### `model` (25 classes & enums)
- **Utilisateurs & rôles** : `User`, `Role` (`CLIENT`, `ADMIN`, `AGENT`)
- **Catalogue & événements** : `Category`, `Event`, `EventStatus` (`BROUILLON`, `PUBLIE`, `TERMINE`, `ANNULE`)
- **Réservations & billets** : `Reservation`, `ReservationStatus` (`CONFIRMEE`, `ANNULEE`), `ReservationSource` (`ONLINE`, `GUICHET`, `INVITATION`), `Ticket`, `TicketStatus` (`VALIDE`, `UTILISE`, `ANNULE`)
- **Règles métier** : `BookingRules` (règle `GLOBAL` + surcharges par événement)
- **Invitations** : `EventInvitation`, `InvitationStatus` (`ACTIVE`, `EXPIRED`, `EXHAUSTED`, `REVOKED`)
- **Priorités** : `PriorityLevel` (`STANDARD`, `PRIORITY`, `VIP`), `PriorityAssignment`
- **Annulations & remboursements** : `CancellationRequest`, `CancellationMode` (`AUTOMATIC`, `ADMIN_APPROVAL`), `CancellationProcessingMode` (`AUTOMATIC`, `ADMIN_APPROVAL`, `ADMIN_DIRECT`, `EVENT_CANCELLATION`), `CancellationStatus` (`PENDING`, `APPROVED`, `REJECTED`, `WITHDRAWN`, `EXPIRED`), `RefundPolicy` (`NONE`, `PARTIAL`, `FULL`), `RefundStatus` (`NOT_APPLICABLE`, `PENDING`, `PROCESSED_MANUALLY`, `NOT_REFUNDABLE`)
- **Notifications** : `Notification`, `NotificationType`, `NotificationChannel` (`EMAIL`, `SMS`), `NotificationMode` (`DEMO`, `REAL`), `NotificationStatus`, `NotificationSettings`

### `repository` (10 repositories)
`UserRepository`, `CategoryRepository`, `EventRepository`, `ReservationRepository`, `TicketRepository`, `BookingRulesRepository`, `InvitationRepository`, `PriorityAssignmentRepository`, `CancellationRepository`, `NotificationRepository`.

### `service` (22 classes)
- **Cœur métier** : `AuthService`, `UserService`, `EventService`, `BookingRulesService`, `ReservationService`, `TicketService`, `InvitationService`, `PriorityService`, `CancellationService`
- **Tableaux de bord** : `AdminDashboardService`, `AgentDashboardService`
- **Notifications (Transactional Outbox + Providers)** : `NotificationService`, `NotificationDispatcher`, `NotificationScheduler`, `NotificationQueuedEvent`, `NotificationTemplateService`, `DemoNotificationProvider`, `EmailProvider`, `SmtpEmailProvider`, `SmsProvider`, `TwilioSmsProvider`, `ProviderConfiguration`, `ProviderResult`, `PhoneUtils`

### `controller` (21 classes)
- **Public & Auth** : `EventServlet` (`""`, `"/events/*"`), `AuthServlet` (`"/auth/*"`, `"/login"`, `"/register"`, `"/logout"`), `InviteServlet` (`"/invite/*"`)
- **Espace Client** : `ClientServlet` (`"/client"`, `"/client/profile"`), `ReservationServlet` (`"/my-reservations"`), `ClientCancellationServlet` (`"/client/cancellations"`), `ClientNotificationServlet` (`"/client/notifications"`), `TicketServlet` (`"/my-tickets"`, `"/agent/tickets"`)
- **Espace Agent** : `AgentDashboardServlet` (`"/agent"`), `AgentCounterServlet` (`"/agent/counter"`), `AgentDistributionServlet` (`"/agent/distributions"`, `"/agent/distributions/*"`)
- **Espace Admin** : `AdminDashboardServlet` (`"/admin"`), `AdminEventServlet` (`"/admin/events/*"`), `AdminCategoryServlet` (`"/admin/categories"`), `AdminReservationServlet` (`"/admin/reservations/*"`), `AdminRulesServlet` (`"/admin/rules"`), `AdminInvitationServlet` (`"/admin/invitations/*"`), `AdminPriorityServlet` (`"/admin/priorities/*"`), `AdminCancellationServlet` (`"/admin/cancellations/*"`), `AdminNotificationServlet` (`"/admin/notifications/*"`), `AdminWebHelper`

### `security` (4 classes)
- `AuthFilter` : contrôle d'accès par rôle (`CLIENT`, `ADMIN`, `AGENT`), redirection des pages HTML, page 403 dédiée (`/WEB-INF/views/error/403.jsp`) pour requêtes navigateur vs JSON `{"error":"forbidden"}` pour requêtes API, en-têtes `Cache-Control: no-store` et `X-Content-Type-Options: nosniff`, vérification CSRF obligatoire (`X-CSRF-Token` ou `csrfToken`) sur toutes les mutations HTTP.
- `AuthSession`, `AuthResponse`, `PasswordUtils`.

---

## 3. Flux critiques et intégrité transactionnelle

### 3.1 Centralisation des réservations (`ReservationService.createBooking`)
Les trois canaux (`ONLINE`, `GUICHET`, `INVITATION`) passent par `ReservationService.createBooking(BookingRequest)`.

**Ordre déterministe d'acquisition des verrous (`PESSIMISTIC_WRITE`)** pour éliminer les deadlocks :
1. **`Event`** (`findByIdForUpdate`)
2. **`EventInvitation`** (`findByIdForUpdate`, uniquement pour le canal `INVITATION`)
3. **`Reservation` / `CancellationRequest` / `Ticket`** (pour les flux d'annulation et de validation QR)

Dans la transaction JTA :
1. Résolution des règles effectives via `BookingRulesService.getEffectiveRules(eventId)`.
2. Vérification du statut `PUBLIE`, des délais limites (`reservationCutoffHours`), de l'ouverture du canal (`reservationsEnabled`, `counterDistributionEnabled`, `invitationsEnabled`) et des plafonds (`maxTicketsPerReservation`, `counterMaxTicketsPerOperation`).
3. Calcul du niveau de priorité effectif du client (`PriorityService`), consommation déterministe des quotas (`VIP → PRIORITY → PUBLIC`, avec libération automatique avant événement selon `priorityWindowHours`).
4. Création de la `Reservation` (avec instantané `unitPrice`, `totalAmount`, `priorityLevel`, `allocatedVipPlaces`, `allocatedPriorityPlaces`, `allocatedPublicPlaces`), génération des `Ticket` et `QrCodeService`, puis enfilement Outbox via `NotificationService`.

### 3.2 Transactional Outbox (`NotificationService`, `NotificationDispatcher`, `NotificationScheduler`)
- Les notifications sont persistées dans `notifications` **dans la même transaction** que la réservation, l'annulation, l'invitation ou la modification d'événement.
- Un rollback métier efface automatiquement toute notification associée.
- Après validation de la transaction (`TransactionPhase.AFTER_SUCCESS`), `NotificationDispatcher` traite la file de façon asynchrone via `ManagedScheduledExecutorService` (jamais sous verrou métier).
- `NotificationScheduler` (`@Singleton`, `@Startup`, `@ConcurrencyManagement(BEAN)`, `@TransactionAttribute(NOT_SUPPORTED)`) exécute un cycle périodique léger pour les rappels et reprises sans retenir de transaction longue en base.
- **Isolation stricte `DEMO` / `REAL`** : chaque notification conserve son `initialMode` (`DEMO` ou `REAL`) choisi à sa création ; aucune bascule silencieuse n'est jamais effectuée entre `DEMO` et `REAL`.
