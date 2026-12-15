
package com.eventbooking.repository;

import com.eventbooking.model.Role;
import com.eventbooking.model.User;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Locale;

@ApplicationScoped
public class UserRepository {

    @PersistenceContext(unitName = "eventBookingPU")
    private EntityManager em;

    public User findById(Long id) {
        return em.find(User.class, id);
    }

    public User findByEmail(String email) {
        return em.createQuery(
            "SELECT u FROM User u WHERE lower(u.email) = :email",
            User.class
        )
        .setParameter("email", email)
        .setMaxResults(1)
        .getResultList()
        .stream()
        .findFirst()
        .orElse(null);
    }

    public User findByIdForUpdate(Long id) {
        return em.find(User.class, id, LockModeType.PESSIMISTIC_WRITE);
    }

    public long countByRole(Role role) {
        Long count = em.createQuery(
                "SELECT COUNT(u) FROM User u WHERE u.role = :role",
                Long.class)
                .setParameter("role", role)
                .getSingleResult();
        return count != null ? count : 0L;
    }

    public List<User> findByRoleOrderByName(Role role) {
        return em.createQuery(
                "SELECT u FROM User u WHERE u.role = :role ORDER BY u.nom ASC",
                User.class)
                .setParameter("role", role)
                .getResultList();
    }

    public List<User> searchClients(String query, int limit) {
        if (query == null || query.isBlank()) {
            return em.createQuery(
                    "SELECT u FROM User u WHERE u.role = :role ORDER BY u.nom ASC",
                    User.class)
                    .setParameter("role", Role.CLIENT)
                    .setMaxResults(limit)
                    .getResultList();
        }
        String pattern = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
        return em.createQuery(
                "SELECT u FROM User u WHERE u.role = :role AND (lower(u.nom) LIKE :q OR lower(u.email) LIKE :q) ORDER BY u.nom ASC",
                User.class)
                .setParameter("role", Role.CLIENT)
                .setParameter("q", pattern)
                .setMaxResults(limit)
                .getResultList();
    }

    @Transactional
    public void save(User user) {
        em.persist(user);
        em.flush();
    }

    public void flush() {
        em.flush();
    }
}
