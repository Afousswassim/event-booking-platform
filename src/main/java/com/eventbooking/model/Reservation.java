package com.eventbooking.model;

import jakarta.persistence.*;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Entité représentant une réservation de places pour un événement par un utilisateur.
 */
@Entity
@Table(name = "reservations",
        uniqueConstraints = {
            @UniqueConstraint(name = "uk_reservations_invitation_user", columnNames = {"invitation_id", "user_id"})
        },
        indexes = {
            @Index(name = "idx_reservation_event_statut", columnList = "event_id, statut"),
            @Index(name = "idx_reservation_invitation", columnList = "invitation_id")
        })
public class Reservation implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "date_reservation", nullable = false)
    private LocalDateTime dateReservation = LocalDateTime.now();

    @Column(nullable = false)
    private int quantite;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReservationStatus statut = ReservationStatus.CONFIRMEE;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReservationSource source = ReservationSource.ONLINE;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "agent_id")
    private User agent;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invitation_id")
    private EventInvitation invitation;

    @Column(name = "beneficiary_name", length = 100)
    private String beneficiaryName;

    @Column(name = "beneficiary_email", length = 150)
    private String beneficiaryEmail;

    @Column(name = "beneficiary_phone", length = 30)
    private String beneficiaryPhone;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority_level", nullable = false, length = 20)
    private PriorityLevel priorityLevel = PriorityLevel.STANDARD;

    @Column(name = "priority_source", nullable = false, length = 20)
    private String prioritySource = "NONE";

    @Column(name = "allocated_vip_places", nullable = false)
    private int allocatedVipPlaces = 0;

    @Column(name = "allocated_priority_places", nullable = false)
    private int allocatedPriorityPlaces = 0;

    @Column(name = "allocated_public_places", nullable = false)
    private int allocatedPublicPlaces = 0;

    @Column(name = "unit_price", precision = 10, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "total_amount", precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancelled_by")
    private User cancelledBy;

    @Column(name = "cancellation_reason", length = 500)
    private String cancellationReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @OneToMany(mappedBy = "reservation", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<Ticket> tickets = new ArrayList<>();

    public Reservation() {
    }

    public Reservation(User user, Event event, int quantite) {
        this.user = user;
        this.event = event;
        this.quantite = quantite;
        this.dateReservation = LocalDateTime.now();
        this.statut = ReservationStatus.CONFIRMEE;
        this.source = ReservationSource.ONLINE;
        this.priorityLevel = PriorityLevel.STANDARD;
        this.prioritySource = "NONE";
        this.allocatedPublicPlaces = quantite;
        if (event != null && event.getPrix() != null) {
            this.unitPrice = event.getPrix().setScale(2, RoundingMode.HALF_UP);
            this.totalAmount = this.unitPrice.multiply(BigDecimal.valueOf(quantite)).setScale(2, RoundingMode.HALF_UP);
        }
        if (user != null) {
            this.beneficiaryName = user.getNom();
            this.beneficiaryEmail = user.getEmail();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public LocalDateTime getDateReservation() {
        return dateReservation;
    }

    public void setDateReservation(LocalDateTime dateReservation) {
        this.dateReservation = dateReservation;
    }

    public int getQuantite() {
        return quantite;
    }

    public void setQuantite(int quantite) {
        this.quantite = quantite;
    }

    public ReservationStatus getStatut() {
        return statut;
    }

    public void setStatut(ReservationStatus statut) {
        this.statut = statut;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public ReservationSource getSource() {
        return source;
    }

    public void setSource(ReservationSource source) {
        this.source = source;
    }

    public User getAgent() {
        return agent;
    }

    public void setAgent(User agent) {
        this.agent = agent;
    }

    public EventInvitation getInvitation() {
        return invitation;
    }

    public void setInvitation(EventInvitation invitation) {
        this.invitation = invitation;
    }

    public String getBeneficiaryName() {
        return beneficiaryName;
    }

    public void setBeneficiaryName(String beneficiaryName) {
        this.beneficiaryName = beneficiaryName;
    }

    public String getBeneficiaryEmail() {
        return beneficiaryEmail;
    }

    public void setBeneficiaryEmail(String beneficiaryEmail) {
        this.beneficiaryEmail = beneficiaryEmail;
    }

    public String getBeneficiaryPhone() {
        return beneficiaryPhone;
    }

    public void setBeneficiaryPhone(String beneficiaryPhone) {
        this.beneficiaryPhone = beneficiaryPhone;
    }

    public PriorityLevel getPriorityLevel() {
        return priorityLevel;
    }

    public void setPriorityLevel(PriorityLevel priorityLevel) {
        this.priorityLevel = priorityLevel != null ? priorityLevel : PriorityLevel.STANDARD;
    }

    public String getPrioritySource() {
        return prioritySource;
    }

    public void setPrioritySource(String prioritySource) {
        this.prioritySource = prioritySource != null ? prioritySource : "NONE";
    }

    public int getAllocatedVipPlaces() {
        return allocatedVipPlaces;
    }

    public void setAllocatedVipPlaces(int allocatedVipPlaces) {
        this.allocatedVipPlaces = Math.max(0, allocatedVipPlaces);
    }

    public int getAllocatedPriorityPlaces() {
        return allocatedPriorityPlaces;
    }

    public void setAllocatedPriorityPlaces(int allocatedPriorityPlaces) {
        this.allocatedPriorityPlaces = Math.max(0, allocatedPriorityPlaces);
    }

    public int getAllocatedPublicPlaces() {
        return allocatedPublicPlaces;
    }

    public void setAllocatedPublicPlaces(int allocatedPublicPlaces) {
        this.allocatedPublicPlaces = Math.max(0, allocatedPublicPlaces);
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(BigDecimal unitPrice) {
        this.unitPrice = unitPrice != null ? unitPrice.setScale(2, RoundingMode.HALF_UP) : null;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public void setTotalAmount(BigDecimal totalAmount) {
        this.totalAmount = totalAmount != null ? totalAmount.setScale(2, RoundingMode.HALF_UP) : null;
    }

    public BigDecimal resolveUnitPrice() {
        if (unitPrice != null) {
            return unitPrice.setScale(2, RoundingMode.HALF_UP);
        }
        if (event != null && event.getPrix() != null) {
            return event.getPrix().setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal resolveTotalAmount() {
        if (totalAmount != null) {
            return totalAmount.setScale(2, RoundingMode.HALF_UP);
        }
        return resolveUnitPrice().multiply(BigDecimal.valueOf(quantite)).setScale(2, RoundingMode.HALF_UP);
    }

    public LocalDateTime getCancelledAt() {
        return cancelledAt;
    }

    public void setCancelledAt(LocalDateTime cancelledAt) {
        this.cancelledAt = cancelledAt;
    }

    public User getCancelledBy() {
        return cancelledBy;
    }

    public void setCancelledBy(User cancelledBy) {
        this.cancelledBy = cancelledBy;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public void setCancellationReason(String cancellationReason) {
        this.cancellationReason = cancellationReason;
    }

    public String getDisplayBeneficiaryName() {
        if (user != null && user.getNom() != null && !user.getNom().isBlank()) {
            return user.getNom();
        }
        return beneficiaryName != null ? beneficiaryName : "";
    }

    public String getDisplayBeneficiaryEmail() {
        if (user != null && user.getEmail() != null && !user.getEmail().isBlank()) {
            return user.getEmail();
        }
        return beneficiaryEmail != null ? beneficiaryEmail : "";
    }

    public Event getEvent() {
        return event;
    }

    public void setEvent(Event event) {
        this.event = event;
    }

    public List<Ticket> getTickets() {
        return tickets;
    }

    public void setTickets(List<Ticket> tickets) {
        this.tickets = tickets;
    }

    public void addTicket(Ticket ticket) {
        tickets.add(ticket);
        ticket.setReservation(this);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Reservation that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return "Reservation{" +
                "id=" + id +
                ", dateReservation=" + dateReservation +
                ", quantite=" + quantite +
                ", statut=" + statut +
                '}';
    }
}
