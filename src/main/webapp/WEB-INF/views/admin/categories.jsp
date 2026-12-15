<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Gestion des catégories" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
    <link rel="stylesheet" href="${ctx}/css/admin.css">
    <script defer src="${ctx}/js/admin.js"></script>
</head>
<body class="site-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="client-hero admin-hero">
            <div class="site-container client-hero-content">
                <div>
                    <p class="site-kicker">Organisation du catalogue</p>
                    <h1>Gestion des catégories.</h1>
                    <p>Structurez le catalogue Evently en veillant à l’unicité des noms et à l’intégrité des événements liés.</p>
                </div>
                <a class="button button-outline" href="${ctx}/admin/events">Voir les événements</a>
            </div>
        </header>

        <div class="client-surface">
            <div class="site-container admin-content">
                <div class="admin-shell">
                    <%@ include file="/WEB-INF/views/fragments/admin-sidebar.jspf" %>

                    <div class="admin-main">
                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <div class="admin-grid-2">
                            <section class="admin-panel" aria-labelledby="cat-form-title">
                                <div class="admin-panel-header">
                                    <div>
                                        <h2 id="cat-form-title">${not empty editingCategory ? 'Modifier la catégorie' : 'Nouvelle catégorie'}</h2>
                                        <p class="admin-panel-subtitle">
                                            ${not empty editingCategory ? 'Mettez à jour le libellé ou la description.' : 'Ajoutez une nouvelle catégorie au catalogue.'}
                                        </p>
                                    </div>
                                </div>
                                <form method="post" action="${ctx}/admin/categories">
                                    <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                    <input type="hidden" name="action" value="${not empty editingCategory ? 'update' : 'create'}">
                                    <c:if test="${not empty editingCategory}">
                                        <input type="hidden" name="id" value="${editingCategory.id}">
                                    </c:if>

                                    <div class="admin-form-grid">
                                        <div class="admin-field admin-form-full">
                                            <label for="cat-nom">Nom de la catégorie</label>
                                            <input id="cat-nom" class="admin-input" name="nom" maxlength="100" required
                                                   placeholder="Ex. Musique, Technologie, Festival…"
                                                   value="<c:out value='${not empty editingCategory ? editingCategory.name : ""}' />">
                                        </div>
                                        <div class="admin-field admin-form-full">
                                            <label for="cat-desc">Description (optionnelle)</label>
                                            <textarea id="cat-desc" class="admin-textarea" name="description"
                                                      placeholder="Courte description de cette catégorie…"><c:out value="${not empty editingCategory ? editingCategory.description : ''}" /></textarea>
                                        </div>
                                    </div>
                                    <div class="action-row" style="margin-top: 1rem;">
                                        <button class="button button-primary" type="submit">
                                            ${not empty editingCategory ? 'Enregistrer' : 'Ajouter la catégorie'}
                                        </button>
                                        <c:if test="${not empty editingCategory}">
                                            <a class="button client-secondary" href="${ctx}/admin/categories">Annuler</a>
                                        </c:if>
                                    </div>
                                </form>
                            </section>

                            <section class="admin-panel" aria-labelledby="cat-search-title">
                                <div class="admin-panel-header">
                                    <div>
                                        <h2 id="cat-search-title">Rechercher une catégorie</h2>
                                        <p class="admin-panel-subtitle">${totalCategories} catégorie(s) enregistrée(s) au total</p>
                                    </div>
                                </div>
                                <form class="admin-toolbar" method="get" action="${ctx}/admin/categories">
                                    <div class="admin-field admin-field--wide">
                                        <label for="cat-query">Mot-clé</label>
                                        <input id="cat-query" class="admin-input" type="search" name="q" maxlength="100"
                                               placeholder="Nom ou description…" value="<c:out value='${query}' />">
                                    </div>
                                    <div class="admin-toolbar-actions">
                                        <button class="button button-primary" type="submit">Rechercher</button>
                                        <a class="button client-secondary" href="${ctx}/admin/categories">Tout afficher</a>
                                    </div>
                                </form>
                            </section>
                        </div>

                        <section class="admin-panel" aria-labelledby="cat-list-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="cat-list-title">Catégories (${fn:length(categories)})</h2>
                                    <p class="admin-panel-subtitle">Une catégorie liée à un ou plusieurs événements ne peut pas être supprimée.</p>
                                </div>
                            </div>

                            <c:choose>
                                <c:when test="${empty categories}">
                                    <div class="admin-empty">
                                        <h3>Aucune catégorie trouvée</h3>
                                        <p>Aucune catégorie ne correspond à votre recherche.</p>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div class="admin-table-wrap">
                                        <table class="admin-table">
                                            <thead>
                                                <tr>
                                                    <th>Catégorie</th>
                                                    <th>Description</th>
                                                    <th>Événements associés</th>
                                                    <th>Actions</th>
                                                </tr>
                                            </thead>
                                            <tbody>
                                                <c:forEach var="cat" items="${categories}">
                                                    <tr>
                                                        <td><strong><c:out value="${cat.name}" /></strong></td>
                                                        <td>
                                                            <c:choose>
                                                                <c:when test="${not empty cat.description}">
                                                                    <c:out value="${cat.description}" />
                                                                </c:when>
                                                                <c:otherwise><span class="admin-cell-sub">Aucune description</span></c:otherwise>
                                                            </c:choose>
                                                        </td>
                                                        <td>
                                                            <a class="admin-badge admin-badge--UTILISE" href="${ctx}/admin/events?categoryId=${cat.id}">
                                                                ${cat.eventCount} ${cat.eventCount le 1 ? 'événement' : 'événements'}
                                                            </a>
                                                        </td>
                                                        <td>
                                                            <div class="admin-row-actions">
                                                                <a class="button client-secondary admin-btn-sm" href="${ctx}/admin/categories?editId=${cat.id}">Modifier</a>
                                                                <c:choose>
                                                                    <c:when test="${cat.eventCount gt 0}">
                                                                        <span class="admin-field-hint">Utilisée</span>
                                                                    </c:when>
                                                                    <c:otherwise>
                                                                        <form method="post" action="${ctx}/admin/categories" data-confirm="Supprimer la catégorie « ${fn:escapeXml(cat.name)} » ?">
                                                                            <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                                                            <input type="hidden" name="action" value="delete">
                                                                            <input type="hidden" name="id" value="${cat.id}">
                                                                            <button class="button admin-btn-sm admin-btn-danger" type="submit">Supprimer</button>
                                                                        </form>
                                                                    </c:otherwise>
                                                                </c:choose>
                                                            </div>
                                                        </td>
                                                    </tr>
                                                </c:forEach>
                                            </tbody>
                                        </table>
                                    </div>
                                </c:otherwise>
                            </c:choose>
                        </section>
                    </div>
                </div>
            </div>
        </div>
    </main>
    <%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
