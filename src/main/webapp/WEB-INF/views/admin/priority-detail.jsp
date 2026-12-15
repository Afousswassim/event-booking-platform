<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Priorité — ${assignment.clientName}" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
    <link rel="stylesheet" href="${ctx}/css/admin.css?v=5">
    <script defer src="${ctx}/js/admin.js?v=5"></script>
</head>
<body class="site-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="client-hero admin-hero">
            <div class="site-container client-hero-content">
                <div>
                    <p class="site-kicker">Priorité #${assignment.id}</p>
                    <h1><c:out value="${assignment.clientName}" /></h1>
                    <p><c:out value="${assignment.clientEmail}" /> · <c:out value="${assignment.scopeLabel}" /></p>
                </div>
                <div class="action-row">
                    <a class="button button-outline" href="${ctx}/admin/priorities">Toutes les priorités</a>
                </div>
            </div>
        </header>

        <div class="client-surface">
            <div class="site-container admin-content">
                <div class="admin-shell">
                    <%@ include file="/WEB-INF/views/fragments/admin-sidebar.jspf" %>

                    <div class="admin-main">
                        <nav class="admin-breadcrumb" aria-label="Fil d’Ariane">
                            <a href="${ctx}/admin">Tableau de bord</a>
                            <span aria-hidden="true">/</span>
                            <a href="${ctx}/admin/priorities">Priorités</a>
                            <span aria-hidden="true">/</span>
                            <span aria-current="page">#${assignment.id}</span>
                        </nav>

                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <section class="admin-panel" aria-labelledby="prio-detail-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="prio-detail-title">Détails de l’attribution</h2>
                                    <p class="admin-panel-subtitle">Attribuée le <c:out value="${assignment.assignedAt}" /> par <c:out value="${assignment.adminName}" /></p>
                                </div>
                                <div>
                                    <span class="admin-badge admin-badge--${assignment.levelCode}"><c:out value="${assignment.levelLabel}" /></span>
                                    <c:if test="${assignment.expired}">
                                        <span class="admin-badge admin-badge--EXPIREE" style="margin-left:.25rem;">Expirée</span>
                                    </c:if>
                                </div>
                            </div>

                            <form method="post" action="${ctx}/admin/priorities">
                                <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                <input type="hidden" name="action" value="update">
                                <input type="hidden" name="id" value="${assignment.id}">

                                <div class="admin-form-grid">
                                    <div class="admin-field">
                                        <label for="upd-level">Niveau de priorité</label>
                                        <select id="upd-level" class="admin-select" name="level" required>
                                            <option value="PRIORITY" ${assignment.levelCode eq 'PRIORITY' ? 'selected' : ''}>Prioritaire</option>
                                            <option value="VIP" ${assignment.levelCode eq 'VIP' ? 'selected' : ''}>VIP</option>
                                            <option value="STANDARD" ${assignment.levelCode eq 'STANDARD' ? 'selected' : ''}>Standard</option>
                                        </select>
                                    </div>
                                    <div class="admin-field">
                                        <label for="upd-expires">Date d’expiration (facultative)</label>
                                        <input id="upd-expires" class="admin-input" type="datetime-local" name="expiresAt"
                                               value="<c:out value='${expiresAtInput}' />">
                                    </div>
                                    <div class="admin-field admin-form-full">
                                        <label for="upd-note">Motif / note administrative</label>
                                        <input id="upd-note" class="admin-input" type="text" name="note" maxlength="255"
                                               value="<c:out value='${assignment.note}' />">
                                    </div>
                                </div>

                                <div class="action-row" style="margin-top: 1.15rem;">
                                    <button class="button button-primary" type="submit">Enregistrer les modifications</button>
                                </div>
                            </form>

                            <form method="post" action="${ctx}/admin/priorities" style="margin-top: .75rem;"
                                  data-confirm="Retirer cette priorité ? Les réservations déjà confirmées conservent leur historique.">
                                <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                <input type="hidden" name="action" value="delete">
                                <input type="hidden" name="id" value="${assignment.id}">
                                <button class="button admin-btn-danger" type="submit">Retirer cette attribution</button>
                            </form>
                        </section>

                        <section class="admin-panel" aria-labelledby="client-hist-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="client-hist-title">Historique récent des réservations du client (${fn:length(clientBookings)})</h2>
                                    <p class="admin-panel-subtitle">Chaque réservation conserve le niveau exact utilisé au moment de sa confirmation.</p>
                                </div>
                            </div>
                            <c:choose>
                                <c:when test="${empty clientBookings}">
                                    <div class="admin-empty">
                                        <h3>Aucune réservation</h3>
                                        <p>Ce client n’a pas encore effectué de réservation.</p>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div class="admin-table-wrap">
                                        <table class="admin-table">
                                            <thead>
                                                <tr>
                                                    <th>Référence</th>
                                                    <th>Événement</th>
                                                    <th>Quantité</th>
                                                    <th>Priorité enregistrée</th>
                                                    <th>Statut</th>
                                                </tr>
                                            </thead>
                                            <tbody>
                                                <c:forEach var="b" items="${clientBookings}">
                                                    <tr>
                                                        <td><a class="admin-cell-title" href="${ctx}/admin/reservations/${b.id}">EVT-${b.id}</a></td>
                                                        <td><c:out value="${b.event.titre}" /></td>
                                                        <td>${b.quantite}</td>
                                                        <td><span class="admin-badge admin-badge--${b.priorityLevel.name()}"><c:out value="${b.priorityLevel.label}" /></span></td>
                                                        <td><span class="admin-badge admin-badge--${b.statut.name()}"><c:out value="${b.statut.name()}" /></span></td>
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
