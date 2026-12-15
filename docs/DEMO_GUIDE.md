# Guide de démonstration pour la soutenance — Evently

Ce guide présente un scénario structuré de démonstration en mode **`DEMO`** (sans envoi SMTP/Twilio externe payant) sur `http://localhost:8081/event-booking-platform/`.

---

## 1. Comptes de démonstration

| Rôle | Adresse e-mail | Accès principal |
|---|---|---|
| Administrateur | `admin@evently.ma` | `/admin` |
| Agent de guichet / contrôle | `agent@evently.ma` | `/agent` |
| Client VIP / standard | Comptes clients existants en base (ex. `sara@evently.ma`, `client@evently.ma`) ou inscription libre via `/register` | `/client`, `/my-reservations`, `/my-tickets`, `/client/notifications` |

*(Ne jamais conserver ni partager de secrets de production ; l'authentification utilise BCrypt et les jetons CSRF sont obligatoires sur toute action POST.)*

---

## 2. Préparation avant la soutenance

1. Démarrer MariaDB (XAMPP, port `3307`, base `event_booking`).
2. Vérifier que WildFly 41 répond sur `http://localhost:8081/event-booking-platform/`.
3. Se connecter en **ADMIN** → ouvrir `/admin/notifications/settings` et vérifier :
   - **Mode actif** : `DEMO (Simulée)` ;
   - Aucune variable SMTP/SMS sensible stockée en base.
4. Ouvrir `/admin/rules` : vérifier les paramètres globaux (réservations autorisées, plafond global, annulations automatiques) et montrer une surcharge spécifique (ex. événement **#13** pour les priorités, **#16** pour les notifications & annulations).

---

## 3. Parcours de démonstration recommandé (10–12 minutes)

### Étape 1 — Parcours Visiteur (`/`, `/events`)
- Filtrer le catalogue par catégorie, lieu ou date.
- Ouvrir une fiche événement publiée : montrer la jauge des places disponibles, le prix unitaire et les conditions.
- Tester une URL inexistante (ex. `/events/999999` ou route invalide) pour montrer la page 404 cohérente avec le thème Evently.

### Étape 2 — Distribution au guichet (`AGENT`, `/agent`)
- Se connecter sur `/agent` : montrer les KPI réels et les événements ouverts au guichet.
- Aller sur `/agent/counter`, distribuer un billet à un bénéficiaire sans compte (`GUICHET`, coordonnées facultatives).
- Consulter `/agent/distributions/{id}` et ouvrir la vue imprimable avec QR Code unique (`VALIDE`).
- Aller sur `/agent/tickets` : scanner/valider un billet `VALIDE` → il passe à `UTILISE` ; tenter une seconde validation → refus explicite.

### Étape 3 — Règles métier, Priorités & Quotas (`ADMIN`, `/admin/rules`, `/admin/priorities`)
- Sur l'événement **#13** (*Sommet Innovation & Priorités*), présenter les quotas `VIP` / `PRIORITY` et le délai de libération automatique avant l'événement.
- Sur `/admin/priorities`, montrer une attribution globale et une attribution spécifique à un événement (prioritaire sur la règle globale).
- Réserver avec un client `VIP` puis un client `STANDARD` pour illustrer la consommation dédiée des quotas et la protection des places réservées.

### Étape 4 — Liens d'invitation (`ADMIN` & `CLIENT`, `/admin/invitations`, `/invite/{token}`)
- Créer une invitation (ou consulter une invitation active existante), copier le lien `/invite/{token}`.
- Dans une fenêtre client (ou visiteur → redirection après connexion), ouvrir `/invite/{token}` : montrer que l'ouverture simple ne consomme aucune utilisation, puis confirmer 1 réservation (`INVITATION`) → `used_count` s'incrémente et la seconde tentative du même client est refusée.
- Montrer une invitation expirée ou révoquée (`REVOKED` / `EXPIRED`) : accès refusé proprement sans fuite d'information.

### Étape 5 — Annulations & suivi des remboursements (`CLIENT` & `ADMIN`)
- Sur `/my-reservations`, ouvrir un événement configuré en mode `ADMIN_APPROVAL` (ex. demande **`ANN-15`**) : soumettre ou consulter une demande en attente (`PENDING`), montrer un retrait ou une décision.
- Sur `/admin/cancellations`, traiter une demande (`APPROVE` ou `REJECT` avec motif obligatoire) et mettre à jour le suivi administratif du remboursement (`PROCESSED_MANUALLY`).
- Depuis `/admin/reservations/{id}`, montrer l'annulation administrative directe avec motif obligatoire et traçabilité complète.

### Étape 6 — Notifications e-mail/SMS & boîte client (`ADMIN` & `CLIENT`)
- Ouvrir `/admin/notifications/demo` : afficher l'aperçu HTML Evently et l'aperçu SMS mobile avec le statut **Simulée (`SIMULATED`)**.
- Ouvrir `/admin/notifications` : montrer les statuts (`SIMULATED`, `FAILED` contrôlé, `SKIPPED`), l'isolation stricte entre `initialMode = DEMO` et `REAL`.
- Revenir côté client sur `/client/notifications` : vérifier les badges bien espacés (canal, statut, nouveauté, référence) et marquer les notifications comme lues.
