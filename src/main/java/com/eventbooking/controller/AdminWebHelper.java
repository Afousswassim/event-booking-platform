package com.eventbooking.controller;

import com.eventbooking.model.CancellationProcessingMode;
import com.eventbooking.model.CancellationStatus;
import com.eventbooking.model.EventStatus;
import com.eventbooking.model.InvitationStatus;
import com.eventbooking.model.NotificationChannel;
import com.eventbooking.model.NotificationMode;
import com.eventbooking.model.NotificationStatus;
import com.eventbooking.model.NotificationType;
import com.eventbooking.model.PriorityLevel;
import com.eventbooking.model.RefundPolicy;
import com.eventbooking.model.RefundStatus;
import com.eventbooking.model.ReservationSource;
import com.eventbooking.model.ReservationStatus;
import com.eventbooking.model.TicketStatus;
import com.eventbooking.security.AuthSession;
import com.eventbooking.service.ProviderConfiguration;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Utilitaires partagés pour les contrôleurs de l'espace administrateur.
 */
final class AdminWebHelper {
    private static final ProviderConfiguration PROVIDERS = new ProviderConfiguration();
    private static final String FLASH_SUCCESS = AdminWebHelper.class.getName() + ".flashSuccess";
    private static final String FLASH_ERROR = AdminWebHelper.class.getName() + ".flashError";

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH);
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATETIME_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm", Locale.FRENCH);
    private static final DateTimeFormatter INPUT_DATETIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");

    private AdminWebHelper() {
    }

    static Long positiveId(String input) {
        return ReservationServlet.positiveId(input);
    }

    static <T> List<T> page(HttpServletRequest request, List<T> matches, String path, String... filters) {
        final int pageSize = 12;
        int pages = Math.max(1, (int) Math.ceilDiv((long) matches.size(), pageSize));
        Long requested = positiveId(request.getParameter("page"));
        int number = requested == null ? 1 : (int) Math.min(pages, requested);
        int from = (number - 1) * pageSize;
        Map<String, String> parameters = new LinkedHashMap<>();
        for (String key : filters) {
            String value = trimToNull(request.getParameter(key));
            if (value != null) parameters.put(key, value);
        }
        request.setAttribute("pageNumber", number);
        request.setAttribute("pageCount", pages);
        request.setAttribute("pageTotal", matches.size());
        request.setAttribute("pagePath", path);
        request.setAttribute("pageFilters", parameters);
        return matches.subList(from, from + Math.min(pageSize, matches.size() - from));
    }

    static Long pathId(String pathInfo) {
        if (pathInfo == null || !pathInfo.matches("/[1-9][0-9]{0,18}")) {
            return null;
        }
        return positiveId(pathInfo.substring(1));
    }

    static void preparePage(HttpServletRequest request, String activeTab) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            request.setAttribute("csrfToken", AuthSession.csrfToken(session));
            Object success = session.getAttribute(FLASH_SUCCESS);
            if (success instanceof String msg) {
                request.setAttribute("adminSuccess", msg);
                session.removeAttribute(FLASH_SUCCESS);
            }
            Object error = session.getAttribute(FLASH_ERROR);
            if (error instanceof String msg) {
                request.setAttribute("adminError", msg);
                session.removeAttribute(FLASH_ERROR);
            }
        }
        request.setAttribute("adminTab", activeTab);
        request.setAttribute("smsChannelEnabled", PROVIDERS.isSmsChannelEnabled());
    }

    static void flashSuccess(HttpServletRequest request, String message) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.setAttribute(FLASH_SUCCESS, message);
        }
    }

    static void flashError(HttpServletRequest request, String message) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.setAttribute(FLASH_ERROR, message);
        }
    }

    static void seeOther(HttpServletRequest request, HttpServletResponse response, String relativePath) {
        response.setStatus(HttpServletResponse.SC_SEE_OTHER);
        response.setHeader("Location", request.getContextPath() + relativePath);
    }

    static void forwardNotFound(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        response.sendError(HttpServletResponse.SC_NOT_FOUND);
    }

    static String formatDate(LocalDateTime dateTime) {
        return dateTime == null ? "" : DATE_FORMAT.format(dateTime);
    }

    static String formatTime(LocalDateTime dateTime) {
        return dateTime == null ? "" : TIME_FORMAT.format(dateTime);
    }

    static String formatDateTime(LocalDateTime dateTime) {
        return dateTime == null ? "" : DATETIME_FORMAT.format(dateTime);
    }

    static String formatInputDateTime(LocalDateTime dateTime) {
        return dateTime == null ? "" : INPUT_DATETIME_FORMAT.format(dateTime);
    }

    static String formatAmount(BigDecimal price) {
        if (price == null) return "0 DH";
        return NumberFormat.getNumberInstance(Locale.FRANCE).format(price) + " DH";
    }

    static String formatPriceLabel(BigDecimal price) {
        if (price == null || price.signum() == 0) return "Gratuit";
        return formatAmount(price);
    }

    static String eventStatusLabel(EventStatus status) {
        if (status == null) return "";
        return switch (status) {
            case BROUILLON -> "Brouillon";
            case PUBLIE -> "Publié";
            case TERMINE -> "Terminé";
            case ANNULE -> "Annulé";
        };
    }

    static String reservationStatusLabel(ReservationStatus status) {
        if (status == null) return "";
        return switch (status) {
            case CONFIRMEE -> "Confirmée";
            case ANNULEE -> "Annulée";
        };
    }

    static String ticketStatusLabel(TicketStatus status) {
        if (status == null) return "";
        return switch (status) {
            case VALIDE -> "Valide";
            case UTILISE -> "Utilisé";
            case ANNULE -> "Annulé";
        };
    }

    static String sourceLabel(ReservationSource source) {
        if (source == null) return "En ligne";
        return switch (source) {
            case ONLINE -> "En ligne";
            case GUICHET -> "Guichet";
            case INVITATION -> "Invitation";
        };
    }

    static String invitationStatusLabel(InvitationStatus status) {
        return status == null ? "" : status.getLabel();
    }

    static String priorityLabel(PriorityLevel level) {
        return level == null ? PriorityLevel.STANDARD.getLabel() : level.getLabel();
    }

    static String prioritySourceLabel(String source) {
        if (source == null || source.isBlank() || "NONE".equals(source)) return "Par défaut";
        if ("EVENT".equals(source)) return "Spécifique à l’événement";
        if ("GLOBAL".equals(source)) return "Globale client";
        return source;
    }

    static String cancellationStatusLabel(CancellationStatus status) {
        return status == null ? "" : status.getLabel();
    }

    static String cancellationModeLabel(CancellationProcessingMode mode) {
        return mode == null ? "" : mode.getLabel();
    }

    static String refundPolicyLabel(RefundPolicy policy) {
        return policy == null ? RefundPolicy.NONE.getLabel() : policy.getLabel();
    }

    static String refundStatusLabel(RefundStatus status) {
        return status == null ? RefundStatus.NOT_APPLICABLE.getLabel() : status.getLabel();
    }

    static String notificationStatusLabel(NotificationStatus status) {
        return status == null ? "" : status.getLabel();
    }

    static String notificationTypeLabel(NotificationType type) {
        return type == null ? "" : type.getLabel();
    }

    static String notificationChannelLabel(NotificationChannel channel) {
        return channel == null ? "" : channel.getLabel();
    }

    static String notificationModeLabel(NotificationMode mode) {
        return mode == null ? NotificationMode.DEMO.getLabel() : mode.getLabel();
    }

    static String buildInviteUrl(HttpServletRequest request, String token) {
        if (request == null || token == null || token.isBlank()) {
            return "";
        }
        String scheme = request.getScheme() != null ? request.getScheme() : "http";
        String host = request.getServerName() != null ? request.getServerName() : "";
        int port = request.getServerPort();
        StringBuilder url = new StringBuilder();
        if (!host.isBlank()) {
            url.append(scheme).append("://").append(host);
            boolean standardPort = ("http".equalsIgnoreCase(scheme) && port == 80)
                    || ("https".equalsIgnoreCase(scheme) && port == 443)
                    || port <= 0;
            if (!standardPort) {
                url.append(':').append(port);
            }
        }
        String contextPath = request.getContextPath() != null ? request.getContextPath() : "";
        url.append(contextPath).append("/invite/").append(token);
        return url.toString();
    }

    static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
