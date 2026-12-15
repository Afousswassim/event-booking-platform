# Système de Notifications E-mail et SMS — Evently (Phase 7)

Ce document décrit l'architecture du module de notifications transactionnelles d'**Evently**, les modes **DEMO** et **REAL**, la configuration **SMTP (Jakarta Mail)** et **SMS (Twilio HTTPS)** sous Windows / WildFly 41, ainsi que les limites et la procédure de démonstration.

---

## 1. Architecture générale (Transactional Outbox)

1. **Enfilement transactionnel** : lors d'une opération métier (`ReservationService`, `CancellationService`, `EventService`, `InvitationService`, `PriorityService`), `NotificationService` enregistre les notifications activées dans la table `notifications` **dans la même transaction JTA** que l'entité métier.
2. **Garantie de rollback** : si la réservation ou l'annulation échoue et effectue un rollback, aucune notification n'est conservée ni envoyée.
3. **Découplage asynchrone géré par Jakarta EE** :
   - Après commit réussi (`TransactionPhase.AFTER_SUCCESS`), `NotificationDispatcher` soumet le traitement à `ManagedScheduledExecutorService` (`java:jboss/ee/concurrency/scheduler/default`). Aucun thread Java non géré n'est créé et aucun appel réseau n'est exécuté sous verrou de réservation.
   - Le timer EJB `@Singleton @Startup` `NotificationScheduler` exécute un cycle périodique (toutes les 15 secondes sur WildFly) :
     - Génération des rappels (`EVENT_REMINDER`) pour les événements publiés dans leur fenêtre `reminder_hours_before` ;
     - Reprise des notifications bloquées en état `PROCESSING` depuis plus de 3 minutes après un crash ou redémarrage ;
     - Traitement des notifications `PENDING` ou `FAILED` arrivées à échéance (`next_retry_at <= now`).

---

## 2. Modes DEMO et REAL

- **Mode `DEMO` (actif par défaut pour la soutenance)** :
  - Aucun compte externe n'est requis et aucun appel réseau n'est effectué.
  - Les véritables contenus HTML, texte brut et SMS sont générés et enregistrés en base avec le statut **`SIMULATED`** (*Simulée*).
  - Consultables dans la boîte de démonstration : `/admin/notifications/demo`.
  - Un message simulé n'est jamais présenté comme un envoi réel.
- **Mode `REAL`** :
  - Utilise `SmtpEmailProvider` (Jakarta Mail / Mail Session WildFly) et `TwilioSmsProvider` (`HttpClient` HTTPS Twilio).
  - Un message accepté par le fournisseur reçoit le statut **`SENT`** (*Acceptée par fournisseur*) avec son `provider_message_id`.
  - Le statut **`DELIVERED`** (*Livrée*) n'est utilisé que lorsqu'une confirmation de livraison fiable est disponible ; il n'est jamais inventé.
  - **En cas d'absence d'identifiants en mode `REAL`, aucune bascule silencieuse vers `DEMO` n'a lieu** : la notification passe en `FAILED` permanent avec une erreur explicite sans secret.

---

## 3. Configuration des fournisseurs (aucun secret en base ni dans le dépôt)

Les paramètres métier (activation par canal/type, rappels) se gèrent dans `/admin/rules`.  
Le mode technique (`DEMO` / `REAL`), l'URL de base (`baseUrl`) et le plafond de tentatives se règlent dans `/admin/notifications/settings`.  
Les identifiants techniques se configurent **uniquement** par variables d'environnement ou propriétés système JVM (`-D...`) :

### E-mail (SMTP / Jakarta Mail)
| Variable d'environnement | Propriété JVM alternative | Description | Exemple indicatif |
|---|---|---|---|
| `SMTP_HOST` | `evently.smtp.host` | Hôte du serveur SMTP | `smtp.mailtrap.io` ou `smtp.gmail.com` |
| `SMTP_PORT` | `evently.smtp.port` | Port SMTP | `587` (STARTTLS) |
| `SMTP_USERNAME` | `evently.smtp.username` | Identifiant SMTP | `utilisateur@exemple.com` |
| `SMTP_PASSWORD` | `evently.smtp.password` | Mot de passe / mot de passe d'application | *(secret, ne jamais commiter)* |
| `SMTP_FROM` | `evently.smtp.from` | Adresse expéditeur validée | `no-reply@evently.example` |
| `SMTP_TLS_ENABLED` | `evently.smtp.tls` | Exiger STARTTLS (`true` par défaut) | `true` |
| `SMTP_JNDI_NAME` | `evently.smtp.jndi` | Optionnel : Mail Session WildFly si `SMTP_HOST` non défini | `java:jboss/mail/Default` |
| `EVENTLY_BASE_URL` | `evently.baseUrl` | URL de base des liens absolus | `http://localhost:8081/event-booking-platform` |

### SMS (Twilio API REST HTTPS)
| Variable d'environnement | Propriété JVM alternative | Description | Exemple indicatif |
|---|---|---|---|
| `SMS_ACCOUNT_SID` | `evently.sms.accountSid` | Identifiant de compte Twilio | `ACxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx` |
| `SMS_AUTH_TOKEN` | `evently.sms.authToken` | Jeton d'authentification Twilio | *(secret, ne jamais commiter)* |
| `SMS_FROM` | `evently.sms.from` | Numéro expéditeur Twilio E.164 | `+15550001234` |

Un modèle sans secret est fourni dans [`.env.notifications.example`](.env.notifications.example).

---

## 4. Procédure sous Windows & WildFly

1. Copier `.env.notifications.example` hors du dépôt ou définir les variables dans le terminal PowerShell avant de démarrer WildFly :
   ```powershell
   $env:SMTP_HOST = "sandbox.smtp.mailtrap.io"
   $env:SMTP_PORT = "587"
   $env:SMTP_USERNAME = "<votre_user>"
   $env:SMTP_PASSWORD = "<votre_password>"
   $env:SMTP_FROM = "no-reply@evently.example"
   $env:SMTP_TLS_ENABLED = "true"
   # Pour Twilio SMS :
   $env:SMS_ACCOUNT_SID = "<AC...>"
   $env:SMS_AUTH_TOKEN = "<votre_token>"
   $env:SMS_FROM = "<+1...>"
   ```
2. (Re)démarrer `standalone.bat` afin que le processus JVM hérite des variables.
3. Dans l'interface `/admin/notifications/settings`, vérifier que **État SMTP** et/ou **État SMS** affichent **Configuré**, puis passer le mode technique à **Réel (SMTP / Twilio)** et enregistrer.

### Procédure de test d'un véritable e-mail / SMS
- **Test e-mail** : activer `EMAIL` sur un événement de test dans `/admin/rules`, utiliser de préférence un serveur SMTP de bac à sable (ex. Mailtrap / Mailpit local) pour éviter tout envoi vers de vrais tiers, effectuer une réservation puis inspecter `/admin/notifications` (statut `SENT` + `providerMessageId`).
- **Test SMS** : configurer Twilio (compte d'essai ou réel, voir coûts opérateur ci-dessous ; numéro de destination vérifié au format `+2126...` / E.164), activer `SMS` sur l'événement, distribuer au guichet avec le numéro vérifié, puis vérifier le statut `SENT` et le SID Twilio (`SM...`).

---

## 5. Statuts, gestion des erreurs et nouvelles tentatives

| Statut | Signification |
|---|---|
| `PENDING` | Enregistrée en Outbox dans la transaction métier, en attente d'envoi |
| `PROCESSING` | Réclamée par un worker sous verrou court (récupérée après 3 min si crash) |
| `SIMULATED` | Contenu généré en mode `DEMO` sans appel externe |
| `SENT` | Acceptée par le fournisseur SMTP ou Twilio (sans garantie de lecture finale) |
| `DELIVERED` | Livrée (uniquement si preuve fiable disponible) |
| `FAILED` | Échec technique ou permanent (`attempts / maxAttempts`, message nettoyé sans secrets) |
| `SKIPPED` | Ignorée proprement (canal désactivé avant traitement ou coordonnée absente/invalide) |
| `CANCELLED` | Annulée manuellement ou devenue obsolète (rappel après report/annulation) |

**Politique de reprise (`NotificationDispatcher`)** :
- Tentative 1 : immédiate après commit (`AFTER_SUCCESS` ou cycle planifié).
- Nouvelles tentatives sur **erreur temporaire / réseau uniquement** : après **1 min**, puis **5 min**, puis **15 min** (jusqu'à `max_retry_attempts`, 4 par défaut).
- **Erreurs permanentes** (`INVALID_EMAIL`, `INVALID_PHONE`, `INVALID_CREDENTIALS`, `PROVIDER_NOT_CONFIGURED`, HTTP 4xx Twilio hors 429) : arrêt immédiat sans relance automatique inutile.
- **Résultat incertain** (timeout HTTP/SMTP après envoi réseau) : relance automatique suspendue pour limiter le risque de double envoi ; l'administrateur décide ensuite depuis `/admin/notifications/{id}`.

---

## 6. Prérequis externes, coûts et limitations connues

- **Prérequis & coûts** : l'envoi réel nécessite un relais SMTP (gratuit en bac à sable Mailpit/Mailtrap ou selon offre fournisseur) et, pour Twilio, un compte Twilio actif (les SMS internationaux facturent par segment : 160 car. GSM-7 ou 70 car. Unicode avec accents français).
- **Limitation d'idempotence fournisseur** : la clé d'idempotence `idempotency_key` empêche strictement les doublons internes dans la base Evently, mais les protocoles SMTP standards et l'API Messages Twilio sans clé d'idempotence externe peuvent occasionner un second acheminement si une coupure réseau survient après acceptation par le fournisseur avant réception de la réponse HTTP/SMTP.
- **Absence d'envoi réel actuel** : sans identifiants externes définis dans l'environnement local, la plateforme fonctionne exclusivement en mode **`DEMO` (`SIMULATED`)**.
- **Isolation stricte `initial_mode` (Phase 8)** : chaque notification conserve son `initial_mode` (`DEMO` ou `REAL`) choisi à sa création en base (`notifications.initial_mode`). Une bascule globale ultérieure vers `DEMO` ne transforme jamais un échec `REAL` en `SIMULATED` et bloque toute relance manuelle hors mode ; inversement, une notification née en `DEMO` est marquée `SKIPPED` si le mode global passe en `REAL`, sans jamais déclencher d'envoi SMTP/Twilio externe.

---

## 7. Scénario rapide pour la soutenance (mode DEMO)
1. Se connecter en **ADMIN** (`admin@evently.ma`) → vérifier `/admin/notifications/settings` (mode `DEMO`).
2. Sur l'événement de démonstration dédié, vérifier dans `/admin/rules` que **E-mails** et **SMS** sont activés.
3. Réserver en ligne avec un client ou distribuer au guichet avec l'agent (`/agent/counter`) ou envoyer une invitation (`/admin/invitations/{id}`).
4. Ouvrir la boîte de démonstration `/admin/notifications/demo` pour présenter le rendu HTML Evently de l'e-mail et l'aperçu mobile SMS avec statut **Simulée**.
5. Se connecter en **CLIENT** → ouvrir `/client/notifications` et marquer une notification comme lue.
