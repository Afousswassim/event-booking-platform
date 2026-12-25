package com.eventbooking.model;

import jakarta.persistence.*;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Demande ou décision d'annulation associée à une réservation, incluant
 * le mode de traitement et le suivi administratif du remboursement théorique.
 */
@Entity
@Table(name = "cancellation_requests",
        uniqueConstraints = {
            @UniqueConstraint(name = "uk_cancellation_active", columnNames = {"reservation_id", "active_lock"})
        },
        indexes = {
            @Index(name = "idx_cancel_req_reservation", columnList = "reservation_id"),
            @Index(name = "idx_cancel_req_event_status", columnList = "event_id, status"),
            @Index(name = "idx_cancel_req_status_created", columnList = "status, created_at"),
            @Index(name = "idx_cancel_req_refund_status", columnList = "refund_status")
        })
public class CancellationRequest implements Serializable {

    private static final long serialVersionUID = 1L;
    public static final String ACTIVE_LOCK_VALUE = "ACTIVE";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reservation_id", nullable = false)
    private Reservation reservation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "beneficiary_user_id")
    private User beneficiaryUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requested_by_user_id")
    private User requestedByUser;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private CancellationProcessingMode mode = CancellationProcessingMode.AUTOMATIC;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CancellationStatus status = CancellationStatus.PENDING;

    @Column(name = "active_lock", length = 20)
    private String activeLock = ACTIVE_LOCK_VALUE;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "client_reason", length = 500)
    private String clientReason;

    @Column(name = "admin_override", nullable = false)
    private boolean adminOverride = false;

    @Column(name = "override_reason", length = 500)
    private String overrideReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "processed_by_user_id")
    private User processedByUser;

    @Column(name = "processed_at")
    private LocalDateTime processedAt;

    @Column(name = "admin_comment", length = 500)
    private String adminComment;

    @Column(name = "initial_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal initialAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    @Column(name = "applied_refund_percent", nullable = false)
    private int appliedRefundPercent = 0;

    @Column(name = "refundable_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal refundableAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    @Column(name = "non_refundable_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal nonRefundableAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    @Enumerated(EnumType.STRING)
    @Column(name = "refund_status", nullable = false, length = 30)
    private RefundStatus refundStatus = RefundStatus.NOT_APPLICABLE;

    @Column(name = "refund_reference", length = 120)
    private String refundReference;

    @Column(name = "refund_note", length = 255)
    private String refundNote;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "refund_updated_by_user_id")
    private User refundUpdatedByUser;

    @Column(name = "refund_updated_at")
    private LocalDateTime refundUpdatedAt;

    public CancellationRequest() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Reservation getReservation() {
        return reservation;
    }

    public void setReservation(Reservation reservation) {
        this.reservation = reservation;
    }

    public Event getEvent() {
        return event;
    }

    public void setEvent(Event event) {
        this.event = event;
    }

    public User getBeneficiaryUser() {
        return beneficiaryUser;
    }

    public void setBeneficiaryUser(User beneficiaryUser) {
        this.beneficiaryUser = beneficiaryUser;
    }

    public User getRequestedByUser() {
        return requestedByUser;
    }

    public void setRequestedByUser(User requestedByUser) {
        this.requestedByUser = requestedByUser;
    }

    public CancellationProcessingMode getMode() {
        return mode;
    }

    public void setMode(CancellationProcessingMode mode) {
        this.mode = mode != null ? mode : CancellationProcessingMode.AUTOMATIC;
    }

    public CancellationStatus getStatus() {
        return status;
    }

    public void setStatus(CancellationStatus status) {
        this.status = status != null ? status : CancellationStatus.PENDING;
        this.activeLock = (this.status == CancellationStatus.PENDING) ? ACTIVE_LOCK_VALUE : null;
    }

    public String getActiveLock() {
        return activeLock;
    }

    public void setActiveLock(String activeLock) {
        this.activeLock = activeLock;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public String getClientReason() {
        return clientReason;
    }

    public void setClientReason(String clientReason) {
        this.clientReason = clientReason;
    }

    public boolean isAdminOverride() {
        return adminOverride;
    }

    public void setAdminOverride(boolean adminOverride) {
        this.adminOverride = adminOverride;
    }

    public String getOverrideReason() {
        return overrideReason;
    }

    public void setOverrideReason(String overrideReason) {
        this.overrideReason = overrideReason;
    }

    public User getProcessedByUser() {
        return processedByUser;
    }

    public void setProcessedByUser(User processedByUser) {
        this.processedByUser = processedByUser;
    }

    public LocalDateTime getProcessedAt() {
        return processedAt;
    }

    public void setProcessedAt(LocalDateTime processedAt) {
        this.processedAt = processedAt;
    }

    public String getAdminComment() {
        return adminComment;
    }

    public void setAdminComment(String adminComment) {
        this.adminComment = adminComment;
    }

    public BigDecimal getInitialAmount() {
        return initialAmount;
    }

    public void setInitialAmount(BigDecimal initialAmount) {
        this.initialAmount = scaleAmount(initialAmount);
    }

    public int getAppliedRefundPercent() {
        return appliedRefundPercent;
    }

    public void setAppliedRefundPercent(int appliedRefundPercent) {
        this.appliedRefundPercent = Math.max(0, Math.min(100, appliedRefundPercent));
    }

    public BigDecimal getRefundableAmount() {
        return refundableAmount;
    }

    public void setRefundableAmount(BigDecimal refundableAmount) {
        this.refundableAmount = scaleAmount(refundableAmount);
    }

    public BigDecimal getNonRefundableAmount() {
        return nonRefundableAmount;
    }

    public void setNonRefundableAmount(BigDecimal nonRefundableAmount) {
        this.nonRefundableAmount = scaleAmount(nonRefundableAmount);
    }

    public RefundStatus getRefundStatus() {
        return refundStatus;
    }

    public void setRefundStatus(RefundStatus refundStatus) {
        this.refundStatus = refundStatus != null ? refundStatus : RefundStatus.NOT_APPLICABLE;
    }

    public String getRefundReference() {
        return refundReference;
    }

    public void setRefundReference(String refundReference) {
        this.refundReference = refundReference;
    }

    public String getRefundNote() {
        return refundNote;
    }

    public void setRefundNote(String refundNote) {
        this.refundNote = refundNote;
    }

    public User getRefundUpdatedByUser() {
        return refundUpdatedByUser;
    }

    public void setRefundUpdatedByUser(User refundUpdatedByUser) {
        this.refundUpdatedByUser = refundUpdatedByUser;
    }

    public LocalDateTime getRefundUpdatedAt() {
        return refundUpdatedAt;
    }

    public void setRefundUpdatedAt(LocalDateTime refundUpdatedAt) {
        this.refundUpdatedAt = refundUpdatedAt;
    }

    public String getDisplayBeneficiaryName() {
        if (reservation != null) {
            return reservation.getDisplayBeneficiaryName();
        }
        return beneficiaryUser != null && beneficiaryUser.getNom() != null ? beneficiaryUser.getNom() : "";
    }

    public String getDisplayBeneficiaryEmail() {
        if (reservation != null) {
            return reservation.getDisplayBeneficiaryEmail();
        }
        return beneficiaryUser != null && beneficiaryUser.getEmail() != null ? beneficiaryUser.getEmail() : "";
    }

    private static BigDecimal scaleAmount(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return value.max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof CancellationRequest that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
