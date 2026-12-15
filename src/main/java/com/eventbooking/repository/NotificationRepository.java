package com.eventbooking.repository;

import com.eventbooking.model.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import jakarta.transaction.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Repository JPA pour la file transactionnelle Outbox des notifications,
 * les paramètres techniques et la consultation sécurisée (admin et client).
 */
@ApplicationScoped
public class NotificationRepository {

    @PersistenceContext(unitName = "eventBookingPU")
    private EntityManager em;

    public NotificationSettings findSettings() {
        return em.createQuery(
                "SELECT s FROM NotificationSettings s WHERE s.settingKey = :key",
                NotificationSettings.class)
                .setParameter("key", NotificationSettings.GLOBAL_KEY)
                .getSingleResultOrNull();
    }

    @Transactional
    public NotificationSettings saveOrUpdateSettings(NotificationSettings settings) {
        if (settings.getId() == null) {
            em.persist(settings);
            return settings;
        }
        return em.merge(settings);
    }

    public Notification findById(Long id) {
        if (id == null) return null;
        return em.find(Notification.class, id);
    }

    public Notification findByIdWithLock(Long id) {
        if (id == null) return null;
        return em.find(Notification.class, id, LockModeType.PESSIMISTIC_WRITE);
    }

    public Notification findByIdWithDetails(Long id) {
        if (id == null) return null;
        return em.createQuery("SELECT n FROM Notification n WHERE n.id = :id", Notification.class)
                .setParameter("id", id)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getSingleResultOrNull();
    }

    public Notification findByIdForUser(Long id, long userId) {
        if (id == null) return null;
        return em.createQuery(
                "SELECT n FROM Notification n WHERE n.id = :id AND n.user.id = :userId",
                Notification.class)
                .setParameter("id", id)
                .setParameter("userId", userId)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .getSingleResultOrNull();
    }

    public boolean existsByIdempotencyKey(String key) {
        if (key == null || key.isBlank()) return false;
        Long count = em.createQuery(
                "SELECT COUNT(n) FROM Notification n WHERE n.idempotencyKey = :key",
                Long.class)
                .setParameter("key", key)
                .getSingleResult();
        return count != null && count > 0L;
    }

    /**
     * Recherche les notifications prêtes à être traitées (PENDING ou FAILED dont nextRetryAt <= now)
     * avec verrou pessimiste PESSIMISTIC_WRITE pour éviter tout traitement concurrent par plusieurs workers.
     */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public int recoverStuckProcessingTx(LocalDateTime staleBefore, LocalDateTime now) {
        return recoverStuckProcessing(staleBefore, now);
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public List<Long> claimDueNotificationIdsTx(LocalDateTime now, int limit) {
        return claimDueNotificationIds(now, limit);
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public Notification persistDispatchOutcomeTx(Long id,
                                                 NotificationStatus finalStatus,
                                                 NotificationMode modeUsed,
                                                 String providerId,
                                                 String error,
                                                 boolean scheduleRetry,
                                                 LocalDateTime nextRetryAt,
                                                 LocalDateTime currentTime) {
        Notification locked = findByIdWithLock(id);
        if (locked == null) return null;
        locked.setMode(modeUsed);
        locked.setStatus(finalStatus);
        locked.setProcessingStartedAt(null);

        boolean attemptExecuted = finalStatus == NotificationStatus.SIMULATED
                || finalStatus == NotificationStatus.SENT
                || finalStatus == NotificationStatus.DELIVERED
                || finalStatus == NotificationStatus.FAILED;
        if (attemptExecuted) {
            locked.setAttempts(locked.getAttempts() + 1);
        }

        if (finalStatus == NotificationStatus.SIMULATED
                || finalStatus == NotificationStatus.SENT
                || finalStatus == NotificationStatus.DELIVERED) {
            locked.setSentAt(currentTime);
            locked.setLastError(null);
            locked.setNextRetryAt(null);
            if (providerId != null) {
                locked.setProviderMessageId(providerId);
            }
        } else if (finalStatus == NotificationStatus.FAILED) {
            locked.setLastError(error != null && error.length() > 500 ? error.substring(0, 500) : error);
            locked.setNextRetryAt(scheduleRetry ? nextRetryAt : null);
        } else {
            locked.setLastError(error != null && error.length() > 500 ? error.substring(0, 500) : error);
            locked.setNextRetryAt(null);
        }
        return update(locked);
    }

    public List<Long> claimDueNotificationIds(LocalDateTime now, int limit) {
        List<Notification> due = em.createQuery(
                "SELECT n FROM Notification n WHERE "
                        + "(n.status = :pending OR (n.status = :failed AND (n.nextRetryAt IS NULL OR n.nextRetryAt <= :now))) "
                        + "ORDER BY n.createdAt ASC, n.id ASC",
                Notification.class)
                .setParameter("pending", NotificationStatus.PENDING)
                .setParameter("failed", NotificationStatus.FAILED)
                .setParameter("now", now)
                .setMaxResults(limit)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList();
        List<Long> ids = new ArrayList<>(due.size());
        for (Notification n : due) {
            n.setStatus(NotificationStatus.PROCESSING);
            n.setProcessingStartedAt(now);
            em.merge(n);
            ids.add(n.getId());
        }
        return ids;
    }

    /**
     * Récupère les notifications bloquées en état PROCESSING après un redémarrage ou crash serveur.
     */
    public int recoverStuckProcessing(LocalDateTime staleBefore, LocalDateTime now) {
        List<Notification> stuck = em.createQuery(
                "SELECT n FROM Notification n WHERE n.status = :processing "
                        + "AND (n.processingStartedAt IS NULL OR n.processingStartedAt <= :staleBefore)",
                Notification.class)
                .setParameter("processing", NotificationStatus.PROCESSING)
                .setParameter("staleBefore", staleBefore)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList();
        int count = 0;
        for (Notification n : stuck) {
            if (n.getAttempts() < n.getMaxAttempts()) {
                n.setStatus(NotificationStatus.PENDING);
                n.setNextRetryAt(now);
                n.setProcessingStartedAt(null);
                n.setLastError("Reprise automatique après interruption du traitement.");
            } else {
                n.setStatus(NotificationStatus.FAILED);
                n.setProcessingStartedAt(null);
                n.setLastError("Nombre maximal de tentatives atteint après interruption.");
            }
            em.merge(n);
            count++;
        }
        return count;
    }

    /**
     * Annule les rappels encore en attente devenus obsolètes (report ou annulation d'événement / réservation).
     */
    public int cancelPendingRemindersForEvent(Long eventId, String reason) {
        if (eventId == null) return 0;
        return em.createQuery(
                "UPDATE Notification n SET n.status = :cancelled, n.lastError = :reason "
                        + "WHERE n.event.id = :eventId AND n.type = :reminder AND n.status IN (:pending, :failed)")
                .setParameter("cancelled", NotificationStatus.CANCELLED)
                .setParameter("reason", reason)
                .setParameter("eventId", eventId)
                .setParameter("reminder", NotificationType.EVENT_REMINDER)
                .setParameter("pending", NotificationStatus.PENDING)
                .setParameter("failed", NotificationStatus.FAILED)
                .executeUpdate();
    }

    public int cancelPendingForReservation(Long reservationId, NotificationType type, String reason) {
        if (reservationId == null) return 0;
        String jpql = "UPDATE Notification n SET n.status = :cancelled, n.lastError = :reason "
                + "WHERE n.reservation.id = :resId AND n.status IN (:pending, :failed)"
                + (type != null ? " AND n.type = :type" : "");
        var query = em.createQuery(jpql)
                .setParameter("cancelled", NotificationStatus.CANCELLED)
                .setParameter("reason", reason)
                .setParameter("resId", reservationId)
                .setParameter("pending", NotificationStatus.PENDING)
                .setParameter("failed", NotificationStatus.FAILED);
        if (type != null) {
            query.setParameter("type", type);
        }
        return query.executeUpdate();
    }

    public List<Notification> searchAdmin(String query, NotificationChannel channel, NotificationType type,
                                          NotificationStatus status, Long eventId,
                                          LocalDate dateFrom, LocalDate dateTo, boolean demoOnly) {
        StringBuilder jpql = new StringBuilder("SELECT n FROM Notification n WHERE 1=1");
        if (channel != null) jpql.append(" AND n.channel = :channel");
        if (type != null) jpql.append(" AND n.type = :type");
        if (status != null) jpql.append(" AND n.status = :status");
        if (demoOnly) jpql.append(" AND n.status = :demoStatus");
        if (eventId != null) jpql.append(" AND n.event.id = :eventId");
        if (dateFrom != null) jpql.append(" AND n.createdAt >= :fromDate");
        if (dateTo != null) jpql.append(" AND n.createdAt < :toDate");
        jpql.append(" ORDER BY n.createdAt DESC, n.id DESC");

        TypedQuery<Notification> q = em.createQuery(jpql.toString(), Notification.class)
                .setHint("jakarta.persistence.loadgraph", detailGraph());
        if (channel != null) q.setParameter("channel", channel);
        if (type != null) q.setParameter("type", type);
        if (status != null) q.setParameter("status", status);
        if (demoOnly) q.setParameter("demoStatus", NotificationStatus.SIMULATED);
        if (eventId != null) q.setParameter("eventId", eventId);
        if (dateFrom != null) q.setParameter("fromDate", dateFrom.atStartOfDay());
        if (dateTo != null) q.setParameter("toDate", dateTo.plusDays(1).atStartOfDay());

        List<Notification> rows = q.setMaxResults(300).getResultList();
        if (query == null || query.isBlank()) {
            return rows;
        }
        String needle = query.trim().toLowerCase();
        return rows.stream().filter(n -> matchesQuery(n, needle)).toList();
    }

    public List<Notification> findByUser(long userId) {
        return em.createQuery(
                "SELECT n FROM Notification n WHERE n.user.id = :userId "
                        + "ORDER BY n.createdAt DESC, n.id DESC",
                Notification.class)
                .setParameter("userId", userId)
                .setHint("jakarta.persistence.loadgraph", detailGraph())
                .setMaxResults(200)
                .getResultList();
    }

    public long countUnreadByUser(long userId) {
        Long cnt = em.createQuery(
                "SELECT COUNT(n) FROM Notification n WHERE n.user.id = :userId AND n.readAt IS NULL "
                        + "AND n.status IN (:sim, :sent, :deliv)",
                Long.class)
                .setParameter("userId", userId)
                .setParameter("sim", NotificationStatus.SIMULATED)
                .setParameter("sent", NotificationStatus.SENT)
                .setParameter("deliv", NotificationStatus.DELIVERED)
                .getSingleResult();
        return cnt != null ? cnt : 0L;
    }

    public Map<NotificationStatus, Long> countByStatus() {
        var rows = em.createQuery(
                "SELECT n.status, COUNT(n) FROM Notification n GROUP BY n.status",
                Object[].class).getResultList();
        Map<NotificationStatus, Long> map = new EnumMap<>(NotificationStatus.class);
        for (NotificationStatus s : NotificationStatus.values()) map.put(s, 0L);
        for (Object[] r : rows) map.put((NotificationStatus) r[0], (Long) r[1]);
        return map;
    }

    public Map<NotificationChannel, Long> countByChannel() {
        var rows = em.createQuery(
                "SELECT n.channel, COUNT(n) FROM Notification n GROUP BY n.channel",
                Object[].class).getResultList();
        Map<NotificationChannel, Long> map = new EnumMap<>(NotificationChannel.class);
        for (NotificationChannel c : NotificationChannel.values()) map.put(c, 0L);
        for (Object[] r : rows) map.put((NotificationChannel) r[0], (Long) r[1]);
        return map;
    }

    private static boolean matchesQuery(Notification n, String needle) {
        if (("notif-" + n.getId()).contains(needle) || String.valueOf(n.getId()).equals(needle)) return true;
        if (n.getReferenceCode() != null && n.getReferenceCode().toLowerCase().contains(needle)) return true;
        if (n.getRecipient() != null && n.getRecipient().toLowerCase().contains(needle)) return true;
        if (n.getRecipientName() != null && n.getRecipientName().toLowerCase().contains(needle)) return true;
        if (n.getSubject() != null && n.getSubject().toLowerCase().contains(needle)) return true;
        if (n.getEvent() != null && n.getEvent().getTitre() != null
                && n.getEvent().getTitre().toLowerCase().contains(needle)) return true;
        return false;
    }

    private EntityGraph<Notification> detailGraph() {
        var graph = em.createEntityGraph(Notification.class);
        graph.addAttributeNodes("user", "event", "reservation", "invitation", "cancellationRequest");
        return graph;
    }

    @Transactional
    public Notification save(Notification notification) {
        em.persist(notification);
        return notification;
    }

    @Transactional
    public Notification update(Notification notification) {
        return em.merge(notification);
    }
}
