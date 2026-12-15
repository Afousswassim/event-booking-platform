package com.eventbooking.controller;

import com.eventbooking.model.Category;
import com.eventbooking.service.EventService;
import jakarta.inject.Inject;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Contrôleur de gestion administrative des catégories (/admin/categories).
 */
@WebServlet("/admin/categories")
public class AdminCategoryServlet extends HttpServlet {

    private static final String VIEW = "/WEB-INF/views/admin/categories.jsp";

    @Inject
    private EventService eventService;

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        AdminWebHelper.preparePage(request, "categories");
        String query = AdminWebHelper.trimToNull(request.getParameter("q"));
        Long editId = AdminWebHelper.positiveId(request.getParameter("editId"));

        List<Category> categories = eventService.searchCategories(query);
        Map<Long, Long> eventCounts = eventService.getCategoryEventCounts();

        List<CategoryRow> rows = categories.stream()
                .map(c -> new CategoryRow(
                        c.getId(),
                        c.getNom(),
                        c.getDescription() != null ? c.getDescription() : "",
                        eventCounts.getOrDefault(c.getId(), 0L)))
                .toList();

        if (editId != null) {
            Category editing = eventService.getCategoryById(editId);
            if (editing != null) {
                request.setAttribute("editingCategory", new CategoryRow(
                        editing.getId(),
                        editing.getNom(),
                        editing.getDescription() != null ? editing.getDescription() : "",
                        eventCounts.getOrDefault(editing.getId(), 0L)));
            }
        }

        request.setAttribute("categories", rows);
        request.setAttribute("totalCategories", eventService.getAllCategories().size());
        request.setAttribute("query", query == null ? "" : query);
        request.getRequestDispatcher(VIEW).forward(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        String action = AdminWebHelper.trimToNull(request.getParameter("action"));
        if (action == null) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }

        switch (action) {
            case "create" -> handleCreate(request, response);
            case "update" -> handleUpdate(request, response);
            case "delete" -> handleDelete(request, response);
            default -> response.sendError(HttpServletResponse.SC_BAD_REQUEST);
        }
    }

    private void handleCreate(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String nom = request.getParameter("nom");
        String description = request.getParameter("description");
        try {
            Category created = eventService.createCategory(new Category(nom, description));
            AdminWebHelper.flashSuccess(request, "Catégorie « " + created.getNom() + " » ajoutée.");
        } catch (IllegalArgumentException | IllegalStateException failure) {
            AdminWebHelper.flashError(request, failure.getMessage());
        }
        AdminWebHelper.seeOther(request, response, "/admin/categories");
    }

    private void handleUpdate(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Long id = AdminWebHelper.positiveId(request.getParameter("id"));
        String nom = request.getParameter("nom");
        String description = request.getParameter("description");
        if (id == null) {
            AdminWebHelper.flashError(request, "Identifiant de catégorie invalide.");
            AdminWebHelper.seeOther(request, response, "/admin/categories");
            return;
        }
        try {
            Category updated = eventService.updateCategory(id, nom, description);
            AdminWebHelper.flashSuccess(request, "Catégorie « " + updated.getNom() + " » mise à jour.");
            AdminWebHelper.seeOther(request, response, "/admin/categories");
        } catch (IllegalArgumentException | IllegalStateException failure) {
            AdminWebHelper.flashError(request, failure.getMessage());
            AdminWebHelper.seeOther(request, response, "/admin/categories?editId=" + id);
        }
    }

    private void handleDelete(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Long id = AdminWebHelper.positiveId(request.getParameter("id"));
        if (id == null) {
            AdminWebHelper.flashError(request, "Identifiant de catégorie invalide.");
            AdminWebHelper.seeOther(request, response, "/admin/categories");
            return;
        }
        try {
            boolean deleted = eventService.deleteCategory(id);
            if (deleted) {
                AdminWebHelper.flashSuccess(request, "La catégorie a été supprimée.");
            } else {
                AdminWebHelper.flashError(request, "Catégorie introuvable.");
            }
        } catch (IllegalArgumentException | IllegalStateException failure) {
            AdminWebHelper.flashError(request, failure.getMessage());
        }
        AdminWebHelper.seeOther(request, response, "/admin/categories");
    }

    public record CategoryRow(long id, String name, String description, long eventCount) {
        public long getId() { return id; }
        public String getName() { return name; }
        public String getDescription() { return description; }
        public long getEventCount() { return eventCount; }
    }
}
