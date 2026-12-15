package com.eventbooking.model;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Attribution administrative d'un niveau de priorité à un client,
 * de portée globale (event = null) ou spécifique à un événement.
 */
@Entity
@Table(name = "priority_assignments", indexes = {
    @Index(name = "idx_priority_user_event", columnList = "user_id, event_id"),
    @Index(name = "idx_priority_expires", columnList = "expires_at")
})
public class PriorityAssignment implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User client;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id")
    private Event event;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PriorityLevel level = PriorityLevel.STANDARD;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_by", nullable = false)
    private User assignedBy;

    @Column(name = "assigned_at", nullable = false)
    private LocalDateTime assignedAt = LocalDateTime.now();

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Column(length = 255)
    private String note;

    public PriorityAssignment() {
    }

    public PriorityAssignment(User client, Event event, PriorityLevel level, User assignedBy,
                              LocalDateTime assignedAt, LocalDateTime expiresAt, String note) {
        this.client = client;
        this.event = event;
        this.level = level != null ? level : PriorityLevel.STANDARD;
        this.assignedBy = assignedBy;
        this.assignedAt = assignedAt != null ? assignedAt : LocalDateTime.now();
        this.expiresAt = expiresAt;
        this.note = note;
    }

    public boolean isExpired(LocalDateTime now) {
        if (expiresAt == null) {
            return false;
        }
        LocalDateTime reference = now != null ? now : LocalDateTime.now();
        return !expiresAt.isAfter(reference);
    }

    public boolean isGlobal() {
        return event == null;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public User getClient() {
        return client;
    }

    public void setClient(User client) {
        this.client = client;
    }

    public Event getEvent() {
        return event;
    }

    public void setEvent(Event event) {
        this.event = event;
    }

    public PriorityLevel getLevel() {
        return level;
    }

    public void setLevel(PriorityLevel level) {
        this.level = level;
    }

    public User getAssignedBy() {
        return assignedBy;
    }

    public void setAssignedBy(User assignedBy) {
        this.assignedBy = assignedBy;
    }

    public LocalDateTime getAssignedAt() {
        return assignedAt;
    }

    public void setAssignedAt(LocalDateTime assignedAt) {
        this.assignedAt = assignedAt;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(LocalDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PriorityAssignment that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
