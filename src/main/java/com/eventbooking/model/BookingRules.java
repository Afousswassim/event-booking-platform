package com.eventbooking.model;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Configuration persistante des règles métier de réservation et d'annulation,
 * soit au niveau global (GLOBAL), soit en surcharge spécifique pour un événement.
 * Contient également les points d'extension prévus pour les phases ultérieures
 * (guichet, invitations, priorités, notifications).
 */
@Entity
@Table(name = "booking_rules")
public class BookingRules implements Serializable {

    private static final long serialVersionUID = 1L;
    public static final String GLOBAL_KEY = "GLOBAL";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "rule_key", nullable = false, unique = true, length = 64)
    private String ruleKey;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id", unique = true)
    private Event event;

    @Column(name = "reservations_enabled", nullable = false)
    private boolean reservationsEnabled = true;

    @Column(name = "max_tickets_per_reservation", nullable = false)
    private int maxTicketsPerReservation = 8;

    @Column(name = "reservation_cutoff_hours", nullable = false)
    private int reservationCutoffHours = 0;

    @Column(name = "cancellations_enabled", nullable = false)
    private boolean cancellationsEnabled = true;

    @Column(name = "cancellation_cutoff_hours", nullable = false)
    private int cancellationCutoffHours = 0;

    @Enumerated(EnumType.STRING)
    @Column(name = "cancellation_mode", nullable = false, length = 20)
    private CancellationMode cancellationMode = CancellationMode.AUTOMATIC;

    @Column(name = "cancellation_reason_required", nullable = false)
    private boolean cancellationReasonRequired = false;

    @Column(name = "invitation_cancellations_enabled", nullable = false)
    private boolean invitationCancellationsEnabled = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "refund_policy", nullable = false, length = 20)
    private RefundPolicy refundPolicy = RefundPolicy.NONE;

    @Column(name = "refund_rate_percent", nullable = false)
    private int refundRatePercent = 0;

    // Points d'extension préparés pour les phases ultérieures (non encore actifs en Phase 2)
    @Column(name = "counter_distribution_enabled", nullable = false)
    private boolean counterDistributionEnabled = false;

    @Column(name = "counter_max_tickets_per_operation", nullable = false)
    private int counterMaxTicketsPerOperation = 8;

    @Column(name = "invitations_enabled", nullable = false)
    private boolean invitationsEnabled = false;

    @Column(name = "invitation_validity_hours", nullable = false)
    private int invitationValidityHours = 48;

    @Column(name = "invitation_max_uses", nullable = false)
    private int invitationMaxUses = 1;

    @Column(name = "priority_booking_enabled", nullable = false)
    private boolean priorityBookingEnabled = false;

    @Column(name = "priority_vip_quota", nullable = false)
    private int priorityVipQuota = 0;

    @Column(name = "priority_quota", nullable = false)
    private int priorityQuota = 0;

    @Column(name = "priority_window_hours", nullable = false)
    private int priorityWindowHours = 24;

    @Column(name = "notifications_enabled", nullable = false)
    private boolean notificationsEnabled = true;

    @Column(name = "email_notifications_enabled", nullable = false)
    private boolean emailNotificationsEnabled = false;

    @Column(name = "sms_notifications_enabled", nullable = false)
    private boolean smsNotificationsEnabled = false;

    @Column(name = "booking_confirmation_notif_enabled", nullable = false)
    private boolean bookingConfirmationNotifEnabled = true;

    @Column(name = "counter_notif_enabled", nullable = false)
    private boolean counterNotifEnabled = true;

    @Column(name = "invitation_notif_enabled", nullable = false)
    private boolean invitationNotifEnabled = true;

    @Column(name = "cancellation_notif_enabled", nullable = false)
    private boolean cancellationNotifEnabled = true;

    @Column(name = "event_change_notif_enabled", nullable = false)
    private boolean eventChangeNotifEnabled = true;

    @Column(name = "priority_notif_enabled", nullable = false)
    private boolean priorityNotifEnabled = false;

    @Column(name = "reminders_enabled", nullable = false)
    private boolean remindersEnabled = false;

    @Column(name = "reminder_hours_before", nullable = false)
    private int reminderHoursBefore = 24;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    public BookingRules() {
    }

    public static BookingRules defaultGlobal() {
        BookingRules rules = new BookingRules();
        rules.setRuleKey(GLOBAL_KEY);
        rules.setEvent(null);
        return rules;
    }

    public static BookingRules forEvent(Event event) {
        if (event == null || event.getId() == null) {
            throw new IllegalArgumentException("Un événement valide est requis pour créer des règles spécifiques.");
        }
        BookingRules rules = new BookingRules();
        rules.setRuleKey("EVENT_" + event.getId());
        rules.setEvent(event);
        return rules;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getRuleKey() {
        return ruleKey;
    }

    public void setRuleKey(String ruleKey) {
        this.ruleKey = ruleKey;
    }

    public Event getEvent() {
        return event;
    }

    public void setEvent(Event event) {
        this.event = event;
    }

    public boolean isReservationsEnabled() {
        return reservationsEnabled;
    }

    public void setReservationsEnabled(boolean reservationsEnabled) {
        this.reservationsEnabled = reservationsEnabled;
    }

    public int getMaxTicketsPerReservation() {
        return maxTicketsPerReservation;
    }

    public void setMaxTicketsPerReservation(int maxTicketsPerReservation) {
        this.maxTicketsPerReservation = maxTicketsPerReservation;
    }

    public int getReservationCutoffHours() {
        return reservationCutoffHours;
    }

    public void setReservationCutoffHours(int reservationCutoffHours) {
        this.reservationCutoffHours = reservationCutoffHours;
    }

    public boolean isCancellationsEnabled() {
        return cancellationsEnabled;
    }

    public void setCancellationsEnabled(boolean cancellationsEnabled) {
        this.cancellationsEnabled = cancellationsEnabled;
    }

    public int getCancellationCutoffHours() {
        return cancellationCutoffHours;
    }

    public void setCancellationCutoffHours(int cancellationCutoffHours) {
        this.cancellationCutoffHours = cancellationCutoffHours;
    }

    public CancellationMode getCancellationMode() {
        return cancellationMode;
    }

    public void setCancellationMode(CancellationMode cancellationMode) {
        this.cancellationMode = cancellationMode != null ? cancellationMode : CancellationMode.AUTOMATIC;
    }

    public boolean isCancellationReasonRequired() {
        return cancellationReasonRequired;
    }

    public void setCancellationReasonRequired(boolean cancellationReasonRequired) {
        this.cancellationReasonRequired = cancellationReasonRequired;
    }

    public boolean isInvitationCancellationsEnabled() {
        return invitationCancellationsEnabled;
    }

    public void setInvitationCancellationsEnabled(boolean invitationCancellationsEnabled) {
        this.invitationCancellationsEnabled = invitationCancellationsEnabled;
    }

    public RefundPolicy getRefundPolicy() {
        return refundPolicy;
    }

    public void setRefundPolicy(RefundPolicy refundPolicy) {
        this.refundPolicy = refundPolicy != null ? refundPolicy : RefundPolicy.NONE;
    }

    public int getRefundRatePercent() {
        return refundRatePercent;
    }

    public void setRefundRatePercent(int refundRatePercent) {
        this.refundRatePercent = Math.max(0, Math.min(100, refundRatePercent));
    }

    public boolean isCounterDistributionEnabled() {
        return counterDistributionEnabled;
    }

    public void setCounterDistributionEnabled(boolean counterDistributionEnabled) {
        this.counterDistributionEnabled = counterDistributionEnabled;
    }

    public int getCounterMaxTicketsPerOperation() {
        return counterMaxTicketsPerOperation;
    }

    public void setCounterMaxTicketsPerOperation(int counterMaxTicketsPerOperation) {
        this.counterMaxTicketsPerOperation = counterMaxTicketsPerOperation;
    }

    public boolean isInvitationsEnabled() {
        return invitationsEnabled;
    }

    public void setInvitationsEnabled(boolean invitationsEnabled) {
        this.invitationsEnabled = invitationsEnabled;
    }

    public int getInvitationValidityHours() {
        return invitationValidityHours;
    }

    public void setInvitationValidityHours(int invitationValidityHours) {
        this.invitationValidityHours = invitationValidityHours;
    }

    public int getInvitationMaxUses() {
        return invitationMaxUses;
    }

    public void setInvitationMaxUses(int invitationMaxUses) {
        this.invitationMaxUses = invitationMaxUses;
    }

    public boolean isPriorityBookingEnabled() {
        return priorityBookingEnabled;
    }

    public void setPriorityBookingEnabled(boolean priorityBookingEnabled) {
        this.priorityBookingEnabled = priorityBookingEnabled;
    }

    public int getPriorityVipQuota() {
        return priorityVipQuota;
    }

    public void setPriorityVipQuota(int priorityVipQuota) {
        this.priorityVipQuota = priorityVipQuota;
    }

    public int getPriorityQuota() {
        return priorityQuota;
    }

    public void setPriorityQuota(int priorityQuota) {
        this.priorityQuota = priorityQuota;
    }

    public int getPriorityWindowHours() {
        return priorityWindowHours;
    }

    public void setPriorityWindowHours(int priorityWindowHours) {
        this.priorityWindowHours = priorityWindowHours;
    }

    public boolean isNotificationsEnabled() {
        return notificationsEnabled;
    }

    public void setNotificationsEnabled(boolean notificationsEnabled) {
        this.notificationsEnabled = notificationsEnabled;
    }

    public boolean isEmailNotificationsEnabled() {
        return emailNotificationsEnabled;
    }

    public void setEmailNotificationsEnabled(boolean emailNotificationsEnabled) {
        this.emailNotificationsEnabled = emailNotificationsEnabled;
    }

    public boolean isSmsNotificationsEnabled() {
        return smsNotificationsEnabled;
    }

    public void setSmsNotificationsEnabled(boolean smsNotificationsEnabled) {
        this.smsNotificationsEnabled = smsNotificationsEnabled;
    }

    public boolean isBookingConfirmationNotifEnabled() {
        return bookingConfirmationNotifEnabled;
    }

    public void setBookingConfirmationNotifEnabled(boolean bookingConfirmationNotifEnabled) {
        this.bookingConfirmationNotifEnabled = bookingConfirmationNotifEnabled;
    }

    public boolean isCounterNotifEnabled() {
        return counterNotifEnabled;
    }

    public void setCounterNotifEnabled(boolean counterNotifEnabled) {
        this.counterNotifEnabled = counterNotifEnabled;
    }

    public boolean isInvitationNotifEnabled() {
        return invitationNotifEnabled;
    }

    public void setInvitationNotifEnabled(boolean invitationNotifEnabled) {
        this.invitationNotifEnabled = invitationNotifEnabled;
    }

    public boolean isCancellationNotifEnabled() {
        return cancellationNotifEnabled;
    }

    public void setCancellationNotifEnabled(boolean cancellationNotifEnabled) {
        this.cancellationNotifEnabled = cancellationNotifEnabled;
    }

    public boolean isEventChangeNotifEnabled() {
        return eventChangeNotifEnabled;
    }

    public void setEventChangeNotifEnabled(boolean eventChangeNotifEnabled) {
        this.eventChangeNotifEnabled = eventChangeNotifEnabled;
    }

    public boolean isPriorityNotifEnabled() {
        return priorityNotifEnabled;
    }

    public void setPriorityNotifEnabled(boolean priorityNotifEnabled) {
        this.priorityNotifEnabled = priorityNotifEnabled;
    }

    public boolean isRemindersEnabled() {
        return remindersEnabled;
    }

    public void setRemindersEnabled(boolean remindersEnabled) {
        this.remindersEnabled = remindersEnabled;
    }

    public int getReminderHoursBefore() {
        return reminderHoursBefore;
    }

    public void setReminderHoursBefore(int reminderHoursBefore) {
        this.reminderHoursBefore = Math.max(0, reminderHoursBefore);
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof BookingRules that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
