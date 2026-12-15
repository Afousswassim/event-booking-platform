# Catalogue des fonctionnalités d'Evently

Ce document recense les fonctionnalités réellement implémentées et vérifiées dans l'application, réparties par espace utilisateur.

---

## 1. Espace Visiteur (Public)
- **Accueil & Catalogue** (`/` ; `/events`) : liste des événements publiés avec recherche par mot-clé et filtres combinables par catégorie, lieu et date.
- **Fiche événement** (`/events/{id}`) : description, date/heure, lieu, prix unitaire, places disponibles, état d'ouverture (complet, terminé, annulé, délai dépassé) et accès réservé aux événements publiés (`BROUILLON` inaccessible au public → 404).
- **Authentification & Inscription** (`/login`, `/register`, `/logout`) : création de compte `CLIENT` (avec numéro de téléphone E.164/local optionnel), connexion sécurisée BCrypt, préservation du contexte de redirection (`?eventId=...` ou `/invite/{token}` validé contre les open redirects).
- **Pages d'erreur dédiées** : `403.jsp`, `404.jsp`, `500.jsp` cohérentes avec le thème Evently (sans exposition de trace technique).

---

## 2. Espace Client (`ROLE = CLIENT`)
- **Tableau de bord & Profil** (`/client`, `/client/profile`) : consultation et mise à jour du nom, de l'e-mail, du téléphone (normalisation E.164 / format marocain) et du mot de passe.
- **Réservation en ligne (`ONLINE`)** (`/my-reservations`) :
  - Respect dynamique du plafond de billets (`maxTicketsPerReservation`), du délai limite (`reservationCutoffHours`) et des quotas prioritaires (`STANDARD`, `PRIORITY`, `VIP`).
  - Indication claire si une priorité s'applique et état réel des places disponibles.
- **Parcours d'invitation (`INVITATION`)** (`/invite/{token}`) :
  - Vérification côté serveur du jeton, de l'expiration, de la révocation, du nombre maximal d'utilisations et de la règle « 1 utilisation par client ».
  - Aucune consommation tant que la réservation n'est pas confirmée.
- **Billets & QR Codes** (`/my-tickets`) : consultation des billets valides, utilisés ou annulés, avec génération de QR Code unique (`ZXing`) et code unique non modifiable à l'impression.
- **Annulations client** (`/my-reservations`, `/client/cancellations`) :
  - Mode `AUTOMATIC` : annulation immédiate, libération des places et quotas, invalidation des tickets, calcul du remboursement théorique.
  - Mode `ADMIN_APPROVAL` : soumission d'une demande (avec motif obligatoire si configuré), consultation de l'état (`PENDING`, `APPROVED`, `REJECTED`, `WITHDRAWN`), retrait d'une demande en attente, affichage du motif de refus et du suivi du remboursement.
- **Centre de notifications** (`/client/notifications`) : historique des e-mails et SMS générés pour le client (confirmation, guichet, invitation, rappel, annulation, priorité) et marquage comme lues (individuel ou groupé).

---

## 3. Espace Agent (`ROLE = AGENT`)
- **Tableau de bord agent** (`/agent`) : statistiques réelles (billets distribués par l'agent, billets du jour, opérations effectuées, événements ouverts au guichet, distributions récentes).
- **Distribution au guichet (`GUICHET`)** (`/agent/counter`) :
  - Sélection d'un événement publié et autorisé au guichet (`counterDistributionEnabled = true`).
  - Identification d'un client existant (recherche par e-mail/nom) **ou** saisie d'un bénéficiaire sans compte (nom complet obligatoire, e-mail et téléphone facultatifs validés, sans création de faux compte).
  - Application des règles métier (`counterMaxTicketsPerOperation`, `reservationCutoffHours`, quotas et capacité réelle) + protection d'idempotence contre les doubles soumissions.
- **Historique & Impression** (`/agent/distributions`, `/agent/distributions/{id}`) :
  - Consultation de toutes les distributions effectuées, impression individuelle ou groupée des billets avec QR Code sans modifier le `code_unique`.
- **Validation des billets à l'entrée** (`/agent/tickets`) :
  - Scan / saisie du code QR unique : passage atomique de `VALIDE` à `UTILISE` (`date_utilisation` enregistrée) ; refus explicite des billets déjà utilisés (`UTILISE`), annulés (`ANNULE`) ou inconnus.

---

## 4. Espace Administrateur (`ROLE = ADMIN`)
- **Tableau de bord analytique** (`/admin`) : KPI réels issus de MariaDB (événements publiés, réservations par statut/canal, taux de remplissage, billets valides/utilisés/annulés, revenus théoriques, demandes d'annulation en attente, file de notifications).
- **Gestion des événements & catégories** (`/admin/events`, `/admin/events/*`, `/admin/categories`) : CRUD complet, publication, annulation d'événement (annulation en cascade des réservations/tickets + notifications `EVENT_CANCELLED`), blocage des suppressions dangereuses (catégories utilisées ou événements avec réservations), blocage de réduction de capacité sous les places déjà réservées.
- **Règles métier dynamiques** (`/admin/rules`) :
  - Configuration **globale** (`GLOBAL`) et **spécifique par événement** (avec bouton de rétablissement aux valeurs globales) :
    - Réservations & Guichet (`reservationsEnabled`, `maxTicketsPerReservation`, `reservationCutoffHours`, `counterDistributionEnabled`, `counterMaxTicketsPerOperation`) ;
    - Invitations (`invitationsEnabled`, `invitationValidityHours`, `invitationMaxUses`) ;
    - Priorités (`priorityBookingEnabled`, `priorityVipQuota`, `priorityQuota`, `priorityWindowHours`) ;
    - Annulations (`cancellationsEnabled`, `cancellationMode`, `cancellationCutoffHours`, `cancellationReasonRequired`, `invitationCancellationsEnabled`, `refundPolicy`, `refundRatePercent`) ;
    - Notifications (`notificationsEnabled`, `emailNotificationsEnabled`, `smsNotificationsEnabled`, déclencheurs par type, rappels et délai).
- **Suivi des réservations** (`/admin/reservations`, `/admin/reservations/{id}`) : recherche multicritère, détail complet des places allouées par quota, historique des billets et **annulation administrative directe** avec motif obligatoire, horodatage et calcul du remboursement théorique.
- **Gestion des invitations** (`/admin/invitations`, `/admin/invitations/*`) : génération de jetons cryptographiques aléatoires, copie de lien dynamique basée sur le context path, envoi de notification d'invitation (e-mail/SMS), révocation sans annuler les réservations confirmées.
- **Gestion des priorités** (`/admin/priorities`, `/admin/priorities/*`) : attribution de niveau `VIP` ou `PRIORITY` globale ou ciblée sur un événement, date d'expiration facultative, révocation et visualisation des attributions.
- **Gestion des annulations & remboursements** (`/admin/cancellations`, `/admin/cancellations/{id}`) : KPI réels, filtres par statut/canal/événement/période, approbation ou refus (avec motif obligatoire), suivi manuel du remboursement théorique (`NOT_APPLICABLE`, `PENDING`, `PROCESSED_MANUALLY`, `NOT_REFUNDABLE`).
- **Notifications & Boîte de démonstration** (`/admin/notifications`, `/admin/notifications/demo`, `/admin/notifications/settings`, `/admin/notifications/{id}`) :
  - Bascule `DEMO` ↔ `REAL`, consultation des variables d'environnement SMTP/Twilio (jamais de secrets en base ni dans le HTML).
  - Boîte de démonstration avec prévisualisation HTML d'e-mail Evently et aperçu mobile SMS (`SIMULATED`).
  - Journal technique, détail d'erreur nettoyé, relance manuelle d'un échec (strictement dans le mode initial `DEMO` ou `REAL`) et annulation d'une notification en attente.
