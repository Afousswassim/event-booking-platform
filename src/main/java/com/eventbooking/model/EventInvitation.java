package com.eventbooking.model;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Lien d'invitation nominatif ou de groupe permettant d'accéder à la réservation
 * d'un événement via un jeton cryptographiquement aléatoire.
 */
@Entity
@Table(name = "invitations", indexes = {
    @Index(name = "idx_invitations_event", columnList = "event_id"),
    @Index(name = "idx_invitations_expires", columnList = "expires_at")
})
public class EventInvitation implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String token;

    @Column(nullable = false, length = 120)
    private String label;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by", nullable = false)
    private User createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "max_uses", nullable = false)
    private int maxUses = 1;

    @Column(name = "used_count", nullable = false)
    private int usedCount = 0;

    @Column(nullable = false)
    private boolean revoked = false;

    @Column(name = "revoked_at")
    private LocalDateTime revokedAt;

    public EventInvitation() {
    }

    public EventInvitation(String token, String label, Event event, User createdBy,
                           LocalDateTime expiresAt, int maxUses) {
        this.token = token;
        this.label = label;
        this.event = event;
        this.createdBy = createdBy;
        this.createdAt = LocalDateTime.now();
        this.expiresAt = expiresAt;
        this.maxUses = maxUses;
        this.usedCount = 0;
        this.revoked = false;
    }

    /**
     * Calcule dynamiquement l'état de l'invitation sans stockage redondant
     * afin d'éviter toute désynchronisation temporelle ou de compteur.
     */
    public InvitationStatus getComputedStatus(LocalDateTime now) {
        if (revoked) {
            return InvitationStatus.REVOQUEE;
        }
        if (usedCount >= maxUses) {
            return InvitationStatus.EPUISEE;
        }
        LocalDateTime reference = now != null ? now : LocalDateTime.now();
        if (expiresAt == null || !expiresAt.isAfter(reference)) {
            return InvitationStatus.EXPIREE;
        }
        return InvitationStatus.ACTIVE;
    }

    public int getRemainingUses() {
        return Math.max(0, maxUses - usedCount);
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public Event getEvent() {
        return event;
    }

    public void setEvent(Event event) {
        this.event = event;
    }

    public User getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(User createdBy) {
        this.createdBy = createdBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(LocalDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    public int getMaxUses() {
        return maxUses;
    }

    public void setMaxUses(int maxUses) {
        this.maxUses = maxUses;
    }

    public int getUsedCount() {
        return usedCount;
    }

    public void setUsedCount(int usedCount) {
        this.usedCount = usedCount;
    }

    public boolean isRevoked() {
        return revoked;
    }

    public void setRevoked(boolean revoked) {
        this.revoked = revoked;
    }

    public LocalDateTime getRevokedAt() {
        return revokedAt;
    }

    public void setRevokedAt(LocalDateTime revokedAt) {
        this.revokedAt = revokedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof EventInvitation that)) return false;
        return Objects.equals(id, that.id) && Objects.equals(token, that.token);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, token);
    }

    @Override
    public String toString() {
        return "EventInvitation{id=" + id + ", label='" + label + '\'' +
                ", usedCount=" + usedCount + "/" + maxUses + ", revoked=" + revoked + '}';
    }
}
