package com.eventbooking.service;

import com.eventbooking.model.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Service centralisé de génération des contenus E-mail (HTML thème Evently + texte brut)
 * et SMS pour tous les types de notifications.
 * Aucun en-tête Host non validé n'est utilisé pour bâtir les URLs.
 */
public class NotificationTemplateService {

    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("EEEE d MMMM yyyy 'à' HH:mm", Locale.FRENCH);
    private static final DateTimeFormatter SHORT_DATE_FMT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public RenderedMessage renderBookingConfirmation(Reservation reservation,
                                                     NotificationType type,
                                                     BookingRulesService.EffectiveBookingRules rules,
                                                     String baseUrl) {
        Event event = reservation.getEvent();
        String ref = "EVT-" + (reservation.getId() != null ? reservation.getId() : 0L);
        String name = safeName(reservation.getDisplayBeneficiaryName());
        String eventTitle = safe(event != null ? event.getTitre() : "Événement Evently");
        String eventDate = event != null && event.getDateDebut() != null ? capitalize(DATE_FMT.format(event.getDateDebut())) : "À confirmer";
        String shortDate = event != null && event.getDateDebut() != null ? SHORT_DATE_FMT.format(event.getDateDebut()) : "";
        String venue = safe(event != null ? event.getLieu() : "");
        int qty = reservation.getQuantite();
        String unitPrice = formatPrice(reservation.resolveUnitPrice());
        String totalAmount = formatAmount(reservation.resolveTotalAmount());
        String statusLabel = reservation.getStatut() != null ? reservation.getStatut().name() : "CONFIRMEE";
        String priorityLine = (reservation.getPriorityLevel() != null && reservation.getPriorityLevel() != PriorityLevel.STANDARD)
                ? "Niveau de priorité appliqué : " + reservation.getPriorityLevel().getLabel()
                : null;
        String cancelNote = buildCancelRuleSummary(rules);

        boolean isCounter = type == NotificationType.COUNTER_TICKETS_ISSUED;
        boolean hasClientAccount = reservation.getUser() != null;

        String subject = isCounter
                ? "Evently — Distribution au guichet confirmée (" + ref + ")"
                : "Evently — Réservation confirmée : " + eventTitle + " (" + ref + ")";

        StringBuilder body = new StringBuilder();
        body.append("Bonjour ").append(name).append(",\n\n");
        if (isCounter) {
            body.append("Votre distribution au guichet est confirmée.\n");
        } else if (type == NotificationType.INVITATION_BOOKING_CONFIRMED) {
            body.append("Votre réservation par lien d’invitation est confirmée.\n");
        } else {
            body.append("Votre réservation sur Evently est confirmée.\n");
        }
        body.append("\nRéférence : ").append(ref)
                .append("\nÉvénement : ").append(eventTitle)
                .append("\nDate : ").append(eventDate)
                .append("\nLieu : ").append(venue)
                .append("\nBillets : ").append(qty)
                .append("\nTarif unitaire enregistré : ").append(unitPrice)
                .append("\nMontant total enregistré : ").append(totalAmount)
                .append("\nStatut : Confirmée (").append(statusLabel).append(")");
        if (priorityLine != null) {
            body.append("\n").append(priorityLine);
        }
        if (isCounter) {
            body.append("\nCanal : Distribution au guichet (billets remis ou imprimables au guichet).");
        }
        body.append("\nConditions d’annulation : ").append(cancelNote);

        String ctaUrl = null;
        String ctaLabel = null;
        if (hasClientAccount) {
            ctaUrl = cleanBaseUrl(baseUrl) + "/my-reservations?reservationId=" + reservation.getId();
            ctaLabel = "Consulter ma réservation et mes billets";
            body.append("\n\nAccès sécurisé : ").append(ctaUrl);
        } else if (isCounter) {
            body.append("\n\nPour obtenir une copie de vos billets sans compte en ligne, présentez votre référence ").append(ref).append(" au guichet Evently.");
        }

        StringBuilder sms = new StringBuilder();
        sms.append("Evently : ");
        if (isCounter) {
            sms.append("guichet ").append(ref).append(" confirmé. ");
        } else if (type == NotificationType.INVITATION_BOOKING_CONFIRMED) {
            sms.append("résa invitation ").append(ref).append(" confirmée. ");
        } else {
            sms.append("réservation ").append(ref).append(" confirmée. ");
        }
        sms.append(truncate(eventTitle, 42)).append(", ").append(qty).append(qty > 1 ? " billets" : " billet")
                .append(", ").append(totalAmount);
        if (!shortDate.isBlank()) sms.append(" le ").append(shortDate);
        if (hasClientAccount) {
            sms.append(". Vos billets dans votre espace client.");
        } else {
            sms.append(". Distribution au guichet.");
        }

        StringBuilder detailRows = new StringBuilder();
        addDetailRow(detailRows, "Référence", ref);
        addDetailRow(detailRows, "Événement", eventTitle);
        addDetailRow(detailRows, "Date et heure", eventDate);
        addDetailRow(detailRows, "Lieu", venue);
        addDetailRow(detailRows, "Quantité", qty + (qty > 1 ? " billets" : " billet"));
        addDetailRow(detailRows, "Tarif unitaire", unitPrice);
        addDetailRow(detailRows, "Montant enregistré", totalAmount + " (hors passerelle de paiement en ligne)");
        addDetailRow(detailRows, "Statut", "Confirmée");
        if (isCounter) addDetailRow(detailRows, "Canal", "Distribution au guichet");
        if (priorityLine != null) addDetailRow(detailRows, "Priorité", reservation.getPriorityLevel().getLabel());

        String html = wrapHtmlEmail(
                isCounter ? "Distribution au guichet confirmée" : "Réservation confirmée",
                isCounter ? "GUICHET · " + ref : ref,
                "Bonjour " + escapeHtml(name) + ",",
                isCounter
                        ? "Vos billets ont été émis au guichet Evently avec les informations ci-dessous."
                        : "Votre réservation a bien été enregistrée. Retrouvez le récapitulatif ci-dessous.",
                detailRows.toString(),
                cancelNote + (isCounter && !hasClientAccount
                        ? " Conservez votre référence pour toute vérification au guichet."
                        : ""),
                ctaLabel,
                ctaUrl
        );
        return new RenderedMessage(subject, body.toString(), html, sms.toString());
    }

    public RenderedMessage renderInvitationSent(EventInvitation invitation,
                                                String inviteUrl,
                                                String customNote) {
        Event event = invitation.getEvent();
        String eventTitle = safe(event != null ? event.getTitre() : "Événement Evently");
        String eventDate = event != null && event.getDateDebut() != null ? capitalize(DATE_FMT.format(event.getDateDebut())) : "";
        String venue = safe(event != null ? event.getLieu() : "");
        String expiresAt = invitation.getExpiresAt() != null ? SHORT_DATE_FMT.format(invitation.getExpiresAt()) : "";
        String priceLabel = event != null ? formatPrice(event.getPrix()) : "";

        String subject = "Evently — Vous êtes invité(e) : " + eventTitle;
        StringBuilder body = new StringBuilder();
        body.append("Bonjour,\n\nVous avez reçu une invitation pour l’événement « ").append(eventTitle).append(" ».\n")
                .append("\nDate : ").append(eventDate)
                .append("\nLieu : ").append(venue)
                .append("\nTarif de référence : ").append(priceLabel)
                .append("\nValidité du lien : jusqu’au ").append(expiresAt);
        if (customNote != null && !customNote.isBlank()) {
            body.append("\nMessage : ").append(customNote.strip());
        }
        body.append("\n\nUtiliser mon lien d’invitation : ").append(inviteUrl)
                .append("\nNote : ce lien donne accès à la réservation selon les places disponibles.");

        String sms = "Evently : invitation pour " + truncate(eventTitle, 38)
                + " (" + venue + ", valable jusqu’au " + expiresAt + "). Lien : " + inviteUrl;

        StringBuilder rows = new StringBuilder();
        addDetailRow(rows, "Événement", eventTitle);
        addDetailRow(rows, "Invitation", safe(invitation.getLabel()));
        addDetailRow(rows, "Date et heure", eventDate);
        addDetailRow(rows, "Lieu", venue);
        addDetailRow(rows, "Tarif applicable", priceLabel);
        addDetailRow(rows, "Expire le", expiresAt);

        String html = wrapHtmlEmail(
                "Invitation Evently",
                "INV-" + invitation.getId(),
                "Bonjour,",
                (customNote != null && !customNote.isBlank()
                        ? escapeHtml(customNote.strip())
                        : "Vous êtes invité(e) à réserver pour cet événement via votre lien dédié."),
                rows.toString(),
                "Ce lien est personnel et reste soumis à la capacité disponible au moment de la confirmation.",
                "Ouvrir l’invitation",
                inviteUrl
        );
        return new RenderedMessage(subject, body.toString(), html, sms);
    }

    public RenderedMessage renderCancellationLifecycle(NotificationType type,
                                                       CancellationRequest req,
                                                       Reservation res,
                                                       String baseUrl) {
        Event event = res != null ? res.getEvent() : (req != null ? req.getEvent() : null);
        String ref = res != null && res.getId() != null ? "EVT-" + res.getId() : "EVT";
        String name = res != null ? safeName(res.getDisplayBeneficiaryName()) : "Client";
        String eventTitle = safe(event != null ? event.getTitre() : "Événement");
        String eventDate = event != null && event.getDateDebut() != null ? SHORT_DATE_FMT.format(event.getDateDebut()) : "";
        boolean hasAccount = res != null && res.getUser() != null;
        String detailUrl = hasAccount ? cleanBaseUrl(baseUrl) + "/my-reservations?reservationId=" + res.getId() : null;

        String refundText = req != null
                ? buildTheoreticalRefundText(req)
                : "Aucun remboursement théorique applicable.";

        String title;
        String intro;
        String subject;
        String note;
        String sms;

        switch (type) {
            case CANCELLATION_REQUESTED -> {
                title = "Demande d’annulation enregistrée";
                subject = "Evently — Demande d’annulation enregistrée (" + ref + ")";
                intro = "Votre demande d’annulation a bien été enregistrée avec le statut « En attente ». Vos billets restent valides jusqu’à la décision de l’administration.";
                note = refundText;
                sms = "Evently : demande d’annulation pour " + ref + " (" + truncate(eventTitle, 32)
                        + ") enregistrée (En attente). Vos billets restent valides jusqu’à décision.";
            }
            case CANCELLATION_APPROVED -> {
                title = "Demande d’annulation acceptée";
                subject = "Evently — Annulation acceptée (" + ref + ")";
                intro = "Votre demande d’annulation a été acceptée. La réservation " + ref + " est désormais annulée et ses billets non utilisés sont invalidés.";
                note = refundText;
                sms = "Evently : annulation " + ref + " acceptée (" + truncate(eventTitle, 32)
                        + "). Billets invalidés. " + shortRefundSms(req);
            }
            case CANCELLATION_REJECTED -> {
                String motivo = req != null && req.getAdminComment() != null && !req.getAdminComment().isBlank()
                        ? req.getAdminComment() : "Motif communiqué par l’administration.";
                title = "Demande d’annulation refusée";
                subject = "Evently — Demande d’annulation refusée (" + ref + ")";
                intro = "Votre demande d’annulation pour " + ref + " n’a pas été retenue. Votre réservation demeure confirmée et vos billets restent valides.";
                note = "Motif communiqué : " + motivo;
                sms = "Evently : demande " + ref + " refusée (" + truncate(motivo, 55)
                        + "). Votre réservation reste confirmée.";
            }
            case CANCELLATION_WITHDRAWN -> {
                title = "Demande d’annulation retirée";
                subject = "Evently — Demande d’annulation retirée (" + ref + ")";
                intro = "Votre demande d’annulation pour " + ref + " a bien été retirée. Votre réservation reste confirmée et vos billets demeurent valides.";
                note = "Vous pourrez soumettre une nouvelle demande si les règles en vigueur l’autorisent.";
                sms = "Evently : votre demande d’annulation sur " + ref + " a été retirée. Réservation maintenue.";
            }
            case REFUND_STATUS_UPDATED -> {
                String extRef = req != null && req.getRefundReference() != null ? req.getRefundReference() : "";
                title = "Mise à jour du suivi de remboursement";
                subject = "Evently — Suivi administratif du remboursement (" + ref + ")";
                intro = "L’état du suivi administratif associé à la réservation annulée " + ref + " a été mis à jour.";
                note = refundText + (extRef.isBlank() ? "" : " Référence de suivi administratif : " + extRef + " (suivi déclaratif, sans passerelle bancaire intégrée).");
                sms = "Evently : suivi remboursement " + ref + " mis à jour (" + shortRefundSms(req)
                        + (extRef.isBlank() ? "" : ", réf " + extRef) + ").";
            }
            default -> {
                title = "Réservation annulée";
                subject = "Evently — Réservation annulée (" + ref + ")";
                intro = "La réservation " + ref + " a été annulée et les billets associés ne sont plus utilisables à l’entrée.";
                note = refundText;
                sms = "Evently : réservation " + ref + " (" + truncate(eventTitle, 32)
                        + ") annulée, billets invalidés. " + shortRefundSms(req);
            }
        }

        StringBuilder rows = new StringBuilder();
        addDetailRow(rows, "Référence", ref);
        addDetailRow(rows, "Événement", eventTitle + (eventDate.isBlank() ? "" : " · " + eventDate));
        if (req != null && req.getId() != null) addDetailRow(rows, "Dossier", "ANN-" + req.getId());
        if (req != null && req.getInitialAmount() != null) {
            addDetailRow(rows, "Montant initial", formatAmount(req.getInitialAmount()));
            addDetailRow(rows, "Montant théorique", formatAmount(req.getRefundableAmount()) + " (" + req.getAppliedRefundPercent() + " % — suivi administratif)");
        }

        String text = "Bonjour " + name + ",\n\n" + intro
                + "\n\nRéférence : " + ref
                + "\nÉvénement : " + eventTitle + (eventDate.isBlank() ? "" : " (" + eventDate + ")")
                + "\n" + note
                + (detailUrl != null ? "\n\nEspace client : " + detailUrl : "");

        String html = wrapHtmlEmail(
                title,
                ref,
                "Bonjour " + escapeHtml(name) + ",",
                intro,
                rows.toString(),
                note,
                hasAccount ? "Voir dans mon espace client" : null,
                detailUrl
        );
        return new RenderedMessage(subject, text, html, sms);
    }

    public RenderedMessage renderEventCancelled(Event event, Reservation res, CancellationRequest req, String baseUrl) {
        String ref = res != null && res.getId() != null ? "EVT-" + res.getId() : "EVT";
        String name = res != null ? safeName(res.getDisplayBeneficiaryName()) : "Client";
        String eventTitle = safe(event != null ? event.getTitre() : "Événement");
        String eventDate = event != null && event.getDateDebut() != null ? capitalize(DATE_FMT.format(event.getDateDebut())) : "";
        String refundInfo = req != null ? buildTheoreticalRefundText(req) : "Suivi administratif consultable auprès de l’organisateur.";
        boolean hasAccount = res != null && res.getUser() != null;
        String detailUrl = hasAccount ? cleanBaseUrl(baseUrl) + "/my-reservations?reservationId=" + res.getId() : null;

        String subject = "Evently — Événement annulé : " + eventTitle + " (" + ref + ")";
        String intro = "L’événement « " + eventTitle + " » prévu le " + eventDate
                + " a été annulé par l’organisateur. Votre réservation " + ref
                + " est clôturée et les billets non utilisés sont invalidés.";
        String text = "Bonjour " + name + ",\n\n" + intro + "\n" + refundInfo
                + (detailUrl != null ? "\n\nSuivi : " + detailUrl : "");
        String sms = "Evently : événement « " + truncate(eventTitle, 32) + " » annulé. Réservation " + ref
                + " clôturée. " + shortRefundSms(req);

        StringBuilder rows = new StringBuilder();
        addDetailRow(rows, "Événement", eventTitle);
        addDetailRow(rows, "Date prévue", eventDate);
        addDetailRow(rows, "Réservation", ref);
        if (req != null) {
            addDetailRow(rows, "Remboursement théorique", formatAmount(req.getRefundableAmount()) + " (" + req.getAppliedRefundPercent() + " %)");
        }

        String html = wrapHtmlEmail(
                "Événement annulé",
                ref,
                "Bonjour " + escapeHtml(name) + ",",
                intro,
                rows.toString(),
                refundInfo,
                hasAccount ? "Consulter mes réservations" : null,
                detailUrl
        );
        return new RenderedMessage(subject, text, html, sms);
    }

    public RenderedMessage renderEventUpdated(Event event,
                                              Reservation res,
                                              boolean dateChanged,
                                              boolean venueChanged,
                                              String baseUrl) {
        String ref = res != null && res.getId() != null ? "EVT-" + res.getId() : "EVT";
        String name = res != null ? safeName(res.getDisplayBeneficiaryName()) : "Client";
        String eventTitle = safe(event != null ? event.getTitre() : "Événement");
        String newDate = event != null && event.getDateDebut() != null ? capitalize(DATE_FMT.format(event.getDateDebut())) : "";
        String shortDate = event != null && event.getDateDebut() != null ? SHORT_DATE_FMT.format(event.getDateDebut()) : "";
        String newVenue = safe(event != null ? event.getLieu() : "");
        boolean hasAccount = res != null && res.getUser() != null;
        String detailUrl = hasAccount ? cleanBaseUrl(baseUrl) + "/my-reservations?reservationId=" + res.getId() : null;

        String changedWhat = dateChanged && venueChanged ? "la date, l’heure et le lieu"
                : (dateChanged ? "la date / l’heure" : "le lieu");
        String subject = "Evently — Mise à jour importante : " + eventTitle + " (" + ref + ")";
        String intro = "Des informations importantes concernant l’événement « " + eventTitle + " » (" + changedWhat + ") ont été mises à jour pour votre réservation " + ref + ".";

        StringBuilder rows = new StringBuilder();
        addDetailRow(rows, "Réservation", ref);
        addDetailRow(rows, "Événement", eventTitle);
        addDetailRow(rows, "Nouvelle date et heure", newDate);
        addDetailRow(rows, "Nouveau lieu", newVenue);

        String text = "Bonjour " + name + ",\n\n" + intro
                + "\nNouvelle date : " + newDate
                + "\nNouveau lieu : " + newVenue
                + "\nVos billets existants restent valides."
                + (detailUrl != null ? "\n\nDétails : " + detailUrl : "");

        String sms = "Evently : mise à jour " + truncate(eventTitle, 32) + " (" + ref + "). "
                + (dateChanged ? "Date : " + shortDate + ". " : "")
                + (venueChanged ? "Lieu : " + truncate(newVenue, 28) + ". " : "")
                + "Billets toujours valides.";

        String html = wrapHtmlEmail(
                "Mise à jour de l’événement",
                ref,
                "Bonjour " + escapeHtml(name) + ",",
                intro,
                rows.toString(),
                "Vos billets déjà émis restent valides avec ces nouvelles informations.",
                hasAccount ? "Voir ma réservation" : null,
                detailUrl
        );
        return new RenderedMessage(subject, text, html, sms);
    }

    public RenderedMessage renderEventReminder(Event event, Reservation res, int hoursBefore, String baseUrl) {
        String ref = res != null && res.getId() != null ? "EVT-" + res.getId() : "EVT";
        String name = res != null ? safeName(res.getDisplayBeneficiaryName()) : "Client";
        String eventTitle = safe(event != null ? event.getTitre() : "Événement");
        String dateLabel = event != null && event.getDateDebut() != null ? capitalize(DATE_FMT.format(event.getDateDebut())) : "";
        String shortDate = event != null && event.getDateDebut() != null ? SHORT_DATE_FMT.format(event.getDateDebut()) : "";
        String venue = safe(event != null ? event.getLieu() : "");
        int qty = res != null ? res.getQuantite() : 1;
        boolean hasAccount = res != null && res.getUser() != null;
        String detailUrl = hasAccount ? cleanBaseUrl(baseUrl) + "/my-tickets?reservationId=" + res.getId() : null;

        String subject = "Evently — Rappel : " + eventTitle + " approche (" + ref + ")";
        String intro = "Votre événement « " + eventTitle + " » commence bientôt (" + dateLabel + "). Préparez vos QR codes pour le contrôle à l’entrée.";

        StringBuilder rows = new StringBuilder();
        addDetailRow(rows, "Référence", ref);
        addDetailRow(rows, "Événement", eventTitle);
        addDetailRow(rows, "Date et heure", dateLabel);
        addDetailRow(rows, "Lieu", venue);
        addDetailRow(rows, "Billets", qty + (qty > 1 ? " places confirmées" : " place confirmée"));

        String text = "Bonjour " + name + ",\n\n" + intro
                + "\nLieu : " + venue
                + "\nNombre de billets : " + qty
                + (detailUrl != null ? "\n\nAccéder à vos billets : " + detailUrl : "");
        String sms = "Evently rappel (" + hoursBefore + "h) : " + truncate(eventTitle, 34)
                + " le " + shortDate + " à " + truncate(venue, 26)
                + " (" + ref + ").";

        String html = wrapHtmlEmail(
                "Votre événement approche",
                "RAPPEL · " + ref,
                "Bonjour " + escapeHtml(name) + ",",
                intro,
                rows.toString(),
                "Présentez vos billets numériques (QR Code) à l’entrée le jour de l’événement.",
                hasAccount ? "Ouvrir mes billets" : null,
                detailUrl
        );
        return new RenderedMessage(subject, text, html, sms);
    }

    public RenderedMessage renderPriorityAssigned(PriorityAssignment assignment, String baseUrl) {
        User client = assignment.getClient();
        String name = safeName(client != null ? client.getNom() : "Client");
        Event ev = assignment.getEvent();
        String scope = ev != null ? "l’événement « " + safe(ev.getTitre()) + " »" : "l’ensemble des événements Evently";
        String level = assignment.getLevel() != null ? assignment.getLevel().getLabel() : "Standard";
        String expiry = assignment.getExpiresAt() != null ? "Valable jusqu’au " + SHORT_DATE_FMT.format(assignment.getExpiresAt()) : "Sans date d’expiration";

        String subject = "Evently — Statut " + level + " activé sur votre compte";
        String intro = "Un niveau de priorité « " + level + " » vous a été attribué pour " + scope + ".";
        // Aucune note administrative interne divulguée au client !
        StringBuilder rows = new StringBuilder();
        addDetailRow(rows, "Niveau attribué", level);
        addDetailRow(rows, "Portée", ev != null ? safe(ev.getTitre()) : "Tous les événements");
        addDetailRow(rows, "Validité", expiry);

        String url = cleanBaseUrl(baseUrl) + "/client";
        String text = "Bonjour " + name + ",\n\n" + intro + "\n" + expiry + "\n\nEspace client : " + url;
        String sms = "Evently : votre statut " + level + " est actif ("
                + (ev != null ? truncate(safe(ev.getTitre()), 32) : "global") + ").";
        String html = wrapHtmlEmail(
                "Statut prioritaire activé",
                level.toUpperCase(Locale.ROOT),
                "Bonjour " + escapeHtml(name) + ",",
                intro,
                rows.toString(),
                "Les quotas et règles d’événement restent applicables lors de chaque réservation.",
                "Accéder à mon espace",
                url
        );
        return new RenderedMessage(subject, text, html, sms);
    }

    private static String buildCancelRuleSummary(BookingRulesService.EffectiveBookingRules rules) {
        if (rules == null) return "Selon les conditions en vigueur.";
        if (!rules.cancellationsEnabled()) {
            return "Les annulations client ne sont pas activées pour cet événement.";
        }
        String mode = rules.cancellationMode() == CancellationMode.ADMIN_APPROVAL
                ? "sur validation administrative" : "automatique";
        String cutoff = rules.cancellationCutoffHours() > 0
                ? " jusqu’à " + rules.cancellationCutoffHours() + " h avant le début" : " jusqu’au début de l’événement";
        String refund = switch (rules.refundPolicy()) {
            case NONE -> "sans remboursement théorique";
            case FULL -> "remboursement théorique intégral (100 %, suivi administratif)";
            case PARTIAL -> "remboursement théorique partiel à " + rules.refundRatePercent() + " % (suivi administratif)";
        };
        return "Annulation " + mode + cutoff + " · " + refund + ".";
    }

    private static String buildTheoreticalRefundText(CancellationRequest req) {
        if (req == null) return "";
        if (req.getRefundStatus() == RefundStatus.NOT_APPLICABLE) {
            return "Aucun montant financier n’est concerné (événement gratuit ou dossier sans effet).";
        }
        if (req.getRefundStatus() == RefundStatus.NOT_REFUNDABLE || req.getRefundableAmount().signum() == 0) {
            return "Politique applicable : aucun remboursement théorique (0,00 DH sur " + formatAmount(req.getInitialAmount()) + ").";
        }
        return "Montant théoriquement remboursable (suivi administratif sans passerelle bancaire) : "
                + formatAmount(req.getRefundableAmount()) + " (" + req.getAppliedRefundPercent()
                + " % de " + formatAmount(req.getInitialAmount()) + "), état : "
                + req.getRefundStatus().getLabel() + ".";
    }

    private static String shortRefundSms(CancellationRequest req) {
        if (req == null || req.getRefundableAmount() == null || req.getRefundableAmount().signum() == 0) {
            return "Suivi : non remboursable.";
        }
        return "Montant théorique : " + formatAmount(req.getRefundableAmount()) + " (" + req.getRefundStatus().getLabel() + ").";
    }

    private static void addDetailRow(StringBuilder sb, String label, String value) {
        sb.append("<tr>")
                .append("<td style=\"padding:8px 0;color:#646a87;font-size:13px;width:42%;vertical-align:top;border-bottom:1px solid #eceaf3;\">")
                .append(escapeHtml(label)).append("</td>")
                .append("<td style=\"padding:8px 0;color:#0B1029;font-size:14px;font-weight:600;border-bottom:1px solid #eceaf3;\">")
                .append(escapeHtml(value)).append("</td>")
                .append("</tr>");
    }

    private static String wrapHtmlEmail(String heading,
                                        String badge,
                                        String greeting,
                                        String intro,
                                        String tableRows,
                                        String note,
                                        String ctaLabel,
                                        String ctaUrl) {
        StringBuilder html = new StringBuilder();
        html.append("<!doctype html><html lang=\"fr\"><head><meta charset=\"UTF-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1.0\"></head>")
                .append("<body style=\"margin:0;padding:24px 12px;background:#FAF8F5;font-family:'Plus Jakarta Sans',Arial,sans-serif;color:#0B1029;\">")
                .append("<div style=\"max-width:600px;margin:0 auto;background:#FFFFFF;border-radius:16px;overflow:hidden;border:1px solid #e6e2dc;box-shadow:0 12px 30px rgba(11,16,41,0.08);\">")
                .append("<div style=\"background:#0B1029;padding:24px 28px;color:#FFFFFF;\">")
                .append("<div style=\"font-size:20px;font-weight:800;letter-spacing:-0.02em;\">evently<span style=\"color:#F4856B;\">.</span></div>")
                .append("<div style=\"margin-top:12px;display:inline-block;padding:4px 10px;border-radius:999px;background:#5145E8;color:#FFFFFF;font-size:11px;font-weight:700;\">")
                .append(escapeHtml(badge)).append("</div>")
                .append("<h1 style=\"margin:10px 0 0;font-size:22px;line-height:1.25;color:#FFFFFF;\">")
                .append(escapeHtml(heading)).append("</h1>")
                .append("</div>")
                .append("<div style=\"padding:26px 28px;\">")
                .append("<p style=\"margin:0 0 10px;font-size:15px;font-weight:700;color:#0B1029;\">").append(greeting).append("</p>")
                .append("<p style=\"margin:0 0 18px;font-size:14px;line-height:1.6;color:#3d435c;\">").append(escapeHtml(intro)).append("</p>")
                .append("<table style=\"width:100%;border-collapse:collapse;margin-bottom:18px;\">").append(tableRows).append("</table>");
        if (note != null && !note.isBlank()) {
            html.append("<div style=\"background:#FAF8F5;border-left:3px solid #F7CB7A;padding:12px 14px;border-radius:8px;font-size:13px;line-height:1.5;color:#3d435c;margin-bottom:20px;\">")
                    .append(escapeHtml(note)).append("</div>");
        }
        if (ctaLabel != null && ctaUrl != null && !ctaUrl.isBlank()) {
            html.append("<div style=\"margin:20px 0 8px;\">")
                    .append("<a href=\"").append(escapeHtml(ctaUrl)).append("\" style=\"display:inline-block;background:#5145E8;color:#FFFFFF;text-decoration:none;font-weight:700;font-size:14px;padding:12px 22px;border-radius:999px;\">")
                    .append(escapeHtml(ctaLabel)).append("</a></div>");
        }
        html.append("</div>")
                .append("<div style=\"padding:16px 28px;background:#FAF8F5;border-top:1px solid #eceaf3;font-size:12px;color:#646a87;\">")
                .append("Evently — Notification transactionnelle automatique. Merci de ne pas communiquer vos liens privés à des tiers.")
                .append("</div></div></body></html>");
        return html.toString();
    }

    public static String cleanBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return "http://localhost:8081/event-booking-platform";
        }
        String trimmed = baseUrl.strip().replaceAll("/+$", "");
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            return "http://localhost:8081/event-booking-platform";
        }
        return trimmed;
    }

    public static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private static String safe(String s) {
        return s != null ? s.strip() : "";
    }

    private static String safeName(String s) {
        return s != null && !s.isBlank() ? s.strip() : "Client";
    }

    private static String capitalize(String s) {
        if (s == null || s.isEmpty()) return "";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, Math.max(1, max - 1)) + "…";
    }

    private static String formatPrice(BigDecimal price) {
        if (price == null || price.signum() == 0) return "Gratuit";
        return formatAmount(price);
    }

    private static String formatAmount(BigDecimal amount) {
        BigDecimal scaled = amount != null ? amount.setScale(2, java.math.RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2);
        return scaled.stripTrailingZeros().scale() <= 0
                ? scaled.toBigInteger() + " DH"
                : scaled.toPlainString() + " DH";
    }

    public record RenderedMessage(String subject, String textContent, String htmlContent, String smsContent) {
    }
}
