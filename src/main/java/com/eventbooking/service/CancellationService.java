package com.eventbooking.service;

import com.eventbooking.model.CancellationMode;
import com.eventbooking.model.CancellationProcessingMode;
import com.eventbooking.model.CancellationRequest;
import com.eventbooking.model.CancellationStatus;
import com.eventbooking.model.Event;
import com.eventbooking.model.EventStatus;
import com.eventbooking.model.NotificationType;
import com.eventbooking.model.RefundPolicy;
import com.eventbooking.model.RefundStatus;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationSource;
import com.eventbooking.model.ReservationStatus;
import com.eventbooking.model.Role;
import com.eventbooking.model.User;
import com.eventbooking.repository.CancellationRepository;
import com.eventbooking.repository.EventRepository;
import com.eventbooking.repository.ReservationRepository;
import com.eventbooking.repository.TicketRepository;
import com.eventbooking.repository.UserRepository;
import com.eventbooking.service.BookingRulesService.CancellationAvailability;
import com.eventbooking.service.BookingRulesService.CancellationRefundPreview;
import com.eventbooking.service.BookingRulesService.EffectiveBookingRules;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Service métier centralisant le cycle de vie complet des annulations
 * (client automatique, validation administrative, retrait, annulation directe admin,
 * annulation complète d'événement) et le suivi administratif des remboursements théoriques.
 *
 * <p>Ordre canonique des verrous pessimistes :
 * {@code Event -> Reservation -> CancellationRequest -> Ticket}.</p>
 */
@ApplicationScoped
public class CancellationService {

    @Inject
    private CancellationRepository cancellationRepository;

    @Inject
    private ReservationRepository reservationRepository;

    @Inject
    private EventRepository eventRepository;

    @Inject
    private UserRepository userRepository;

    @Inject
    private TicketRepository ticketRepository;

    @Inject
    private BookingRulesService bookingRulesService;

    @Inject
    private ReservationService reservationService;

    @Inject
    private NotificationService notificationService;

    private final Clock clock;

    public CancellationService() {
        this.clock = Clock.systemDefaultZone();
    }

    public CancellationService(CancellationRepository cancellationRepository,
                               ReservationRepository reservationRepository,
                               EventRepository eventRepository,
                               UserRepository userRepository,
                               TicketRepository ticketRepository,
                               BookingRulesService bookingRulesService,
                               ReservationService reservationService) {
        this(cancellationRepository, reservationRepository, eventRepository, userRepository,
                ticketRepository, bookingRulesService, reservationService, Clock.systemDefaultZone());
    }

    public CancellationService(CancellationRepository cancellationRepository,
                               ReservationRepository reservationRepository,
                               EventRepository eventRepository,
                               UserRepository userRepository,
                               TicketRepository ticketRepository,
                               BookingRulesService bookingRulesService,
                               ReservationService reservationService,
                               Clock clock) {
        this.cancellationRepository = cancellationRepository;
        this.reservationRepository = reservationRepository;
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.ticketRepository = ticketRepository;
        this.bookingRulesService = bookingRulesService;
        this.reservationService = reservationService;
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    public CancellationService(CancellationRepository cancellationRepository,
                               ReservationRepository reservationRepository,
                               EventRepository eventRepository,
                               UserRepository userRepository,
                               TicketRepository ticketRepository,
                               BookingRulesService bookingRulesService,
                               ReservationService reservationService,
                               NotificationService notificationService,
                               Clock clock) {
        this(cancellationRepository, reservationRepository, eventRepository, userRepository,
                ticketRepository, bookingRulesService, reservationService, clock);
        this.notificationService = notificationService;
    }

    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    public LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private BookingRulesService rulesService() {
        return bookingRulesService != null ? bookingRulesService : new BookingRulesService();
    }

    // =========================================================================
    // Parcours client : soumission & retrait
    // =========================================================================

    @Transactional
    public CancellationRequest submitClientCancellation(long clientId, Long reservationId, String rawReason) {
        if (reservationId == null) {
            throw new IllegalArgumentException("L'identifiant de la réservation est obligatoire.");
        }
        User client = userRepository.findById(clientId);
        if (client == null || client.getRole() != Role.CLIENT) {
            throw new IllegalStateException("Seul un compte client authentifié peut demander une annulation.");
        }

        Long[] scope = reservationRepository.findEventAndUserIds(reservationId);
        if (scope == null || scope[1] == null || !Long.valueOf(clientId).equals(scope[1])) {
            throw new IllegalArgumentException("Réservation introuvable pour votre compte.");
        }

        // Verrouillage canonique Event -> Reservation -> active CancellationRequest (aucune entité préchargée en L1 avant verrou)
        Event lockedEvent = eventRepository.findByIdWithLock(scope[0]);
        Reservation lockedRes = reservationRepository.findByIdWithLock(reservationId);
        if (lockedRes == null || lockedRes.getUser() == null
                || !Long.valueOf(clientId).equals(lockedRes.getUser().getId())) {
            throw new IllegalArgumentException("Réservation introuvable pour votre compte.");
        }

        CancellationRequest existingPending = cancellationRepository.findActivePendingByReservationWithLock(lockedRes.getId());
        if (existingPending != null) {
            throw new IllegalStateException("Une demande d'annulation est déjà en attente pour cette réservation.");
        }

        LocalDateTime currentTime = now();
        EffectiveBookingRules rules = rulesService().getEffectiveRules(lockedEvent.getId());
        CancellationAvailability availability = rulesService().checkCancellationAvailability(lockedRes, currentTime);
        if (!availability.allowed()) {
            throw new IllegalStateException(availability.reason());
        }

        if (ticketRepository != null && ticketRepository.existsUsedTicketForReservation(lockedRes.getId())) {
            throw new IllegalStateException(
                    "Impossible d’annuler cette réservation : au moins un billet a déjà été utilisé à l’entrée.");
        }

        String clientReason = normalizeText(rawReason, rules.cancellationReasonRequired(),
                "Le motif d'annulation est obligatoire pour cet événement.");

        CancellationRefundPreview refundPreview = BookingRulesService.computeTheoreticalRefund(
                lockedRes.resolveTotalAmount(), rules);

        CancellationRequest request = new CancellationRequest();
        request.setReservation(lockedRes);
        request.setEvent(lockedEvent);
        request.setBeneficiaryUser(lockedRes.getUser());
        request.setRequestedByUser(client);
        request.setCreatedAt(currentTime);
        request.setClientReason(clientReason);
        applyRefundSnapshot(request, refundPreview);

        if (rules.cancellationMode() == CancellationMode.ADMIN_APPROVAL) {
            request.setMode(CancellationProcessingMode.ADMIN_APPROVAL);
            request.setStatus(CancellationStatus.PENDING);
            CancellationRequest saved = cancellationRepository.save(request);
            if (notificationService != null) {
                notificationService.enqueueCancellationLifecycle(
                        NotificationType.CANCELLATION_REQUESTED, saved, lockedRes, "REQ");
            }
            return saved;
        }

        // Mode AUTOMATIC : exécution immédiate via la logique commune
        request.setMode(CancellationProcessingMode.AUTOMATIC);
        request.setStatus(CancellationStatus.APPROVED);
        request.setProcessedAt(currentTime);
        CancellationRequest saved = cancellationRepository.save(request);
        reservationService.confirmCancellationInternal(lockedRes, client, clientReason, true, currentTime);
        if (notificationService != null) {
            notificationService.enqueueCancellationLifecycle(
                    NotificationType.RESERVATION_CANCELLED, saved, lockedRes, "AUTO");
        }
        return saved;
    }

    @Transactional
    public CancellationRequest withdrawClientRequest(long clientId, Long requestId) {
        if (requestId == null) {
            throw new IllegalArgumentException("L'identifiant de la demande est obligatoire.");
        }
        Long[] scope = cancellationRepository.findEventAndReservationIds(requestId);
        if (scope == null) {
            throw new IllegalArgumentException("Demande d'annulation introuvable.");
        }

        eventRepository.findByIdWithLock(scope[0]);
        reservationRepository.findByIdWithLock(scope[1]);
        CancellationRequest locked = cancellationRepository.findByIdWithLock(requestId);
        if (locked == null) {
            throw new IllegalArgumentException("Demande d'annulation introuvable.");
        }
        boolean isOwner = (locked.getBeneficiaryUser() != null && Long.valueOf(clientId).equals(locked.getBeneficiaryUser().getId()))
                || (locked.getRequestedByUser() != null && Long.valueOf(clientId).equals(locked.getRequestedByUser().getId()));
        if (!isOwner) {
            throw new IllegalStateException("Vous ne pouvez retirer que vos propres demandes d'annulation.");
        }
        if (locked.getStatus() != CancellationStatus.PENDING) {
            throw new IllegalStateException("Seule une demande encore en attente peut être retirée.");
        }

        LocalDateTime currentTime = now();
        locked.setStatus(CancellationStatus.WITHDRAWN);
        locked.setProcessedAt(currentTime);
        locked.setRefundStatus(RefundStatus.NOT_APPLICABLE);
        locked.setRefundableAmount(BigDecimal.ZERO);
        locked.setNonRefundableAmount(locked.getInitialAmount());
        CancellationRequest updated = cancellationRepository.update(locked);
        if (notificationService != null) {
            notificationService.enqueueCancellationLifecycle(
                    NotificationType.CANCELLATION_WITHDRAWN, updated, updated.getReservation(), "WITHDRAWN");
        }
        return updated;
    }

    // =========================================================================
    // Décisions administratives sur les demandes en attente
    // =========================================================================

    @Transactional
    public CancellationRequest approveRequest(long adminId, Long requestId, String adminComment, boolean allowRuleOverride) {
        User admin = requireAdmin(adminId);
        if (requestId == null) {
            throw new IllegalArgumentException("L'identifiant de la demande est obligatoire.");
        }
        Long[] scope = cancellationRepository.findEventAndReservationIds(requestId);
        if (scope == null) {
            throw new IllegalArgumentException("Demande d'annulation introuvable.");
        }

        Event lockedEvent = eventRepository.findByIdWithLock(scope[0]);
        Reservation lockedRes = reservationRepository.findByIdWithLock(scope[1]);
        CancellationRequest lockedReq = cancellationRepository.findByIdWithLock(requestId);

        if (lockedReq == null) {
            throw new IllegalArgumentException("Demande d'annulation introuvable.");
        }
        if (lockedReq.getStatus() != CancellationStatus.PENDING) {
            throw new IllegalStateException(
                    "Cette demande n'est plus en attente (statut actuel : " + lockedReq.getStatus().getLabel() + ").");
        }

        LocalDateTime currentTime = now();
        String comment = normalizeText(adminComment, false, null);

        // Vérification stricte de l'intégrité au moment du traitement administratif
        String nonTreatableReason = checkIntegrityAtApproval(lockedEvent, lockedRes, currentTime, allowRuleOverride);
        if (nonTreatableReason != null) {
            lockedReq.setStatus(CancellationStatus.EXPIRED);
            lockedReq.setProcessedByUser(admin);
            lockedReq.setProcessedAt(currentTime);
            lockedReq.setAdminComment(combineComment(nonTreatableReason, comment));
            lockedReq.setRefundStatus(RefundStatus.NOT_APPLICABLE);
            lockedReq.setRefundableAmount(BigDecimal.ZERO);
            lockedReq.setNonRefundableAmount(lockedReq.getInitialAmount());
            return cancellationRepository.update(lockedReq);
        }

        if (allowRuleOverride && !rulesService().checkCancellationAvailability(lockedRes, currentTime).allowed()) {
            String overrideNote = comment != null ? comment : "Dérogation administrative lors de l'approbation";
            lockedReq.setAdminOverride(true);
            lockedReq.setOverrideReason(overrideNote);
        }

        lockedReq.setStatus(CancellationStatus.APPROVED);
        lockedReq.setProcessedByUser(admin);
        lockedReq.setProcessedAt(currentTime);
        lockedReq.setAdminComment(comment);

        // Conserve l'instantané financier établi lors de la soumission de la demande (ne pas recalculer rétroactivement)
        if (lockedReq.getInitialAmount().signum() == 0) {
            lockedReq.setRefundStatus(RefundStatus.NOT_APPLICABLE);
        } else if (lockedReq.getRefundableAmount().signum() > 0) {
            lockedReq.setRefundStatus(RefundStatus.PENDING);
        } else {
            lockedReq.setRefundStatus(RefundStatus.NOT_REFUNDABLE);
        }

        String effectiveResReason = comment != null ? comment : lockedReq.getClientReason();
        reservationService.confirmCancellationInternal(lockedRes, admin, effectiveResReason, true, currentTime);
        CancellationRequest updated = cancellationRepository.update(lockedReq);
        if (notificationService != null) {
            notificationService.enqueueCancellationLifecycle(
                    NotificationType.CANCELLATION_APPROVED, updated, lockedRes, "APPROVED");
        }
        return updated;
    }

    @Transactional
    public CancellationRequest rejectRequest(long adminId, Long requestId, String adminComment) {
        User admin = requireAdmin(adminId);
        if (requestId == null) {
            throw new IllegalArgumentException("L'identifiant de la demande est obligatoire.");
        }
        String mandatoryComment = normalizeText(adminComment, true, "Le motif du refus administratif est obligatoire.");

        Long[] scope = cancellationRepository.findEventAndReservationIds(requestId);
        if (scope == null) {
            throw new IllegalArgumentException("Demande d'annulation introuvable.");
        }

        eventRepository.findByIdWithLock(scope[0]);
        reservationRepository.findByIdWithLock(scope[1]);
        CancellationRequest lockedReq = cancellationRepository.findByIdWithLock(requestId);

        if (lockedReq == null) {
            throw new IllegalArgumentException("Demande d'annulation introuvable.");
        }
        if (lockedReq.getStatus() != CancellationStatus.PENDING) {
            throw new IllegalStateException(
                    "Cette demande a déjà été traitée (statut actuel : " + lockedReq.getStatus().getLabel() + ").");
        }

        LocalDateTime currentTime = now();
        lockedReq.setStatus(CancellationStatus.REJECTED);
        lockedReq.setProcessedByUser(admin);
        lockedReq.setProcessedAt(currentTime);
        lockedReq.setAdminComment(mandatoryComment);
        lockedReq.setRefundStatus(RefundStatus.NOT_APPLICABLE);
        lockedReq.setRefundableAmount(BigDecimal.ZERO);
        lockedReq.setNonRefundableAmount(lockedReq.getInitialAmount());
        CancellationRequest updated = cancellationRepository.update(lockedReq);
        if (notificationService != null) {
            notificationService.enqueueCancellationLifecycle(
                    NotificationType.CANCELLATION_REJECTED, updated, updated.getReservation(), "REJECTED");
        }
        return updated;
    }

    // =========================================================================
    // Annulation directe administrative depuis /admin/reservations/{id}
    // =========================================================================

    @Transactional
    public CancellationRequest adminCancelReservation(long adminId, Long reservationId, String reason, boolean explicitOverride) {
        User admin = requireAdmin(adminId);
        if (reservationId == null) {
            throw new IllegalArgumentException("L'identifiant de la réservation est obligatoire.");
        }
        String mandatoryReason = normalizeText(reason, true, "Un motif administratif est obligatoire pour annuler directement une réservation.");

        Long[] scope = reservationRepository.findEventAndUserIds(reservationId);
        if (scope == null) {
            throw new IllegalArgumentException("Réservation introuvable.");
        }

        Event lockedEvent = eventRepository.findByIdWithLock(scope[0]);
        Reservation lockedRes = reservationRepository.findByIdWithLock(reservationId);
        if (lockedRes == null) {
            throw new IllegalArgumentException("Réservation introuvable.");
        }
        if (lockedRes.getStatut() == ReservationStatus.ANNULEE) {
            throw new IllegalStateException("Cette réservation est déjà annulée.");
        }
        if (ticketRepository != null && ticketRepository.existsUsedTicketForReservation(lockedRes.getId())) {
            throw new IllegalStateException(
                    "Impossible d’annuler individuellement cette réservation : au moins un billet a déjà été utilisé.");
        }

        LocalDateTime currentTime = now();
        CancellationAvailability standardCheck = rulesService().checkCancellationAvailability(lockedRes, currentTime);
        boolean usedOverride = false;
        String overrideReason = null;
        if (!standardCheck.allowed()) {
            if (!explicitOverride) {
                throw new IllegalStateException(
                        standardCheck.reason() + " Cochez la dérogation administrative explicite pour confirmer cette annulation.");
            }
            usedOverride = true;
            overrideReason = mandatoryReason;
        }

        EffectiveBookingRules rules = rulesService().getEffectiveRules(lockedEvent.getId());
        CancellationRefundPreview refundPreview = BookingRulesService.computeTheoreticalRefund(
                lockedRes.resolveTotalAmount(), rules);

        CancellationRequest pendingReq = cancellationRepository.findActivePendingByReservationWithLock(lockedRes.getId());
        CancellationRequest record = pendingReq != null ? pendingReq : new CancellationRequest();
        if (pendingReq == null) {
            record.setReservation(lockedRes);
            record.setEvent(lockedEvent);
            record.setBeneficiaryUser(lockedRes.getUser());
            record.setRequestedByUser(admin);
            record.setCreatedAt(currentTime);
        }
        record.setMode(CancellationProcessingMode.ADMIN_DIRECT);
        record.setStatus(CancellationStatus.APPROVED);
        record.setAdminOverride(usedOverride);
        record.setOverrideReason(overrideReason);
        record.setProcessedByUser(admin);
        record.setProcessedAt(currentTime);
        record.setAdminComment(mandatoryReason);
        applyRefundSnapshot(record, refundPreview);

        reservationService.confirmCancellationInternal(lockedRes, admin, mandatoryReason, true, currentTime);
        CancellationRequest saved = pendingReq != null ? cancellationRepository.update(record) : cancellationRepository.save(record);
        if (notificationService != null) {
            notificationService.enqueueCancellationLifecycle(
                    NotificationType.RESERVATION_CANCELLED, saved, lockedRes, "DIRECT");
        }
        return saved;
    }

    // =========================================================================
    // Annulation complète d'un événement & traitement en bloc
    // =========================================================================

    @Transactional
    public Event cancelEventWithReservations(Long adminId, Long eventId, String reason, boolean fullRefundDefault) {
        if (eventId == null) {
            throw new IllegalArgumentException("L'identifiant de l'événement est obligatoire.");
        }
        User admin = null;
        if (adminId != null) {
            admin = requireAdmin(adminId);
        }
        String mandatoryReason = normalizeText(reason, true, "Le motif d’annulation de l’événement est obligatoire.");

        Event lockedEvent = eventRepository.findByIdWithLock(eventId);
        if (lockedEvent == null) {
            throw new IllegalArgumentException("Événement introuvable avec l'identifiant : " + eventId);
        }
        if (lockedEvent.getStatut() == EventStatus.TERMINE) {
            throw new IllegalStateException("Impossible d’annuler un événement déjà terminé.");
        }
        if (lockedEvent.getStatut() == EventStatus.ANNULE) {
            throw new IllegalStateException("Cet événement est déjà annulé.");
        }

        LocalDateTime currentTime = now();
        lockedEvent.setStatut(EventStatus.ANNULE);
        Event updatedEvent = eventRepository.update(lockedEvent);

        EffectiveBookingRules effectiveRules = rulesService().getEffectiveRules(eventId);
        List<CancellationRequest> pendingList = cancellationRepository.findPendingByEventWithLock(eventId);
        Map<Long, CancellationRequest> pendingByReservation = new HashMap<>();
        for (CancellationRequest p : pendingList) {
            if (p.getReservation() != null && p.getReservation().getId() != null) {
                pendingByReservation.put(p.getReservation().getId(), p);
            }
        }

        List<Reservation> confirmedList = reservationRepository.findConfirmedByEventWithLock(eventId);
        Map<Reservation, CancellationRequest> notifiedMap = new java.util.LinkedHashMap<>();
        for (Reservation res : confirmedList) {
            CancellationRefundPreview refundPreview = fullRefundDefault
                    ? BookingRulesService.computeTheoreticalRefund(res.resolveTotalAmount(), RefundPolicy.FULL, 100)
                    : BookingRulesService.computeTheoreticalRefund(res.resolveTotalAmount(), effectiveRules);

            CancellationRequest existingPending = pendingByReservation.remove(res.getId());
            CancellationRequest record = existingPending != null ? existingPending : new CancellationRequest();
            if (existingPending == null) {
                record.setReservation(res);
                record.setEvent(updatedEvent);
                record.setBeneficiaryUser(res.getUser());
                record.setRequestedByUser(admin);
                record.setCreatedAt(currentTime);
            }
            record.setMode(CancellationProcessingMode.EVENT_CANCELLATION);
            record.setStatus(CancellationStatus.APPROVED);
            record.setAdminOverride(false);
            record.setProcessedByUser(admin);
            record.setProcessedAt(currentTime);
            record.setAdminComment(mandatoryReason);
            applyRefundSnapshot(record, refundPreview);

            // Annule la réservation en invalidant les billets VALIDE mais en conservant les éventuels billets UTILISE
            reservationService.confirmCancellationInternal(res, admin, mandatoryReason, false, currentTime);
            CancellationRequest persisted;
            if (existingPending != null) {
                persisted = cancellationRepository.update(record);
            } else {
                persisted = cancellationRepository.save(record);
            }
            notifiedMap.put(res, persisted);
        }

        // Clôture toute éventuelle demande encore PENDING dont la réservation n'était plus CONFIRMEE
        for (CancellationRequest orphan : pendingByReservation.values()) {
            orphan.setStatus(CancellationStatus.EXPIRED);
            orphan.setProcessedByUser(admin);
            orphan.setProcessedAt(currentTime);
            orphan.setAdminComment("Demande clôturée automatiquement suite à l’annulation de l’événement.");
            orphan.setRefundStatus(RefundStatus.NOT_APPLICABLE);
            orphan.setRefundableAmount(BigDecimal.ZERO);
            orphan.setNonRefundableAmount(orphan.getInitialAmount());
            cancellationRepository.update(orphan);
        }

        if (notificationService != null) {
            notificationService.enqueueEventCancelled(updatedEvent, notifiedMap);
        }

        return updatedEvent;
    }

    // =========================================================================
    // Suivi administratif du remboursement théorique (sans passerelle bancaire)
    // =========================================================================

    @Transactional
    public CancellationRequest markManualRefund(long adminId, Long requestId, String refundReference, String refundNote) {
        User admin = requireAdmin(adminId);
        if (requestId == null) {
            throw new IllegalArgumentException("L'identifiant de la demande est obligatoire.");
        }
        String cleanRef = normalizeText(refundReference, true, "La référence ou justification du traitement manuel est obligatoire.");
        if (cleanRef.length() > 120) {
            throw new IllegalArgumentException("La référence ne doit pas dépasser 120 caractères.");
        }
        String cleanNote = normalizeText(refundNote, false, null);
        if (cleanNote != null && cleanNote.length() > 255) {
            throw new IllegalArgumentException("La note de remboursement ne doit pas dépasser 255 caractères.");
        }

        CancellationRequest locked = cancellationRepository.findByIdWithLock(requestId);
        if (locked == null) {
            throw new IllegalArgumentException("Demande d'annulation introuvable.");
        }
        if (locked.getStatus() != CancellationStatus.APPROVED) {
            throw new IllegalStateException("Seule une annulation acceptée peut faire l'objet d'un suivi de remboursement.");
        }
        if (locked.getRefundStatus() == RefundStatus.PROCESSED_MANUALLY) {
            throw new IllegalStateException("Le traitement manuel de ce remboursement a déjà été déclaré.");
        }
        if (locked.getRefundStatus() != RefundStatus.PENDING || locked.getRefundableAmount().signum() <= 0) {
            throw new IllegalStateException("Aucun remboursement théorique n'est à traiter pour cette annulation.");
        }

        locked.setRefundStatus(RefundStatus.PROCESSED_MANUALLY);
        locked.setRefundReference(cleanRef);
        locked.setRefundNote(cleanNote);
        locked.setRefundUpdatedByUser(admin);
        locked.setRefundUpdatedAt(now());
        CancellationRequest updated = cancellationRepository.update(locked);
        if (notificationService != null && updated.getReservation() != null) {
            notificationService.enqueueCancellationLifecycle(
                    NotificationType.REFUND_STATUS_UPDATED, updated, updated.getReservation(), "REFUND");
        }
        return updated;
    }

    // =========================================================================
    // Consultation, recherche et KPI
    // =========================================================================

    public CancellationRequest getWithDetails(Long id) {
        return cancellationRepository != null ? cancellationRepository.findByIdWithDetails(id) : null;
    }

    public CancellationRequest getActivePendingForReservation(Long reservationId) {
        return cancellationRepository != null ? cancellationRepository.findActivePendingByReservation(reservationId) : null;
    }

    public Map<Long, CancellationRequest> getLatestByReservationIds(List<Long> reservationIds) {
        return cancellationRepository != null
                ? cancellationRepository.findLatestByReservationIds(reservationIds)
                : Map.of();
    }

    public List<CancellationRequest> getHistoryForReservation(Long reservationId) {
        return cancellationRepository != null ? cancellationRepository.findByReservation(reservationId) : List.of();
    }

    public List<CancellationRequest> searchRequests(String query,
                                                    Long eventId,
                                                    CancellationStatus status,
                                                    CancellationProcessingMode mode,
                                                    ReservationSource source,
                                                    RefundStatus refundStatus,
                                                    LocalDate dateFrom,
                                                    LocalDate dateTo) {
        if (cancellationRepository == null) return List.of();
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return cancellationRepository.findAllWithDetails().stream()
                .filter(c -> eventId == null || (c.getEvent() != null && eventId.equals(c.getEvent().getId())))
                .filter(c -> status == null || c.getStatus() == status)
                .filter(c -> mode == null || c.getMode() == mode)
                .filter(c -> source == null || (c.getReservation() != null && c.getReservation().getSource() == source))
                .filter(c -> refundStatus == null || c.getRefundStatus() == refundStatus)
                .filter(c -> dateFrom == null || !c.getCreatedAt().toLocalDate().isBefore(dateFrom))
                .filter(c -> dateTo == null || !c.getCreatedAt().toLocalDate().isAfter(dateTo))
                .filter(c -> matchesQuery(c, needle))
                .toList();
    }

    public CancellationKpiSummary getKpiSummary() {
        if (cancellationRepository == null) {
            return new CancellationKpiSummary(0, 0, 0, 0, 0, 0,
                    BigDecimal.ZERO, BigDecimal.ZERO, 0, 0);
        }
        Map<CancellationStatus, Long> byStatus = cancellationRepository.countByStatus();
        Map<RefundStatus, Long> byRefund = cancellationRepository.countByRefundStatus();
        long released = reservationRepository != null ? reservationRepository.sumTotalReleasedPlaces() : 0L;
        return new CancellationKpiSummary(
                byStatus.getOrDefault(CancellationStatus.PENDING, 0L),
                byStatus.getOrDefault(CancellationStatus.APPROVED, 0L),
                byStatus.getOrDefault(CancellationStatus.REJECTED, 0L),
                byStatus.getOrDefault(CancellationStatus.WITHDRAWN, 0L),
                byStatus.getOrDefault(CancellationStatus.EXPIRED, 0L),
                released,
                cancellationRepository.sumApprovedRefundableAmount().setScale(2, RoundingMode.HALF_UP),
                cancellationRepository.sumPendingRefundableAmount().setScale(2, RoundingMode.HALF_UP),
                byRefund.getOrDefault(RefundStatus.PENDING, 0L),
                byRefund.getOrDefault(RefundStatus.PROCESSED_MANUALLY, 0L)
        );
    }

    // =========================================================================
    // Utilitaires internes
    // =========================================================================

    private User requireAdmin(long adminId) {
        User admin = userRepository != null ? userRepository.findById(adminId) : null;
        if (admin == null || admin.getRole() != Role.ADMIN) {
            throw new IllegalStateException("Seul un administrateur authentifié peut exécuter cette opération.");
        }
        return admin;
    }

    private String checkIntegrityAtApproval(Event lockedEvent, Reservation lockedRes, LocalDateTime at, boolean allowRuleOverride) {
        if (lockedRes.getStatut() == ReservationStatus.ANNULEE) {
            return "La réservation est déjà annulée.";
        }
        if (lockedEvent.getStatut() == EventStatus.ANNULE) {
            return "L’événement associé a déjà été annulé.";
        }
        if (lockedEvent.getStatut() == EventStatus.TERMINE || !lockedEvent.getDateDebut().isAfter(at)) {
            return "L’événement a déjà commencé ou est terminé.";
        }
        if (ticketRepository != null && ticketRepository.existsUsedTicketForReservation(lockedRes.getId())) {
            return "Au moins un billet de cette réservation a déjà été utilisé à l’entrée.";
        }
        if (!allowRuleOverride) {
            CancellationAvailability availability = rulesService().checkCancellationAvailability(lockedRes, at);
            if (!availability.allowed()) {
                return availability.reason();
            }
        }
        return null;
    }

    private static void applyRefundSnapshot(CancellationRequest target, CancellationRefundPreview preview) {
        target.setInitialAmount(preview.initialAmount());
        target.setAppliedRefundPercent(preview.appliedPercent());
        target.setRefundableAmount(preview.refundableAmount());
        target.setNonRefundableAmount(preview.nonRefundableAmount());
        target.setRefundStatus(preview.defaultStatus());
    }

    private static String normalizeText(String raw, boolean required, String missingMessage) {
        String trimmed = raw == null ? "" : raw.strip();
        if (trimmed.isEmpty()) {
            if (required) {
                throw new IllegalArgumentException(missingMessage);
            }
            return null;
        }
        if (trimmed.length() > 500) {
            throw new IllegalArgumentException("Le texte saisi ne doit pas dépasser 500 caractères.");
        }
        if (trimmed.codePoints().anyMatch(ch -> Character.isISOControl(ch) && ch != '\n' && ch != '\r' && ch != '\t')) {
            throw new IllegalArgumentException("Le texte contient des caractères de contrôle invalides.");
        }
        return trimmed;
    }

    private static String combineComment(String primary, String extra) {
        if (extra == null || extra.isBlank()) return primary;
        String combined = primary + " (" + extra + ")";
        return combined.length() > 500 ? combined.substring(0, 500) : combined;
    }

    private static boolean matchesQuery(CancellationRequest c, String needle) {
        if (needle.isEmpty()) return true;
        if (("ann-" + c.getId()).contains(needle) || String.valueOf(c.getId()).equals(needle)) return true;
        if (c.getReservation() != null && c.getReservation().getId() != null) {
            String ref = "evt-" + c.getReservation().getId();
            if (ref.contains(needle) || String.valueOf(c.getReservation().getId()).equals(needle)) return true;
        }
        String name = c.getDisplayBeneficiaryName();
        if (name != null && name.toLowerCase(Locale.ROOT).contains(needle)) return true;
        String email = c.getDisplayBeneficiaryEmail();
        if (email != null && email.toLowerCase(Locale.ROOT).contains(needle)) return true;
        if (c.getEvent() != null && c.getEvent().getTitre() != null
                && c.getEvent().getTitre().toLowerCase(Locale.ROOT).contains(needle)) return true;
        if (c.getClientReason() != null && c.getClientReason().toLowerCase(Locale.ROOT).contains(needle)) return true;
        return false;
    }

    public record CancellationKpiSummary(
            long pendingCount,
            long approvedCount,
            long rejectedCount,
            long withdrawnCount,
            long expiredCount,
            long releasedPlacesCount,
            BigDecimal totalRefundableAmount,
            BigDecimal pendingRefundableAmount,
            long pendingRefundsCount,
            long manuallyProcessedRefundsCount
    ) {
        public long getPendingCount() { return pendingCount; }
        public long getApprovedCount() { return approvedCount; }
        public long getRejectedCount() { return rejectedCount; }
        public long getWithdrawnCount() { return withdrawnCount; }
        public long getExpiredCount() { return expiredCount; }
        public long getReleasedPlacesCount() { return releasedPlacesCount; }
        public BigDecimal getTotalRefundableAmount() { return totalRefundableAmount; }
        public BigDecimal getPendingRefundableAmount() { return pendingRefundableAmount; }
        public long getPendingRefundsCount() { return pendingRefundsCount; }
        public long getManuallyProcessedRefundsCount() { return manuallyProcessedRefundsCount; }
    }
}
