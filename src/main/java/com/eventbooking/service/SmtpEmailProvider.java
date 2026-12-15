package com.eventbooking.service;

import com.eventbooking.model.Notification;
import com.eventbooking.service.ProviderResult.FailureKind;
import jakarta.enterprise.context.ApplicationScoped;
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

import javax.naming.InitialContext;
import javax.naming.NamingException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * Fournisseur réel d'envoi d'e-mails via Jakarta Mail (SMTP configurable ou session JNDI WildFly).
 * Ne bascule jamais silencieusement en mode DEMO et ne journalise aucun mot de passe.
 */
@ApplicationScoped
public class SmtpEmailProvider implements EmailProvider {

    private final ProviderConfiguration configuration;

    public SmtpEmailProvider() {
        this(new ProviderConfiguration());
    }

    public SmtpEmailProvider(ProviderConfiguration configuration) {
        this.configuration = configuration != null ? configuration : new ProviderConfiguration();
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
        if (!configuration.isSmtpConfigured()) {
            return ProviderResult.permanentFailure(FailureKind.PROVIDER_NOT_CONFIGURED,
                    "Serveur SMTP non configuré (variables SMTP_HOST et SMTP_FROM requises en mode REAL).");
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

    private MimeMessage buildMimeMessage(Session session, String recipient, Notification notification)
            throws MessagingException {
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
        if (html != null && !html.isBlank()) {
            MimeMultipart multipart = new MimeMultipart("alternative");
            MimeBodyPart textPart = new MimeBodyPart();
            textPart.setText(text, StandardCharsets.UTF_8.name());
            MimeBodyPart htmlPart = new MimeBodyPart();
            htmlPart.setContent(html, "text/html; charset=UTF-8");
            multipart.addBodyPart(textPart);
            multipart.addBodyPart(htmlPart);
            message.setContent(multipart);
        } else {
            message.setText(text, StandardCharsets.UTF_8.name());
        }
        return message;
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
