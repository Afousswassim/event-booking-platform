package com.eventbooking.service;

import com.eventbooking.model.BookingRules;
import com.eventbooking.model.CancellationMode;
import com.eventbooking.model.Event;
import com.eventbooking.model.EventStatus;
import com.eventbooking.model.RefundPolicy;
import com.eventbooking.model.RefundStatus;
import com.eventbooking.model.Reservation;
import com.eventbooking.model.ReservationSource;
import com.eventbooking.model.ReservationStatus;
import com.eventbooking.repository.BookingRulesRepository;
import com.eventbooking.repository.EventRepository;
import com.eventbooking.repository.ReservationRepository;
import com.eventbooking.repository.ReservationRepository.QuotaUsageSummary;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Service centralisé de résolution et de configuration des règles métier
 * de réservation, d'annulation, de distribution au guichet, d'invitation
 * et de gestion des priorités / quotas.
 *
 * <p>Modèle des quotas :
 * au niveau global, {@code priorityVipQuota} et {@code priorityQuota} représentent des
 * pourcentages (0 à 100 %, somme <= 100 %) convertis par arrondi entier inférieur
 * ({@code Math.floor(capacite * pct / 100.0)}) pour s'adapter à toute capacité d'événement.
 * Au niveau d'une surcharge spécifique à un événement, ces deux champs représentent des
 * nombres exacts de places (somme <= capacité de l'événement).</p>
 */
@ApplicationScoped
public class BookingRulesService {

    public static final int DEFAULT_MAX_TICKETS = 8;
    public static final int DEFAULT_INVITATION_VALIDITY_HOURS = 48;
    public static final int DEFAULT_INVITATION_MAX_USES = 1;
    public static final int DEFAULT_PRIORITY_WINDOW_HOURS = 24;
    public static final int MAX_TICKETS_UPPER_BOUND = 100;
    public static final int MAX_CUTOFF_HOURS = 8760;
    public static final int MAX_INVITATION_USES_UPPER_BOUND = 10000;

    @Inject
    private BookingRulesRepository rulesRepository;

    @Inject
    private EventRepository eventRepository;

    @Inject
    private ReservationRepository reservationRepository;

    public BookingRulesService() {
    }

    public BookingRulesService(BookingRulesRepository rulesRepository, EventRepository eventRepository) {
        this(rulesRepository, eventRepository, null);
    }

    public BookingRulesService(BookingRulesRepository rulesRepository,
                               EventRepository eventRepository,
                               ReservationRepository reservationRepository) {
        this.rulesRepository = rulesRepository;
        this.eventRepository = eventRepository;
        this.reservationRepository = reservationRepository;
    }

    /**
     * Convertit un pourcentage global en nombre de places par arrondi entier inférieur.
     */
    public static int computeSeatsFromPercent(int eventCapacity, int percent) {
        if (eventCapacity <= 0 || percent <= 0) {
            return 0;
        }
        return (int) Math.min(eventCapacity, (eventCapacity * (long) percent) / 100L);
    }

    /**
     * Retourne la configuration globale ou les valeurs par défaut compatibles si la base n'est pas encore initialisée.
     */
    public EffectiveBookingRules getGlobalRules() {
        BookingRules global = rulesRepository != null ? rulesRepository.findGlobal() : null;
        if (global == null) {
            return new EffectiveBookingRules(
                    null, false, true, DEFAULT_MAX_TICKETS, 0, true, 0,
                    CancellationMode.AUTOMATIC, false, true, RefundPolicy.NONE, 0,
                    false, DEFAULT_MAX_TICKETS,
                    true, DEFAULT_INVITATION_VALIDITY_HOURS, DEFAULT_INVITATION_MAX_USES,
                    false, 0, 0, DEFAULT_PRIORITY_WINDOW_HOURS,
                    true, false, false, true, true, true, true, true, false, false, DEFAULT_PRIORITY_WINDOW_HOURS
            );
        }
        return fromEntity(null, false, global);
    }

    /**
     * Résout les règles effectives pour un événement donné (surcharge spécifique si présente, sinon globales).
     */
    public EffectiveBookingRules getEffectiveRules(Long eventId) {
        if (eventId != null && rulesRepository != null) {
            BookingRules override = rulesRepository.findByEventId(eventId);
            if (override != null) {
                return fromEntity(eventId, true, override);
            }
        }
        EffectiveBookingRules global = getGlobalRules();
        return new EffectiveBookingRules(
                eventId,
                false,
                global.reservationsEnabled(),
                global.maxTicketsPerReservation(),
                global.reservationCutoffHours(),
                global.cancellationsEnabled(),
                global.cancellationCutoffHours(),
                global.cancellationMode(),
                global.cancellationReasonRequired(),
                global.invitationCancellationsEnabled(),
                global.refundPolicy(),
                global.refundRatePercent(),
                global.counterDistributionEnabled(),
                global.counterMaxTicketsPerOperation(),
                global.invitationsEnabled(),
                global.invitationValidityHours(),
                global.invitationMaxUses(),
                global.priorityBookingEnabled(),
                global.priorityVipQuota(),
                global.priorityQuota(),
                global.priorityWindowHours(),
                global.notificationsEnabled(),
                global.emailNotificationsEnabled(),
                global.smsNotificationsEnabled(),
                global.bookingConfirmationNotifEnabled(),
                global.counterNotifEnabled(),
                global.invitationNotifEnabled(),
                global.cancellationNotifEnabled(),
                global.eventChangeNotifEnabled(),
                global.priorityNotifEnabled(),
                global.remindersEnabled(),
                global.reminderHoursBefore()
        );
    }

    public Map<Long, EffectiveBookingRules> getOverridesByEventId() {
        if (rulesRepository == null) {
            return Map.of();
        }
        return rulesRepository.findAllEventOverrides().stream()
                .filter(rule -> rule.getEvent() != null && rule.getEvent().getId() != null)
                .collect(Collectors.toMap(
                        rule -> rule.getEvent().getId(),
                        rule -> fromEntity(rule.getEvent().getId(), true, rule)
                ));
    }

    @Transactional
    public EffectiveBookingRules updateGlobalRules(RuleUpdate update) {
        validateBaseUpdate(update);
        if (update.priorityVipQuota() > 100 || update.priorityQuota() > 100
                || update.priorityVipQuota() + update.priorityQuota() > 100) {
            throw new IllegalArgumentException(
                    "La somme des pourcentages globaux VIP et Prioritaire ne peut pas dépasser 100 %.");
        }
        validateGlobalPriorityAgainstEvents(update);

        BookingRules global = rulesRepository.findGlobal();
        boolean isNew = global == null;
        if (isNew) {
            global = BookingRules.defaultGlobal();
        }
        applyUpdate(global, update);
        if (isNew) {
            rulesRepository.save(global);
        } else {
            rulesRepository.update(global);
        }
        return fromEntity(null, false, global);
    }

    /**
     * Garantit que les invitations sont automatiquement activées pour tout nouvel événement créé,
     * même si la ligne globale héritée d'une base existante a {@code invitations_enabled = false}.
     * Ne modifie jamais les règles des événements existants.
     */
    @Transactional
    public void initializeDefaultRulesForNewEvent(Event event) {
        if (event == null || event.getId() == null || rulesRepository == null) {
            return;
        }
        if (rulesRepository.findByEventId(event.getId()) != null) {
            return;
        }
        EffectiveBookingRules global = getGlobalRules();
        if (global.invitationsEnabled()) {
            return;
        }
        BookingRules override = BookingRules.forEvent(event);
        int validHours = global.invitationValidityHours() >= 1 ? global.invitationValidityHours() : DEFAULT_INVITATION_VALIDITY_HOURS;
        int maxUses = global.invitationMaxUses() >= 1 ? global.invitationMaxUses() : DEFAULT_INVITATION_MAX_USES;
        applyUpdate(override, new RuleUpdate(
                global.reservationsEnabled(),
                global.maxTicketsPerReservation(),
                global.reservationCutoffHours(),
                global.cancellationsEnabled(),
                global.cancellationCutoffHours(),
                global.cancellationMode(),
                global.cancellationReasonRequired(),
                global.invitationCancellationsEnabled(),
                global.refundPolicy(),
                global.refundRatePercent(),
                global.counterDistributionEnabled(),
                global.counterMaxTicketsPerOperation(),
                true,
                validHours,
                maxUses,
                global.priorityBookingEnabled(),
                computeSeatsFromPercent(event.getCapacite(), global.priorityVipQuota()),
                computeSeatsFromPercent(event.getCapacite(), global.priorityQuota()),
                global.priorityWindowHours(),
                global.notificationsEnabled(),
                global.emailNotificationsEnabled(),
                global.smsNotificationsEnabled(),
                global.bookingConfirmationNotifEnabled(),
                global.counterNotifEnabled(),
                global.invitationNotifEnabled(),
                global.cancellationNotifEnabled(),
                global.eventChangeNotifEnabled(),
                global.priorityNotifEnabled(),
                global.remindersEnabled(),
                global.reminderHoursBefore()
        ));
        rulesRepository.save(override);
    }

    @Transactional
    public EffectiveBookingRules saveEventRules(Long eventId, RuleUpdate update) {
        if (eventId == null) {
            throw new IllegalArgumentException("L'identifiant de l'événement est obligatoire.");
        }
        validateBaseUpdate(update);
        Event event = eventRepository.findById(eventId);
        if (event == null) {
            throw new IllegalArgumentException("Événement introuvable avec l'identifiant : " + eventId);
        }
        if (update.priorityBookingEnabled()) {
            event = eventRepository.findByIdWithLock(eventId);
        }
        validateEventQuotaUpdate(event, update.priorityBookingEnabled(), update.priorityVipQuota(), update.priorityQuota());

        BookingRules override = rulesRepository.findByEventId(eventId);
        boolean isNew = override == null;
        if (isNew) {
            override = BookingRules.forEvent(event);
        }
        applyUpdate(override, update);
        if (isNew) {
            rulesRepository.save(override);
        } else {
            rulesRepository.update(override);
        }
        return fromEntity(eventId, true, override);
    }

    @Transactional
    public boolean resetEventRules(Long eventId) {
        if (eventId == null) {
            throw new IllegalArgumentException("L'identifiant de l'événement est obligatoire.");
        }
        Event event = eventRepository != null ? eventRepository.findById(eventId) : null;
        if (event != null) {
            EffectiveBookingRules global = getGlobalRules();
            int vipSeats = computeSeatsFromPercent(event.getCapacite(), global.priorityVipQuota());
            int priSeats = computeSeatsFromPercent(event.getCapacite(), global.priorityQuota());
            validateEventQuotaUpdate(event, global.priorityBookingEnabled(), vipSeats, priSeats);
        }
        return rulesRepository.deleteByEventId(eventId);
    }

    public void validateEventCapacityChange(Event event, int newCapacity) {
        if (event == null || event.getId() == null) {
            return;
        }
        EffectiveBookingRules rules = getEffectiveRules(event.getId());
        int vipSeats = rules.customized()
                ? rules.priorityVipQuota()
                : computeSeatsFromPercent(newCapacity, rules.priorityVipQuota());
        int priSeats = rules.customized()
                ? rules.priorityQuota()
                : computeSeatsFromPercent(newCapacity, rules.priorityQuota());

        if (vipSeats + priSeats > newCapacity) {
            throw new IllegalStateException(
                    "La capacité (" + newCapacity + ") est inférieure à la somme des quotas prioritaires configurés ("
                            + vipSeats + " VIP + " + priSeats + " Prioritaire).");
        }
        if (rules.priorityBookingEnabled() && reservationRepository != null) {
            QuotaUsageSummary usage = reservationRepository.sumQuotaAllocations(event.getId());
            if (vipSeats + priSeats + usage.publicUsed() > newCapacity) {
                throw new IllegalStateException(
                        "La capacité (" + newCapacity + ") est incompatible avec les quotas actifs et les "
                                + usage.publicUsed() + " place(s) publiques déjà confirmées.");
            }
        }
    }

    public BookingAvailability checkBookingAvailability(Event event, int accessiblePlaces, LocalDateTime now) {
        if (event == null) {
            return new BookingAvailability(false, "Cet événement est introuvable.", 0);
        }
        if (event.getStatut() != EventStatus.PUBLIE) {
            return new BookingAvailability(false, "Cet événement n’est pas ouvert aux réservations.", 0);
        }
        if (!event.getDateDebut().isAfter(now)) {
            return new BookingAvailability(false, "Les réservations sont closes pour cet événement.", 0);
        }
        EffectiveBookingRules rules = getEffectiveRules(event.getId());
        if (!rules.reservationsEnabled()) {
            return new BookingAvailability(false, "Les réservations sont temporairement désactivées pour cet événement.", 0);
        }
        if (isPastCutoff(event.getDateDebut(), rules.reservationCutoffHours(), now)) {
            return new BookingAvailability(false,
                    "Les réservations sont closes depuis le délai limite (" + rules.reservationCutoffHours() + " h avant le début).",
                    0);
        }
        if (accessiblePlaces <= 0) {
            return new BookingAvailability(false, "Cet événement est complet.", 0);
        }
        int maxAllowed = Math.min(rules.maxTicketsPerReservation(), accessiblePlaces);
        return new BookingAvailability(true, null, maxAllowed);
    }

    /**
     * Évalue l'ouverture et le plafond du canal guichet pour un événement.
     */
    public BookingAvailability checkCounterAvailability(Event event, int accessiblePlaces, LocalDateTime now) {
        if (event == null) {
            return new BookingAvailability(false, "Cet événement est introuvable.", 0);
        }
        if (event.getStatut() == EventStatus.ANNULE) {
            return new BookingAvailability(false, "Cet événement est annulé.", 0);
        }
        if (event.getStatut() == EventStatus.TERMINE) {
            return new BookingAvailability(false, "Cet événement est terminé.", 0);
        }
        if (event.getStatut() != EventStatus.PUBLIE) {
            return new BookingAvailability(false, "Cet événement n’est pas encore publié.", 0);
        }
        if (!event.getDateDebut().isAfter(now)) {
            return new BookingAvailability(false, "Cet événement a déjà commencé ou est passé.", 0);
        }
        EffectiveBookingRules rules = getEffectiveRules(event.getId());
        if (!rules.reservationsEnabled()) {
            return new BookingAvailability(false, "Les réservations sont désactivées pour cet événement.", 0);
        }
        if (!rules.counterDistributionEnabled()) {
            return new BookingAvailability(false, "La distribution au guichet est désactivée pour cet événement.", 0);
        }
        if (isPastCutoff(event.getDateDebut(), rules.reservationCutoffHours(), now)) {
            return new BookingAvailability(false,
                    "Le délai limite de réservation (" + rules.reservationCutoffHours() + " h avant le début) est dépassé.",
                    0);
        }
        if (accessiblePlaces <= 0) {
            return new BookingAvailability(false, "Cet événement est complet.", 0);
        }
        int maxAllowed = Math.min(rules.counterMaxTicketsPerOperation(), accessiblePlaces);
        return new BookingAvailability(true, null, maxAllowed);
    }

    /**
     * Évalue la possibilité de réserver via le canal invitation pour un événement donné.
     */
    public BookingAvailability checkInvitationAvailability(Event event, int accessiblePlaces, LocalDateTime now) {
        if (event == null) {
            return new BookingAvailability(false, "Cet événement est introuvable.", 0);
        }
        if (event.getStatut() == EventStatus.ANNULE) {
            return new BookingAvailability(false, "Cet événement a été annulé.", 0);
        }
        if (event.getStatut() == EventStatus.TERMINE) {
            return new BookingAvailability(false, "Cet événement est terminé.", 0);
        }
        if (event.getStatut() != EventStatus.PUBLIE) {
            return new BookingAvailability(false, "Cet événement n’est pas encore ouvert aux réservations.", 0);
        }
        if (!event.getDateDebut().isAfter(now)) {
            return new BookingAvailability(false, "Les réservations sont closes pour cet événement.", 0);
        }
        EffectiveBookingRules rules = getEffectiveRules(event.getId());
        if (!rules.reservationsEnabled()) {
            return new BookingAvailability(false, "Les réservations sont temporairement désactivées pour cet événement.", 0);
        }
        if (!rules.invitationsEnabled()) {
            return new BookingAvailability(false, "Les réservations par lien d’invitation sont actuellement désactivées pour cet événement.", 0);
        }
        if (isPastCutoff(event.getDateDebut(), rules.reservationCutoffHours(), now)) {
            return new BookingAvailability(false,
                    "Le délai limite de réservation (" + rules.reservationCutoffHours() + " h avant le début) est dépassé.",
                    0);
        }
        if (accessiblePlaces <= 0) {
            return new BookingAvailability(false, "Cet événement est complet.", 0);
        }
        int maxAllowed = Math.min(rules.maxTicketsPerReservation(), accessiblePlaces);
        return new BookingAvailability(true, null, maxAllowed);
    }

    public CancellationAvailability checkCancellationAvailability(Reservation reservation, LocalDateTime now) {
        if (reservation == null || reservation.getEvent() == null) {
            return new CancellationAvailability(false, "Réservation introuvable.");
        }
        if (reservation.getStatut() == ReservationStatus.ANNULEE) {
            return new CancellationAvailability(false, "Cette réservation est déjà annulée.");
        }
        if (reservation.getEvent().getStatut() == EventStatus.ANNULE) {
            return new CancellationAvailability(false, "Cet événement a été annulé.");
        }
        if (!reservation.getEvent().getDateDebut().isAfter(now)) {
            return new CancellationAvailability(false, "Impossible d’annuler une réservation pour un événement déjà passé.");
        }
        EffectiveBookingRules rules = getEffectiveRules(reservation.getEvent().getId());
        if (!rules.cancellationsEnabled()) {
            return new CancellationAvailability(false,
                    "Les annulations par les clients sont actuellement désactivées pour cet événement.");
        }
        if (reservation.getSource() == ReservationSource.INVITATION && !rules.invitationCancellationsEnabled()) {
            return new CancellationAvailability(false,
                    "Les annulations ne sont pas autorisées pour les réservations issues d’une invitation.");
        }
        if (isPastCutoff(reservation.getEvent().getDateDebut(), rules.cancellationCutoffHours(), now)) {
            return new CancellationAvailability(false,
                    "Le délai limite d’annulation (" + rules.cancellationCutoffHours() + " h avant le début) est dépassé.");
        }
        return new CancellationAvailability(true, null);
    }

    public static CancellationRefundPreview computeTheoreticalRefund(BigDecimal initialAmount, EffectiveBookingRules rules) {
        if (rules == null) {
            return computeTheoreticalRefund(initialAmount, RefundPolicy.NONE, 0);
        }
        return computeTheoreticalRefund(initialAmount, rules.refundPolicy(), rules.refundRatePercent());
    }

    public static CancellationRefundPreview computeTheoreticalRefund(BigDecimal initialAmount,
                                                                     RefundPolicy policy,
                                                                     int ratePercent) {
        BigDecimal total = initialAmount != null
                ? initialAmount.max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        RefundPolicy effectivePolicy = policy != null ? policy : RefundPolicy.NONE;

        if (total.signum() == 0) {
            return new CancellationRefundPreview(
                    total, 0,
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    RefundStatus.NOT_APPLICABLE
            );
        }

        int effectivePercent = switch (effectivePolicy) {
            case NONE -> 0;
            case FULL -> 100;
            case PARTIAL -> Math.max(0, Math.min(100, ratePercent));
        };

        BigDecimal refundable = effectivePercent == 0
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : (effectivePercent == 100
                        ? total
                        : total.multiply(BigDecimal.valueOf(effectivePercent))
                                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP));
        BigDecimal nonRefundable = total.subtract(refundable).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        RefundStatus status = refundable.signum() > 0 ? RefundStatus.PENDING : RefundStatus.NOT_REFUNDABLE;

        return new CancellationRefundPreview(total, effectivePercent, refundable, nonRefundable, status);
    }

    public static boolean isPastCutoff(LocalDateTime eventStart, int cutoffHours, LocalDateTime now) {
        if (cutoffHours <= 0) {
            return !eventStart.isAfter(now);
        }
        LocalDateTime deadline = eventStart.minusHours(cutoffHours);
        return !now.isBefore(deadline);
    }

    /**
     * Indique si le délai limite général de réservation empêche toute réservation après la libération des quotas.
     */
    public static boolean hasCutoffConflictWithRelease(EffectiveBookingRules rules) {
        return rules != null
                && rules.priorityBookingEnabled()
                && (rules.priorityVipQuota() > 0 || rules.priorityQuota() > 0)
                && rules.reservationCutoffHours() > 0
                && rules.priorityWindowHours() <= rules.reservationCutoffHours();
    }

    private void validateGlobalPriorityAgainstEvents(RuleUpdate update) {
        if (eventRepository == null || reservationRepository == null || !update.priorityBookingEnabled()) {
            return;
        }
        Map<Long, EffectiveBookingRules> overrides = getOverridesByEventId();
        List<Event> allEvents = eventRepository.findAll();
        for (Event ev : allEvents) {
            if (ev.getStatut() != EventStatus.PUBLIE && ev.getStatut() != EventStatus.BROUILLON) {
                continue;
            }
            if (overrides.containsKey(ev.getId())) {
                continue;
            }
            int vipSeats = computeSeatsFromPercent(ev.getCapacite(), update.priorityVipQuota());
            int priSeats = computeSeatsFromPercent(ev.getCapacite(), update.priorityQuota());
            QuotaUsageSummary usage = reservationRepository.sumQuotaAllocations(ev.getId());
            if (vipSeats < usage.vipUsed() || priSeats < usage.priorityUsed()
                    || vipSeats + priSeats + usage.publicUsed() > ev.getCapacite()) {
                throw new IllegalStateException(
                        "Les pourcentages de priorité globaux sont incompatibles avec les réservations existantes de l'événement « "
                                + ev.getTitre() + " » (" + usage.vipUsed() + " VIP, " + usage.priorityUsed()
                                + " Prioritaire, " + usage.publicUsed() + " publiques / " + ev.getCapacite() + " places).");
            }
        }
    }

    private void validateEventQuotaUpdate(Event event, boolean priorityEnabled, int vipSeats, int priSeats) {
        if (vipSeats + priSeats > event.getCapacite()) {
            throw new IllegalArgumentException(
                    "La somme des quotas (" + vipSeats + " VIP + " + priSeats
                            + " Prioritaire) dépasse la capacité totale de l'événement (" + event.getCapacite() + " places).");
        }
        if (priorityEnabled && reservationRepository != null) {
            QuotaUsageSummary usage = reservationRepository.sumQuotaAllocations(event.getId());
            if (vipSeats < usage.vipUsed()) {
                throw new IllegalStateException(
                        "Le quota VIP (" + vipSeats + ") ne peut pas être inférieur aux "
                                + usage.vipUsed() + " place(s) VIP déjà attribuée(s).");
            }
            if (priSeats < usage.priorityUsed()) {
                throw new IllegalStateException(
                        "Le quota Prioritaire (" + priSeats + ") ne peut pas être inférieur aux "
                                + usage.priorityUsed() + " place(s) prioritaire(s) déjà attribuée(s).");
            }
            if (vipSeats + priSeats + usage.publicUsed() > event.getCapacite()) {
                throw new IllegalStateException(
                        "Impossible d'activer ou d'augmenter ces quotas : " + usage.publicUsed()
                                + " place(s) publiques sont déjà confirmées sur une capacité de "
                                + event.getCapacite() + " places.");
            }
        }
    }

    private static void validateBaseUpdate(RuleUpdate update) {
        if (update == null) {
            throw new IllegalArgumentException("Les paramètres de règles sont obligatoires.");
        }
        if (update.maxTicketsPerReservation() < 1 || update.maxTicketsPerReservation() > MAX_TICKETS_UPPER_BOUND) {
            throw new IllegalArgumentException(
                    "Le nombre maximal de billets par réservation doit être compris entre 1 et " + MAX_TICKETS_UPPER_BOUND + ".");
        }
        if (update.reservationCutoffHours() < 0 || update.reservationCutoffHours() > MAX_CUTOFF_HOURS) {
            throw new IllegalArgumentException(
                    "Le délai limite de réservation doit être compris entre 0 et " + MAX_CUTOFF_HOURS + " heures.");
        }
        if (update.cancellationCutoffHours() < 0 || update.cancellationCutoffHours() > MAX_CUTOFF_HOURS) {
            throw new IllegalArgumentException(
                    "Le délai limite d'annulation doit être compris entre 0 et " + MAX_CUTOFF_HOURS + " heures.");
        }
        if (update.counterMaxTicketsPerOperation() < 1 || update.counterMaxTicketsPerOperation() > MAX_TICKETS_UPPER_BOUND) {
            throw new IllegalArgumentException(
                    "Le nombre maximal de billets au guichet doit être compris entre 1 et " + MAX_TICKETS_UPPER_BOUND + ".");
        }
        if (update.invitationValidityHours() < 1 || update.invitationValidityHours() > MAX_CUTOFF_HOURS) {
            throw new IllegalArgumentException(
                    "La durée maximale de validité d'une invitation doit être comprise entre 1 et " + MAX_CUTOFF_HOURS + " heures.");
        }
        if (update.invitationMaxUses() < 1 || update.invitationMaxUses() > MAX_INVITATION_USES_UPPER_BOUND) {
            throw new IllegalArgumentException(
                    "Le nombre maximal d'utilisations par invitation doit être compris entre 1 et " + MAX_INVITATION_USES_UPPER_BOUND + ".");
        }
        if (update.priorityVipQuota() < 0 || update.priorityQuota() < 0) {
            throw new IllegalArgumentException("Les quotas prioritaires VIP et Prioritaire ne peuvent pas être négatifs.");
        }
        if (update.priorityWindowHours() < 0 || update.priorityWindowHours() > MAX_CUTOFF_HOURS) {
            throw new IllegalArgumentException(
                    "Le délai de libération des quotas doit être compris entre 0 et " + MAX_CUTOFF_HOURS + " heures.");
        }
        if (update.refundRatePercent() < 0 || update.refundRatePercent() > 100) {
            throw new IllegalArgumentException("Le taux de remboursement théorique doit être compris entre 0 et 100 %.");
        }
        if (update.refundPolicy() == RefundPolicy.PARTIAL
                && (update.refundRatePercent() < 1 || update.refundRatePercent() > 99)) {
            throw new IllegalArgumentException(
                    "Pour un remboursement partiel, le taux doit être compris entre 1 et 99 %.");
        }
        if (update.reminderHoursBefore() < 0 || update.reminderHoursBefore() > MAX_CUTOFF_HOURS) {
            throw new IllegalArgumentException(
                    "Le délai de rappel avant événement doit être compris entre 0 et " + MAX_CUTOFF_HOURS + " heures.");
        }
    }

    private static void applyUpdate(BookingRules target, RuleUpdate update) {
        target.setReservationsEnabled(update.reservationsEnabled());
        target.setMaxTicketsPerReservation(update.maxTicketsPerReservation());
        target.setReservationCutoffHours(update.reservationCutoffHours());
        target.setCancellationsEnabled(update.cancellationsEnabled());
        target.setCancellationCutoffHours(update.cancellationCutoffHours());
        target.setCancellationMode(update.cancellationMode() != null ? update.cancellationMode() : CancellationMode.AUTOMATIC);
        target.setCancellationReasonRequired(update.cancellationReasonRequired());
        target.setInvitationCancellationsEnabled(update.invitationCancellationsEnabled());
        RefundPolicy policy = update.refundPolicy() != null ? update.refundPolicy() : RefundPolicy.NONE;
        int rate = switch (policy) {
            case NONE -> 0;
            case FULL -> 100;
            case PARTIAL -> update.refundRatePercent();
        };
        target.setRefundPolicy(policy);
        target.setRefundRatePercent(rate);
        target.setCounterDistributionEnabled(update.counterDistributionEnabled());
        target.setCounterMaxTicketsPerOperation(update.counterMaxTicketsPerOperation());
        target.setInvitationsEnabled(update.invitationsEnabled());
        target.setInvitationValidityHours(update.invitationValidityHours());
        target.setInvitationMaxUses(update.invitationMaxUses());
        target.setPriorityBookingEnabled(update.priorityBookingEnabled());
        target.setPriorityVipQuota(update.priorityVipQuota());
        target.setPriorityQuota(update.priorityQuota());
        target.setPriorityWindowHours(update.priorityWindowHours());
        target.setNotificationsEnabled(update.notificationsEnabled());
        target.setEmailNotificationsEnabled(update.emailNotificationsEnabled());
        target.setSmsNotificationsEnabled(update.smsNotificationsEnabled());
        target.setBookingConfirmationNotifEnabled(update.bookingConfirmationNotifEnabled());
        target.setCounterNotifEnabled(update.counterNotifEnabled());
        target.setInvitationNotifEnabled(update.invitationNotifEnabled());
        target.setCancellationNotifEnabled(update.cancellationNotifEnabled());
        target.setEventChangeNotifEnabled(update.eventChangeNotifEnabled());
        target.setPriorityNotifEnabled(update.priorityNotifEnabled());
        target.setRemindersEnabled(update.remindersEnabled());
        target.setReminderHoursBefore(update.reminderHoursBefore());
        target.setUpdatedAt(LocalDateTime.now());
    }

    private static EffectiveBookingRules fromEntity(Long eventId, boolean customized, BookingRules entity) {
        return new EffectiveBookingRules(
                eventId,
                customized,
                entity.isReservationsEnabled(),
                entity.getMaxTicketsPerReservation(),
                entity.getReservationCutoffHours(),
                entity.isCancellationsEnabled(),
                entity.getCancellationCutoffHours(),
                entity.getCancellationMode(),
                entity.isCancellationReasonRequired(),
                entity.isInvitationCancellationsEnabled(),
                entity.getRefundPolicy(),
                entity.getRefundRatePercent(),
                entity.isCounterDistributionEnabled(),
                entity.getCounterMaxTicketsPerOperation(),
                entity.isInvitationsEnabled(),
                entity.getInvitationValidityHours(),
                entity.getInvitationMaxUses(),
                entity.isPriorityBookingEnabled(),
                entity.getPriorityVipQuota(),
                entity.getPriorityQuota(),
                entity.getPriorityWindowHours(),
                entity.isNotificationsEnabled(),
                entity.isEmailNotificationsEnabled(),
                entity.isSmsNotificationsEnabled(),
                entity.isBookingConfirmationNotifEnabled(),
                entity.isCounterNotifEnabled(),
                entity.isInvitationNotifEnabled(),
                entity.isCancellationNotifEnabled(),
                entity.isEventChangeNotifEnabled(),
                entity.isPriorityNotifEnabled(),
                entity.isRemindersEnabled(),
                entity.getReminderHoursBefore()
        );
    }

    public record RuleUpdate(
            boolean reservationsEnabled,
            int maxTicketsPerReservation,
            int reservationCutoffHours,
            boolean cancellationsEnabled,
            int cancellationCutoffHours,
            CancellationMode cancellationMode,
            boolean cancellationReasonRequired,
            boolean invitationCancellationsEnabled,
            RefundPolicy refundPolicy,
            int refundRatePercent,
            boolean counterDistributionEnabled,
            int counterMaxTicketsPerOperation,
            boolean invitationsEnabled,
            int invitationValidityHours,
            int invitationMaxUses,
            boolean priorityBookingEnabled,
            int priorityVipQuota,
            int priorityQuota,
            int priorityWindowHours,
            boolean notificationsEnabled,
            boolean emailNotificationsEnabled,
            boolean smsNotificationsEnabled,
            boolean bookingConfirmationNotifEnabled,
            boolean counterNotifEnabled,
            boolean invitationNotifEnabled,
            boolean cancellationNotifEnabled,
            boolean eventChangeNotifEnabled,
            boolean priorityNotifEnabled,
            boolean remindersEnabled,
            int reminderHoursBefore
    ) {
        public RuleUpdate(boolean reservationsEnabled,
                          int maxTicketsPerReservation,
                          int reservationCutoffHours,
                          boolean cancellationsEnabled,
                          int cancellationCutoffHours,
                          CancellationMode cancellationMode,
                          boolean cancellationReasonRequired,
                          boolean invitationCancellationsEnabled,
                          RefundPolicy refundPolicy,
                          int refundRatePercent,
                          boolean counterDistributionEnabled,
                          int counterMaxTicketsPerOperation,
                          boolean invitationsEnabled,
                          int invitationValidityHours,
                          int invitationMaxUses,
                          boolean priorityBookingEnabled,
                          int priorityVipQuota,
                          int priorityQuota,
                          int priorityWindowHours) {
            this(reservationsEnabled, maxTicketsPerReservation, reservationCutoffHours,
                    cancellationsEnabled, cancellationCutoffHours,
                    cancellationMode, cancellationReasonRequired, invitationCancellationsEnabled,
                    refundPolicy, refundRatePercent,
                    counterDistributionEnabled, counterMaxTicketsPerOperation,
                    invitationsEnabled, invitationValidityHours, invitationMaxUses,
                    priorityBookingEnabled, priorityVipQuota, priorityQuota, priorityWindowHours,
                    true, false, false, true, true, true, true, true, false, false, DEFAULT_PRIORITY_WINDOW_HOURS);
        }

        public RuleUpdate(boolean reservationsEnabled,
                          int maxTicketsPerReservation,
                          int reservationCutoffHours,
                          boolean cancellationsEnabled,
                          int cancellationCutoffHours) {
            this(reservationsEnabled, maxTicketsPerReservation, reservationCutoffHours,
                    cancellationsEnabled, cancellationCutoffHours,
                    CancellationMode.AUTOMATIC, false, true, RefundPolicy.NONE, 0,
                    false, DEFAULT_MAX_TICKETS,
                    true, DEFAULT_INVITATION_VALIDITY_HOURS, DEFAULT_INVITATION_MAX_USES,
                    false, 0, 0, DEFAULT_PRIORITY_WINDOW_HOURS,
                    true, false, false, true, true, true, true, true, false, false, DEFAULT_PRIORITY_WINDOW_HOURS);
        }

        public RuleUpdate(boolean reservationsEnabled,
                          int maxTicketsPerReservation,
                          int reservationCutoffHours,
                          boolean cancellationsEnabled,
                          int cancellationCutoffHours,
                          boolean counterDistributionEnabled,
                          int counterMaxTicketsPerOperation) {
            this(reservationsEnabled, maxTicketsPerReservation, reservationCutoffHours,
                    cancellationsEnabled, cancellationCutoffHours,
                    CancellationMode.AUTOMATIC, false, true, RefundPolicy.NONE, 0,
                    counterDistributionEnabled, counterMaxTicketsPerOperation,
                    false, DEFAULT_INVITATION_VALIDITY_HOURS, DEFAULT_INVITATION_MAX_USES,
                    false, 0, 0, DEFAULT_PRIORITY_WINDOW_HOURS,
                    true, false, false, true, true, true, true, true, false, false, DEFAULT_PRIORITY_WINDOW_HOURS);
        }

        public RuleUpdate(boolean reservationsEnabled,
                          int maxTicketsPerReservation,
                          int reservationCutoffHours,
                          boolean cancellationsEnabled,
                          int cancellationCutoffHours,
                          boolean counterDistributionEnabled,
                          int counterMaxTicketsPerOperation,
                          boolean invitationsEnabled,
                          int invitationValidityHours,
                          int invitationMaxUses) {
            this(reservationsEnabled, maxTicketsPerReservation, reservationCutoffHours,
                    cancellationsEnabled, cancellationCutoffHours,
                    CancellationMode.AUTOMATIC, false, true, RefundPolicy.NONE, 0,
                    counterDistributionEnabled, counterMaxTicketsPerOperation,
                    invitationsEnabled, invitationValidityHours, invitationMaxUses,
                    false, 0, 0, DEFAULT_PRIORITY_WINDOW_HOURS,
                    true, false, false, true, true, true, true, true, false, false, DEFAULT_PRIORITY_WINDOW_HOURS);
        }

        public RuleUpdate(boolean reservationsEnabled,
                          int maxTicketsPerReservation,
                          int reservationCutoffHours,
                          boolean cancellationsEnabled,
                          int cancellationCutoffHours,
                          boolean counterDistributionEnabled,
                          int counterMaxTicketsPerOperation,
                          boolean invitationsEnabled,
                          int invitationValidityHours,
                          int invitationMaxUses,
                          boolean priorityBookingEnabled,
                          int priorityVipQuota,
                          int priorityQuota,
                          int priorityWindowHours) {
            this(reservationsEnabled, maxTicketsPerReservation, reservationCutoffHours,
                    cancellationsEnabled, cancellationCutoffHours,
                    CancellationMode.AUTOMATIC, false, true, RefundPolicy.NONE, 0,
                    counterDistributionEnabled, counterMaxTicketsPerOperation,
                    invitationsEnabled, invitationValidityHours, invitationMaxUses,
                    priorityBookingEnabled, priorityVipQuota, priorityQuota, priorityWindowHours,
                    true, false, false, true, true, true, true, true, false, false, DEFAULT_PRIORITY_WINDOW_HOURS);
        }
    }

    public record EffectiveBookingRules(
            Long eventId,
            boolean customized,
            boolean reservationsEnabled,
            int maxTicketsPerReservation,
            int reservationCutoffHours,
            boolean cancellationsEnabled,
            int cancellationCutoffHours,
            CancellationMode cancellationMode,
            boolean cancellationReasonRequired,
            boolean invitationCancellationsEnabled,
            RefundPolicy refundPolicy,
            int refundRatePercent,
            boolean counterDistributionEnabled,
            int counterMaxTicketsPerOperation,
            boolean invitationsEnabled,
            int invitationValidityHours,
            int invitationMaxUses,
            boolean priorityBookingEnabled,
            int priorityVipQuota,
            int priorityQuota,
            int priorityWindowHours,
            boolean notificationsEnabled,
            boolean emailNotificationsEnabled,
            boolean smsNotificationsEnabled,
            boolean bookingConfirmationNotifEnabled,
            boolean counterNotifEnabled,
            boolean invitationNotifEnabled,
            boolean cancellationNotifEnabled,
            boolean eventChangeNotifEnabled,
            boolean priorityNotifEnabled,
            boolean remindersEnabled,
            int reminderHoursBefore
    ) {
        public EffectiveBookingRules(Long eventId,
                                     boolean customized,
                                     boolean reservationsEnabled,
                                     int maxTicketsPerReservation,
                                     int reservationCutoffHours,
                                     boolean cancellationsEnabled,
                                     int cancellationCutoffHours,
                                     boolean counterDistributionEnabled,
                                     int counterMaxTicketsPerOperation,
                                     boolean invitationsEnabled,
                                     int invitationValidityHours,
                                     int invitationMaxUses,
                                     boolean priorityBookingEnabled,
                                     int priorityVipQuota,
                                     int priorityQuota,
                                     int priorityWindowHours) {
            this(eventId, customized, reservationsEnabled, maxTicketsPerReservation, reservationCutoffHours,
                    cancellationsEnabled, cancellationCutoffHours,
                    CancellationMode.AUTOMATIC, false, true, RefundPolicy.NONE, 0,
                    counterDistributionEnabled, counterMaxTicketsPerOperation,
                    invitationsEnabled, invitationValidityHours, invitationMaxUses,
                    priorityBookingEnabled, priorityVipQuota, priorityQuota, priorityWindowHours,
                    true, false, false, true, true, true, true, true, false, false, DEFAULT_PRIORITY_WINDOW_HOURS);
        }

        public EffectiveBookingRules(Long eventId,
                                     boolean customized,
                                     boolean reservationsEnabled,
                                     int maxTicketsPerReservation,
                                     int reservationCutoffHours,
                                     boolean cancellationsEnabled,
                                     int cancellationCutoffHours,
                                     CancellationMode cancellationMode,
                                     boolean cancellationReasonRequired,
                                     boolean invitationCancellationsEnabled,
                                     RefundPolicy refundPolicy,
                                     int refundRatePercent,
                                     boolean counterDistributionEnabled,
                                     int counterMaxTicketsPerOperation,
                                     boolean invitationsEnabled,
                                     int invitationValidityHours,
                                     int invitationMaxUses,
                                     boolean priorityBookingEnabled,
                                     int priorityVipQuota,
                                     int priorityQuota,
                                     int priorityWindowHours) {
            this(eventId, customized, reservationsEnabled, maxTicketsPerReservation, reservationCutoffHours,
                    cancellationsEnabled, cancellationCutoffHours,
                    cancellationMode, cancellationReasonRequired, invitationCancellationsEnabled,
                    refundPolicy, refundRatePercent,
                    counterDistributionEnabled, counterMaxTicketsPerOperation,
                    invitationsEnabled, invitationValidityHours, invitationMaxUses,
                    priorityBookingEnabled, priorityVipQuota, priorityQuota, priorityWindowHours,
                    true, false, false, true, true, true, true, true, false, false, DEFAULT_PRIORITY_WINDOW_HOURS);
        }

        public Long getEventId() { return eventId; }
        public boolean isCustomized() { return customized; }
        public boolean isReservationsEnabled() { return reservationsEnabled; }
        public int getMaxTicketsPerReservation() { return maxTicketsPerReservation; }
        public int getReservationCutoffHours() { return reservationCutoffHours; }
        public boolean isCancellationsEnabled() { return cancellationsEnabled; }
        public int getCancellationCutoffHours() { return cancellationCutoffHours; }
        public CancellationMode getCancellationMode() { return cancellationMode; }
        public boolean isCancellationReasonRequired() { return cancellationReasonRequired; }
        public boolean isInvitationCancellationsEnabled() { return invitationCancellationsEnabled; }
        public RefundPolicy getRefundPolicy() { return refundPolicy; }
        public int getRefundRatePercent() { return refundRatePercent; }
        public boolean isCounterDistributionEnabled() { return counterDistributionEnabled; }
        public int getCounterMaxTicketsPerOperation() { return counterMaxTicketsPerOperation; }
        public boolean isInvitationsEnabled() { return invitationsEnabled; }
        public int getInvitationValidityHours() { return invitationValidityHours; }
        public int getInvitationMaxUses() { return invitationMaxUses; }
        public boolean isPriorityBookingEnabled() { return priorityBookingEnabled; }
        public int getPriorityVipQuota() { return priorityVipQuota; }
        public int getPriorityQuota() { return priorityQuota; }
        public int getPriorityWindowHours() { return priorityWindowHours; }
        public boolean isNotificationsEnabled() { return notificationsEnabled; }
        public boolean isEmailNotificationsEnabled() { return emailNotificationsEnabled; }
        public boolean isSmsNotificationsEnabled() { return smsNotificationsEnabled; }
        public boolean isBookingConfirmationNotifEnabled() { return bookingConfirmationNotifEnabled; }
        public boolean isCounterNotifEnabled() { return counterNotifEnabled; }
        public boolean isInvitationNotifEnabled() { return invitationNotifEnabled; }
        public boolean isCancellationNotifEnabled() { return cancellationNotifEnabled; }
        public boolean isEventChangeNotifEnabled() { return eventChangeNotifEnabled; }
        public boolean isPriorityNotifEnabled() { return priorityNotifEnabled; }
        public boolean isRemindersEnabled() { return remindersEnabled; }
        public int getReminderHoursBefore() { return reminderHoursBefore; }
    }

    public record BookingAvailability(boolean allowed, String reason, int maxAllowedPerOrder) {
    }

    public record CancellationAvailability(boolean allowed, String reason) {
    }

    public record CancellationRefundPreview(
            BigDecimal initialAmount,
            int appliedPercent,
            BigDecimal refundableAmount,
            BigDecimal nonRefundableAmount,
            RefundStatus defaultStatus
    ) {
        public BigDecimal getInitialAmount() { return initialAmount; }
        public int getAppliedPercent() { return appliedPercent; }
        public BigDecimal getRefundableAmount() { return refundableAmount; }
        public BigDecimal getNonRefundableAmount() { return nonRefundableAmount; }
        public RefundStatus getDefaultStatus() { return defaultStatus; }
    }
}
