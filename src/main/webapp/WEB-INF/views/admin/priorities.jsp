<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Gestion des priorités" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/admin-head.jspf" %>
</head>
<%@ include file="/WEB-INF/views/fragments/admin-layout-start.jspf" %>
        <header class="admin-page-heading">
            <div class="admin-page-heading-inner">
                <div>
                    <h1>Priorités VIP</h1>
                    <p>Attribuez des niveaux Prioritaire ou VIP à vos clients (globaux ou par événement) et gérez leur validité.</p>
                </div>
                <div class="action-row">
                    <a class="button button-primary" href="${ctx}/admin/priorities/new"><svg class="admin-icon" aria-hidden="true"><use href="#admin-icon-plus" /></svg>Attribuer une priorité</a>
                    <a class="button button-outline" href="${ctx}/admin/rules">Quotas &amp; règles</a>
                </div>
            </div>
        </header>

                    <div class="admin-main">
                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>
                        <nav class="admin-section-nav" aria-label="Niveaux de priorité">
                            <a href="${ctx}/admin/priorities" ${empty selectedLevel ? 'aria-current="page"' : ''}>Tous les niveaux</a>
                            <c:forEach var="level" items="${levels}">
                                <c:url var="levelUrl" value="/admin/priorities">
                                    <c:param name="level" value="${level.name()}" />
                                    <c:if test="${not empty selectedEventFilter}"><c:param name="eventId" value="${selectedEventFilter}" /></c:if>
                                </c:url>
                                <a href="<c:out value='${levelUrl}' />" ${selectedLevel eq level.name() ? 'aria-current="page"' : ''}><c:out value="${level.label}" /></a>
                            </c:forEach>
                        </nav>

                        <section aria-label="Indicateurs priorités">
                            <div class="admin-kpis admin-kpis--three">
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
                                    <h2 id="prio-list-title">Attributions enregistrées (${pageTotal})</h2>
                                    <p class="admin-panel-subtitle">Les attributions spécifiques à un événement prévalent sur la priorité globale.</p>
                                </div>
                                <a class="button button-primary admin-btn-sm" href="${ctx}/admin/priorities/new"><svg class="admin-icon" aria-hidden="true"><use href="#admin-icon-plus" /></svg>Attribuer</a>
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
                                                            <details class="admin-action-menu">
                                                                <summary class="button client-secondary admin-btn-sm" aria-label="Actions">
                                                                    <svg class="admin-icon" aria-hidden="true"><use href="#admin-icon-more" /></svg>
                                                                </summary>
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
