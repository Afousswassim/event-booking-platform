<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Gestion des priorités" />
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
                    <p class="site-kicker">Administration · Accès prioritaire</p>
                    <h1>Priorités clients.</h1>
                    <p>Attribuez des niveaux Prioritaire ou VIP à vos clients (globaux ou par événement) et gérez leur validité.</p>
                </div>
                <div class="action-row">
                    <a class="button button-primary" href="${ctx}/admin/priorities/new">+ Attribuer une priorité</a>
                    <a class="button button-outline" href="${ctx}/admin/rules">Quotas &amp; règles</a>
                </div>
            </div>
        </header>

        <div class="client-surface">
            <div class="site-container admin-content">
                <div class="admin-shell">
                    <%@ include file="/WEB-INF/views/fragments/admin-sidebar.jspf" %>

                    <div class="admin-main">
                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <section aria-label="Indicateurs priorités">
                            <div class="admin-kpis" style="grid-template-columns: repeat(3, minmax(0, 1fr));">
                                <article class="admin-kpi">
                                    <div class="admin-kpi-top">
                                        <span class="admin-kpi-label">Clients VIP actifs</span>
                                        <span class="admin-kpi-icon" aria-hidden="true">★</span>
                                    </div>
                                    <p class="admin-kpi-value">${activeVipCount}</p>
                                    <span class="admin-kpi-meta">Accès VIP + Prioritaire + Public</span>
                                </article>
                                <article class="admin-kpi admin-kpi--gold">
                                    <div class="admin-kpi-top">
                                        <span class="admin-kpi-label">Clients Prioritaires actifs</span>
                                        <span class="admin-kpi-icon" aria-hidden="true">◈</span>
                                    </div>
                                    <p class="admin-kpi-value">${activePriorityCount}</p>
                                    <span class="admin-kpi-meta">Accès Prioritaire + Public</span>
                                </article>
                                <article class="admin-kpi admin-kpi--coral">
                                    <div class="admin-kpi-top">
                                        <span class="admin-kpi-label">Attributions expirées</span>
                                        <span class="admin-kpi-icon" aria-hidden="true">⏱</span>
                                    </div>
                                    <p class="admin-kpi-value">${expiredCount}</p>
                                    <span class="admin-kpi-meta">Sans effet sur les réservations</span>
                                </article>
                            </div>
                        </section>

                        <section class="admin-panel" aria-label="Filtrer les attributions">
                            <form class="admin-toolbar" method="get" action="${ctx}/admin/priorities">
                                <div class="admin-field admin-field--wide">
                                    <label for="prio-q">Recherche client / note</label>
                                    <input id="prio-q" class="admin-input" type="search" name="q" maxlength="120"
                                           placeholder="Nom, e-mail, événement ou note…" value="<c:out value='${query}' />">
                                </div>
                                <div class="admin-field">
                                    <label for="prio-level">Niveau</label>
                                    <select id="prio-level" class="admin-select" name="level">
                                        <option value="">Tous les niveaux</option>
                                        <c:forEach var="lv" items="${levels}">
                                            <option value="${lv.name()}" ${selectedLevel eq lv.name() ? 'selected' : ''}>
                                                <c:out value="${lv.label}" />
                                            </option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="prio-event">Portée / Événement</label>
                                    <select id="prio-event" class="admin-select" name="eventId">
                                        <option value="">Toutes les portées</option>
                                        <option value="0" ${selectedEventFilter eq '0' ? 'selected' : ''}>Globales uniquement</option>
                                        <c:forEach var="ev" items="${events}">
                                            <option value="${ev.id}" ${selectedEventFilter eq ev.id.toString() ? 'selected' : ''}>
                                                <c:out value="${ev.titre}" />
                                            </option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="prio-state">État</label>
                                    <select id="prio-state" class="admin-select" name="state">
                                        <option value="">Tous</option>
                                        <option value="active" ${selectedState eq 'active' ? 'selected' : ''}>Actives</option>
                                        <option value="expired" ${selectedState eq 'expired' ? 'selected' : ''}>Expirées</option>
                                    </select>
                                </div>
                                <div class="admin-toolbar-actions">
                                    <button class="button button-primary" type="submit">Filtrer</button>
                                    <a class="button client-secondary" href="${ctx}/admin/priorities">Réinitialiser</a>
                                </div>
                            </form>
                        </section>

                        <section class="admin-panel" aria-labelledby="prio-list-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="prio-list-title">Attributions enregistrées (${fn:length(assignments)})</h2>
                                    <p class="admin-panel-subtitle">Les attributions spécifiques à un événement prévalent sur la priorité globale.</p>
                                </div>
                                <a class="button button-primary admin-btn-sm" href="${ctx}/admin/priorities/new">+ Attribuer</a>
                            </div>

                            <c:choose>
                                <c:when test="${empty assignments}">
                                    <div class="admin-empty">
                                        <h3>Aucune priorité attribuée</h3>
                                        <p>Par défaut, tous les clients inscrits bénéficient du niveau Standard.</p>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div class="admin-table-wrap">
                                        <table class="admin-table">
                                            <thead>
                                                <tr>
                                                    <th>Client</th>
                                                    <th>Niveau</th>
                                                    <th>Portée</th>
                                                    <th>Expiration</th>
                                                    <th>Traçabilité</th>
                                                    <th>Actions</th>
                                                </tr>
                                            </thead>
                                            <tbody>
                                                <c:forEach var="a" items="${assignments}">
                                                    <tr>
                                                        <td>
                                                            <a class="admin-cell-title" href="${ctx}/admin/priorities/${a.id}"><c:out value="${a.clientName}" /></a>
                                                            <span class="admin-cell-sub"><c:out value="${a.clientEmail}" /></span>
                                                        </td>
                                                        <td>
                                                            <span class="admin-badge admin-badge--${a.levelCode}"><c:out value="${a.levelLabel}" /></span>
                                                            <c:if test="${a.expired}">
                                                                <span class="admin-badge admin-badge--EXPIREE" style="margin-left:.25rem;">Expirée</span>
                                                            </c:if>
                                                        </td>
                                                        <td>
                                                            <c:choose>
                                                                <c:when test="${a.global}">
                                                                    <span class="admin-badge admin-badge--BROUILLON">Globale</span>
                                                                </c:when>
                                                                <c:otherwise>
                                                                    <a class="admin-cell-title" href="${ctx}/admin/events/${a.eventId}"><c:out value="${a.scopeLabel}" /></a>
                                                                    <span class="admin-cell-sub">Spécifique à l’événement</span>
                                                                </c:otherwise>
                                                            </c:choose>
                                                        </td>
                                                        <td>
                                                            <span><c:out value="${a.expiresAt}" /></span>
                                                            <c:if test="${not empty a.note}">
                                                                <span class="admin-cell-sub"><c:out value="${a.note}" /></span>
                                                            </c:if>
                                                        </td>
                                                        <td>
                                                            <span><c:out value="${a.assignedAt}" /></span>
                                                            <span class="admin-cell-sub">Par <c:out value="${a.adminName}" /></span>
                                                        </td>
                                                        <td>
                                                            <div class="admin-row-actions">
                                                                <a class="button client-secondary admin-btn-sm" href="${ctx}/admin/priorities/${a.id}">Modifier</a>
                                                                <form method="post" action="${ctx}/admin/priorities"
                                                                      data-confirm="Retirer cette priorité ? Les réservations déjà confirmées restent conservées.">
                                                                    <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                                                    <input type="hidden" name="action" value="delete">
                                                                    <input type="hidden" name="id" value="${a.id}">
                                                                    <button class="button admin-btn-danger admin-btn-sm" type="submit">Retirer</button>
                                                                </form>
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
