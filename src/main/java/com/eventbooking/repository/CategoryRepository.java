package com.eventbooking.repository;

import com.eventbooking.model.Category;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Repository JPA pour la gestion des catégories d'événements.
 */
@ApplicationScoped
public class CategoryRepository {

    @PersistenceContext(unitName = "eventBookingPU")
    private EntityManager em;

    public Category findById(Long id) {
        if (id == null) return null;
        return em.find(Category.class, id);
    }

    public List<Category> findAll() {
        return em.createQuery("SELECT c FROM Category c ORDER BY c.nom ASC", Category.class)
                 .getResultList();
    }

    public Category findByNameIgnoreCase(String name) {
        if (name == null || name.isBlank()) return null;
        return em.createQuery("SELECT c FROM Category c WHERE lower(c.nom) = :nom", Category.class)
                 .setParameter("nom", name.trim().toLowerCase(Locale.ROOT))
                 .setMaxResults(1)
                 .getResultList()
                 .stream()
                 .findFirst()
                 .orElse(null);
    }

    public Map<Long, Long> countEventsByCategory() {
        var rows = em.createQuery(
                "SELECT e.category.id, COUNT(e) FROM Event e GROUP BY e.category.id",
                Object[].class)
                .getResultList();
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : rows) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return counts;
    }

    public long countEventsForCategory(Long categoryId) {
        if (categoryId == null) return 0L;
        Long count = em.createQuery(
                "SELECT COUNT(e) FROM Event e WHERE e.category.id = :categoryId",
                Long.class)
                .setParameter("categoryId", categoryId)
                .getSingleResult();
        return count != null ? count : 0L;
    }

    @Transactional
    public Category save(Category category) {
        em.persist(category);
        return category;
    }

    @Transactional
    public Category update(Category category) {
        return em.merge(category);
    }

    @Transactional
    public boolean delete(Long id) {
        Category category = findById(id);
        if (category != null) {
            em.remove(category);
            return true;
        }
        return false;
    }
}
