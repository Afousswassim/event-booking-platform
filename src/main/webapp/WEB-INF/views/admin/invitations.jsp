<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Gestion des invitations" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/admin-head.jspf" %>
</head>
<%@ include file="/WEB-INF/views/fragments/admin-layout-start.jspf" %>
        <header class="admin-page-heading">
            <div class="admin-page-heading-inner">
                <div>
                    <h1>Invitations</h1>
                    <p>Générez des liens d’accès sécurisés, suivez leur utilisation en temps réel et révoquez-les à tout moment.</p>
                </div>
                <div class="action-row">
                    <a class="button button-primary" href="${ctx}/admin/invitations/new"><svg class="admin-icon" aria-hidden="true"><use href="#admin-icon-plus" /></svg>Nouvelle invitation</a>
                    <a class="button button-outline" href="${ctx}/admin/rules">Règles d’invitation</a>
                </div>
            </div>
        </header>

                    <div class="admin-main">
                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>
                        <nav class="admin-section-nav" aria-label="État des invitations">
                            <a href="${ctx}/admin/invitations" ${empty selectedStatus ? 'aria-current="page"' : ''}>Toutes</a>
                            <c:forEach var="state" items="${statuses}">
                                <c:url var="stateUrl" value="/admin/invitations">
                                    <c:param name="statut" value="${state.name()}" />
                                    <c:if test="${not empty selectedEventId}"><c:param name="eventId" value="${selectedEventId}" /></c:if>
                                </c:url>
                                <a href="<c:out value='${stateUrl}' />" ${selectedStatus eq state.name() ? 'aria-current="page"' : ''}><c:out value="${state.label}" /></a>
                            </c:forEach>
                        </nav>

                        <section aria-label="Indicateurs invitations">
                            <div class="admin-kpis admin-kpis--three">
                                <article class="admin-kpi">
                                    <div class="admin-kpi-top">
                                        <span class="admin-kpi-label">Invitations créées</span>
                                        <span class="admin-kpi-icon" aria-hidden="true">✦</span>
                                    </div>
                                    <p class="admin-kpi-value">${stats.totalInvitations}</p>
                                    <span class="admin-kpi-meta">Historique complet conservé</span>
                                </article>
                                <article class="admin-kpi admin-kpi--gold">
                                    <div class="admin-kpi-top">
                                        <span class="admin-kpi-label">Actives</span>
                                        <span class="admin-kpi-icon" aria-hidden="true">✓</span>
                                    </div>
                                    <p class="admin-kpi-value">${stats.activeInvitations}</p>
                                    <span class="admin-kpi-meta">Utilisables avant expiration</span>
                                </article>
                                <article class="admin-kpi admin-kpi--coral">
                                    <div class="admin-kpi-top">
                                        <span class="admin-kpi-label">Utilisations confirmées</span>
                                        <span class="admin-kpi-icon" aria-hidden="true">◈</span>
                                    </div>
                                    <p class="admin-kpi-value">${stats.totalUses}</p>
                                    <span class="admin-kpi-meta">Réservations générées via lien</span>
                                </article>
                            </div>
                        </section>

                        <section class="admin-panel" aria-label="Filtrer les invitations">
                            <form class="admin-toolbar" method="get" action="${ctx}/admin/invitations">
                                <div class="admin-field admin-field--wide">
                                    <label for="inv-q">Recherche</label>
                                    <input id="inv-q" class="admin-input" type="search" name="q" maxlength="120"
                                           placeholder="Libellé, événement ou administrateur…" value="<c:out value='${query}' />">
                                </div>
                                <div class="admin-field">
                                    <label for="inv-filter-event">Événement</label>
                                    <select id="inv-filter-event" class="admin-select" name="eventId">
                                        <option value="">Tous les événements</option>
                                        <c:forEach var="ev" items="${events}">
                                            <option value="${ev.id}" ${selectedEventId eq ev.id ? 'selected' : ''}>
                                                <c:out value="${ev.titre}" />
                                            </option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="inv-filter-status">Statut</label>
                                    <select id="inv-filter-status" class="admin-select" name="statut">
                                        <option value="">Tous les statuts</option>
                                        <c:forEach var="st" items="${statuses}">
                                            <option value="${st.name()}" ${selectedStatus eq st.name() ? 'selected' : ''}>
                                                <c:out value="${st.label}" />
                                            </option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="inv-from">Créées du</label>
                                    <input id="inv-from" class="admin-input" type="date" name="dateFrom" value="<c:out value='${dateFrom}' />">
                                </div>
                                <div class="admin-field">
                                    <label for="inv-to">Au</label>
                                    <input id="inv-to" class="admin-input" type="date" name="dateTo" value="<c:out value='${dateTo}' />">
                                </div>
                                <div class="admin-toolbar-actions">
                                    <button class="button button-primary" type="submit">Filtrer</button>
                                    <a class="button client-secondary" href="${ctx}/admin/invitations">Réinitialiser</a>
                                </div>
                            </form>
                        </section>

                        <section class="admin-panel" aria-labelledby="inv-list-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="inv-list-title">Invitations (${pageTotal})</h2>
                                    <p class="admin-panel-subtitle">Cliquez sur un lien pour consulter ses réservations ou révoquer l’accès.</p>
                                </div>
                                <a class="button button-primary admin-btn-sm" href="${ctx}/admin/invitations/new"><svg class="admin-icon" aria-hidden="true"><use href="#admin-icon-plus" /></svg>Créer une invitation</a>
                            </div>

                            <c:choose>
                                <c:when test="${empty invitations}">
                                    <div class="admin-empty">
                                        <h3>Aucune invitation trouvée</h3>
                                        <p>Créez un premier lien d’invitation depuis le bouton ci-dessus ou vérifiez vos filtres.</p>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div class="admin-table-wrap">
                                        <table class="admin-table">
                                            <thead>
                                                <tr>
                                                    <th>Libellé</th>
                                                    <th>Événement</th>
                                                    <th>Utilisations</th>
                                                    <th>Expiration</th>
                                                    <th>Statut</th>
                                                    <th>Actions</th>
                                                </tr>
                                            </thead>
                                            <tbody>
                                                <c:forEach var="inv" items="${invitations}">
                                                    <tr>
                                                        <td>
                                                            <a class="admin-cell-title" href="${ctx}/admin/invitations/${inv.id}"><c:out value="${inv.label}" /></a>
                                                            <span class="admin-cell-sub">INV-${inv.id} · Par <c:out value="${inv.creatorName}" /></span>
                                                        </td>
                                                        <td>
                                                            <a class="admin-cell-title" href="${ctx}/admin/events/${inv.eventId}"><c:out value="${inv.eventTitle}" /></a>
                                                            <span class="admin-cell-sub"><c:out value="${inv.eventDateTime}" /> · <c:out value="${inv.eventVenue}" /></span>
                                                        </td>
                                                        <td>
                                                            <strong>${inv.usedCount} / ${inv.maxUses}</strong>
                                                            <span class="admin-cell-sub">${inv.remainingUses} restante(s)</span>
                                                        </td>
                                                        <td>
                                                            <span><c:out value="${inv.expiresAt}" /></span>
                                                            <span class="admin-cell-sub">Créée le <c:out value="${inv.createdAt}" /></span>
                                                        </td>
                                                        <td>
                                                            <span class="admin-badge admin-badge--${inv.statusCode}"><c:out value="${inv.statusLabel}" /></span>
                                                        </td>
                                                        <td>
                                                            <details class="admin-action-menu">
                                                                <summary class="button client-secondary admin-btn-sm" aria-label="Actions">
                                                                    <svg class="admin-icon" aria-hidden="true"><use href="#admin-icon-more" /></svg>
                                                                </summary>
                                                                <div class="admin-row-actions">
                                                                    <a class="button client-secondary admin-btn-sm" href="${ctx}/admin/invitations/${inv.id}">Détails</a>
                                                                    <c:if test="${inv.active}">
                                                                        <button type="button" class="button client-secondary admin-btn-sm"
                                                                                data-copy-invite="<c:out value='${inv.inviteUrl}' />">Copier le lien</button>
                                                                    </c:if>
                                                                    <c:if test="${inv.revocable}">
                                                                        <form method="post" action="${ctx}/admin/invitations"
                                                                              data-confirm="Révoquer cette invitation ? Les réservations déjà confirmées resteront valides.">
                                                                            <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                                                            <input type="hidden" name="action" value="revoke">
                                                                            <input type="hidden" name="id" value="${inv.id}">
                                                                            <input type="hidden" name="returnTo" value="list">
                                                                            <button type="submit" class="button admin-btn-warning admin-btn-sm">Révoquer</button>
                                                                        </form>
                                                                    </c:if>
                                                                    <c:if test="${not inv.active}">
                                                                        <a class="button button-primary admin-btn-sm" href="${ctx}/admin/invitations/new?eventId=${inv.eventId}">Recréer</a>
                                                                    </c:if>
                                                                </div>
                                                            </details>
                                                        </td>
                                                    </tr>
                                                </c:forEach>
                                            </tbody>
                                        </table>
                                    </div>
                                </c:otherwise>
                            </c:choose>
                            <%@ include file="/WEB-INF/views/fragments/admin-pagination.jspf" %>
                        </section>
                    </div>
<%@ include file="/WEB-INF/views/fragments/admin-layout-end.jspf" %>
</html>
