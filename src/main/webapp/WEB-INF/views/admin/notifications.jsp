<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Notifications" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/admin-head.jspf" %>
</head>
<%@ include file="/WEB-INF/views/fragments/admin-layout-start.jspf" %>
        <header class="admin-page-heading">
            <div class="admin-page-heading-inner">
                <div>
                    <h1>Notifications</h1>
                    <p>Envoi réel d’e-mails via Brevo</p>
                </div>
            </div>
        </header>

                    <div class="admin-main">
                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>
                        <c:set var="notificationTab" value="history" />
                        <%@ include file="/WEB-INF/views/fragments/admin-notification-nav.jspf" %>

                        <p class="admin-notification-summary">
                            <a href="${ctx}/admin/notifications?status=PENDING">${kpi.pending} en attente</a>
                            <a href="${ctx}/admin/notifications?status=SENT">${kpi.realSent} envoyées</a>
                            <a href="${ctx}/admin/notifications?status=FAILED">${kpi.failed} en échec</a>
                        </p>

                        <section class="admin-panel" aria-label="Filtres de recherche">
                            <div class="admin-panel-header">
                                <h2>Historique (${fn:length(notifications)})</h2>
                                <form method="post" action="${ctx}/admin/notifications" style="display:inline;">
                                    <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                    <input type="hidden" name="action" value="runCycle">
                                    <button class="button client-secondary admin-btn-sm" type="submit">Traiter la file</button>
                                </form>
                            </div>

                            <form class="admin-toolbar" method="get" action="${ctx}/admin/notifications">
                                <div class="admin-field admin-field--wide">
                                    <label for="notif-q">Recherche</label>
                                    <input id="notif-q" class="admin-input" type="search" name="q" placeholder="EVT-..., INV-..., destinataire ou objet…" value="<c:out value='${query}' />">
                                </div>
                                <div class="admin-field">
                                    <label for="notif-type">Type</label>
                                    <select id="notif-type" class="admin-select" name="type">
                                        <option value="">Tous les types</option>
                                        <c:forEach var="tp" items="${types}">
                                            <option value="${tp.name()}" ${selectedType eq tp.name() ? 'selected' : ''}><c:out value="${tp.label}" /></option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="notif-st">Statut</label>
                                    <select id="notif-st" class="admin-select" name="status">
                                        <option value="">Tous</option>
                                        <c:forEach var="st" items="${statuses}">
                                            <option value="${st.name()}" ${selectedStatus eq st.name() ? 'selected' : ''}><c:out value="${st.label}" /></option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="notif-ev">Événement</label>
                                    <select id="notif-ev" class="admin-select" name="eventId">
                                        <option value="">Tous</option>
                                        <c:forEach var="ev" items="${events}">
                                            <option value="${ev.id}" ${selectedEventId eq ev.id ? 'selected' : ''}><c:out value="${ev.titre}" /></option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="notif-from">Du</label>
                                    <input id="notif-from" class="admin-input" type="date" name="dateFrom" value="<c:out value='${dateFrom}' />">
                                </div>
                                <div class="admin-field">
                                    <label for="notif-to">Au</label>
                                    <input id="notif-to" class="admin-input" type="date" name="dateTo" value="<c:out value='${dateTo}' />">
                                </div>
                                <div class="admin-toolbar-actions">
                                    <button class="button button-primary" type="submit">Filtrer</button>
                                    <a class="button client-secondary" href="${ctx}/admin/notifications">Réinitialiser</a>
                                </div>
                            </form>

                            <c:choose>
                                <c:when test="${empty notifications}">
                                    <div class="admin-empty" style="margin-top:1rem;">
                                        <h3>Aucune notification e-mail correspondante</h3>
                                        <p>Activez les notifications e-mail sur un événement depuis les <a class="client-link" href="${ctx}/admin/rules">règles de gestion</a>.</p>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div class="admin-table-wrap" style="margin-top:1rem;">
                                        <table class="admin-table">
                                            <thead>
                                                <tr>
                                                    <th>Référence</th>
                                                    <th>Type</th>
                                                    <th>Destinataire</th>
                                                    <th>Événement</th>
                                                    <th>Statut</th>
                                                    <th>Tentatives</th>
                                                    <th>Date</th>
                                                    <th>Action</th>
                                                </tr>
                                            </thead>
                                            <tbody>
                                                <c:forEach var="n" items="${notifications}">
                                                    <tr>
                                                        <td>
                                                            <a class="admin-cell-title" href="${ctx}/admin/notifications/${n.id}">NOTIF-${n.id}</a>
                                                            <span class="admin-cell-sub"><c:out value="${n.referenceCode}" /></span>
                                                        </td>
                                                        <td>
                                                            <strong><c:out value="${n.typeLabel}" /></strong>
                                                            <c:if test="${not empty n.subject}"><span class="admin-cell-sub"><c:out value="${n.subject}" /></span></c:if>
                                                        </td>
                                                        <td>
                                                            <strong><c:out value="${n.recipient}" /></strong>
                                                            <c:if test="${not empty n.recipientName}"><span class="admin-cell-sub"><c:out value="${n.recipientName}" /></span></c:if>
                                                        </td>
                                                        <td>
                                                            <c:choose>
                                                                <c:when test="${n.eventId gt 0}">
                                                                    <a class="admin-cell-title" href="${ctx}/admin/events/${n.eventId}"><c:out value="${n.eventTitle}" /></a>
                                                                </c:when>
                                                                <c:otherwise>Global</c:otherwise>
                                                            </c:choose>
                                                        </td>
                                                        <td>
                                                            <span class="admin-badge admin-badge--${n.statusCode}"><c:out value="${n.statusLabel}" /></span>
                                                        </td>
                                                        <td>${n.attempts}/${n.maxAttempts}</td>
                                                        <td>
                                                            <c:choose>
                                                                <c:when test="${not empty n.sentAt}">
                                                                    <span><c:out value="${n.sentAt}" /></span>
                                                                    <span class="admin-cell-sub">Créée : <c:out value="${n.createdAt}" /></span>
                                                                </c:when>
                                                                <c:otherwise>
                                                                    <span><c:out value="${n.createdAt}" /></span>
                                                                </c:otherwise>
                                                            </c:choose>
                                                        </td>
                                                        <td>
                                                            <a class="button client-secondary admin-btn-sm" href="${ctx}/admin/notifications/${n.id}">Inspecter</a>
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
<%@ include file="/WEB-INF/views/fragments/admin-layout-end.jspf" %>
</html>
