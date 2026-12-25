package com.eventbooking.service;

import com.eventbooking.model.Notification;
import com.eventbooking.model.ReservationStatus;
import com.eventbooking.model.Ticket;
import com.eventbooking.model.TicketStatus;
import com.eventbooking.repository.TicketRepository;
import com.eventbooking.service.ProviderResult.FailureKind;
import com.eventbooking.util.QrCodeService;
import jakarta.activation.DataHandler;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.util.ByteArrayDataSource;

import javax.naming.InitialContext;
import javax.naming.NamingException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.List;
import java.util.Set;

/**
 * Fournisseur réel d'envoi d'e-mails via Jakarta Mail (SMTP configurable ou session JNDI WildFly).
 * Ne bascule jamais silencieusement en mode DEMO et ne journalise aucun mot de passe.
 */
@ApplicationScoped
public class SmtpEmailProvider implements EmailProvider {

    private static final Set<String> DEMO_RECIPIENTS = Set.of(
            "ensiasd@admin.com", "ensiasd@agent.com", "ensiasd@client.com"
    );

    private final ProviderConfiguration configuration;

    @Inject
    private TicketRepository tickets;

    public SmtpEmailProvider() {
        this(new ProviderConfiguration());
    }

    public SmtpEmailProvider(ProviderConfiguration configuration) {
        this.configuration = configuration != null ? configuration : new ProviderConfiguration();
    }

    SmtpEmailProvider(ProviderConfiguration configuration, TicketRepository tickets) {
        this(configuration);
        this.tickets = tickets;
    }

    @Override
    public ProviderResult sendEmail(Notification notification) {
        if (notification == null) {
            return ProviderResult.permanentFailure(FailureKind.MISSING_RECIPIENT, "Notification absente.");
        }
        String recipient = PhoneUtils.normalizeValidEmail(notification.getRecipient());
        if (recipient == null) {
            return ProviderResult.permanentFailure(FailureKind.INVALID_EMAIL,
                    "Adresse e-mail destinataire absente ou invalide.");
        }
        if (DEMO_RECIPIENTS.contains(recipient)) {
            return ProviderResult.permanentFailure(FailureKind.INVALID_EMAIL,
                    "Envoi bloqué : adresse d’un compte fictif ENSIASD.");
        }
        String restrictedRecipient = configuration.getSmtpTestRecipient();
        if (restrictedRecipient != null
                && !recipient.equalsIgnoreCase(PhoneUtils.normalizeValidEmail(restrictedRecipient))) {
            return ProviderResult.permanentFailure(FailureKind.INVALID_EMAIL,
                    "Envoi bloqué : cette instance SMTP de test accepte uniquement le destinataire autorisé.");
        }
        if (!configuration.isSmtpConfigured()) {
            return ProviderResult.permanentFailure(FailureKind.PROVIDER_NOT_CONFIGURED,
                    "Configuration SMTP incomplète. Gmail requiert le port 587, STARTTLS, SMTP_USERNAME, SMTP_PASSWORD et SMTP_FROM.");
        }

        try {
            Session session = resolveMailSession();
            MimeMessage message = buildMimeMessage(session, recipient, notification);
            Transport.send(message);
            String msgId = message.getMessageID();
            return ProviderResult.accepted(msgId != null && !msgId.isBlank() ? msgId : "SMTP-ACCEPTED");
        } catch (AuthenticationFailedException authEx) {
            return ProviderResult.permanentFailure(FailureKind.INVALID_CREDENTIALS,
                    "Authentification SMTP refusée par le serveur de messagerie.");
        } catch (MessagingException mex) {
            boolean timeout = isTimeoutCause(mex);
            return ProviderResult.temporaryFailure(
                    timeout ? FailureKind.NETWORK_TIMEOUT : FailureKind.TEMPORARY_PROVIDER_ERROR,
                    "Erreur d’envoi SMTP : " + sanitizeErrorMessage(mex.getMessage()),
                    timeout);
        } catch (Exception ex) {
            return ProviderResult.temporaryFailure(FailureKind.TEMPORARY_PROVIDER_ERROR,
                    "Erreur technique lors de l’envoi e-mail : " + sanitizeErrorMessage(ex.getMessage()),
                    false);
        }
    }

    protected Session resolveMailSession() throws NamingException {
        String host = configuration.getSmtpHost();
        if (host != null && !host.isBlank()) {
            Properties props = new Properties();
            props.put("mail.smtp.host", host);
            props.put("mail.smtp.port", String.valueOf(configuration.getSmtpPort()));
            props.put("mail.smtp.connectiontimeout", "8000");
            props.put("mail.smtp.timeout", "10000");
            props.put("mail.smtp.writetimeout", "10000");
            boolean tls = configuration.isSmtpTlsEnabled();
            props.put("mail.smtp.starttls.enable", String.valueOf(tls));
            props.put("mail.smtp.starttls.required", String.valueOf(tls));
            props.put("mail.smtp.ssl.checkserveridentity", String.valueOf(tls));

            String username = configuration.getSmtpUsername();
            String password = configuration.getSmtpPassword();
            if (username != null && !username.isBlank() && password != null && !password.isBlank()) {
                props.put("mail.smtp.auth", "true");
                return Session.getInstance(props, new jakarta.mail.Authenticator() {
                    @Override
                    protected PasswordAuthentication getPasswordAuthentication() {
                        return new PasswordAuthentication(username, password);
                    }
                });
            }
            props.put("mail.smtp.auth", "false");
            return Session.getInstance(props);
        }

        String jndi = configuration.getSmtpJndiName();
        return (Session) new InitialContext().lookup(jndi);
    }

    MimeMessage buildMimeMessage(Session session, String recipient, Notification notification)
            throws MessagingException, IOException {
        MimeMessage message = new MimeMessage(session);
        String from = PhoneUtils.normalizeValidEmail(configuration.getSmtpFrom());
        if (from == null) {
            throw new MessagingException("Adresse expéditeur SMTP_FROM invalide.");
        }
        message.setFrom(new InternetAddress(from, false));
        message.setRecipients(Message.RecipientType.TO, new InternetAddress[]{new InternetAddress(recipient, false)});
        String safeSubject = PhoneUtils.sanitizeHeaderValue(
                notification.getSubject() != null ? notification.getSubject() : "Notification Evently");
        message.setSubject(safeSubject, StandardCharsets.UTF_8.name());

        String text = notification.getTextContent() != null ? notification.getTextContent() : "";
        String html = notification.getHtmlContent();
        MimeMultipart alternative = null;
        if (html != null && !html.isBlank()) {
            alternative = new MimeMultipart("alternative");
            MimeBodyPart textPart = new MimeBodyPart();
            textPart.setText(text, StandardCharsets.UTF_8.name());
            MimeBodyPart htmlPart = new MimeBodyPart();
            htmlPart.setContent(html, "text/html; charset=UTF-8");
            alternative.addBodyPart(textPart);
            alternative.addBodyPart(htmlPart);
        }
        List<Ticket> attachments = ticketsFor(notification);
        if (!attachments.isEmpty()) {
            MimeBodyPart body = new MimeBodyPart();
            if (alternative != null) body.setContent(alternative);
            else body.setText(text, StandardCharsets.UTF_8.name());
            MimeMultipart parts = new MimeMultipart("mixed");
            parts.addBodyPart(body);
            for (Ticket ticket : attachments) {
                ByteArrayOutputStream image = new ByteArrayOutputStream();
                QrCodeService.writePng(ticket.getCodeUnique(), image);
                MimeBodyPart qr = new MimeBodyPart();
                qr.setDataHandler(new DataHandler(new ByteArrayDataSource(image.toByteArray(), "image/png")));
                qr.setFileName("Evently-billet-" + ticket.getId() + ".png");
                qr.setDisposition(MimeBodyPart.ATTACHMENT);
                parts.addBodyPart(qr);
            }
            message.setContent(parts);
        } else if (alternative != null) {
            message.setContent(alternative);
        } else {
            message.setText(text, StandardCharsets.UTF_8.name());
        }
        return message;
    }

    private List<Ticket> ticketsFor(Notification notification) {
        var reservation = notification.getReservation();
        if (tickets == null || reservation == null || reservation.getStatut() != ReservationStatus.CONFIRMEE
                || notification.getType() == null) return List.of();
        return switch (notification.getType()) {
            case BOOKING_CONFIRMED, COUNTER_TICKETS_ISSUED, INVITATION_BOOKING_CONFIRMED ->
                    tickets.findByReservation(reservation.getId()).stream()
                            .filter(ticket -> ticket.getStatut() == TicketStatus.VALIDE).toList();
            default -> List.of();
        };
    }

    private static boolean isTimeoutCause(Throwable t) {
        for (Throwable cur = t; cur != null; cur = cur.getCause()) {
            if (cur instanceof SocketTimeoutException) {
                return true;
            }
        }
        return false;
    }

    private static String sanitizeErrorMessage(String raw) {
        if (raw == null || raw.isBlank()) return "indisponibilité temporaire du serveur SMTP.";
        return raw.replaceAll("(?i)(password|token|secret)=\\S+", "$1=***");
    }
}
