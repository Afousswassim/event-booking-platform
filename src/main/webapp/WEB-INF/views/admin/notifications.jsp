<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Notifications E-mail &amp; SMS" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
    <link rel="stylesheet" href="${ctx}/css/admin.css?v=7">
    <script defer src="${ctx}/js/admin.js?v=7"></script>
</head>
<body class="site-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="client-hero admin-hero">
            <div class="site-container client-hero-content">
                <div>
                    <p class="site-kicker">Administration des notifications · Mode : <c:out value="${activeModeLabel}" /></p>
                    <h1>E-mails, SMS &amp; file Outbox.</h1>
                    <p>Suivez en temps réel les confirmations, rappels automatiques, reprises et messages simulés.</p>
                </div>
                <div class="action-row">
                    <a class="button button-primary" href="${ctx}/admin/notifications/demo">Boîte de démonstration</a>
                    <a class="button button-outline" href="${ctx}/admin/notifications/settings">Paramètres techniques</a>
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
                            <span aria-current="page">Notifications</span>
                        </nav>

                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <section class="admin-kpis" aria-label="Indicateurs des notifications">
                            <article class="admin-kpi">
                                <div class="admin-kpi-top"><span class="admin-kpi-label">En attente</span><span class="admin-kpi-icon admin-kpi-icon--gold">◷</span></div>
                                <div class="admin-kpi-value">${kpi.pending}</div>
                                <p class="admin-kpi-sub">${kpi.emails} e-mail(s) · ${kpi.sms} SMS au total</p>
                            </article>
                            <article class="admin-kpi">
                                <div class="admin-kpi-top"><span class="admin-kpi-label">Envoyées (réel)</span><span class="admin-kpi-icon admin-kpi-icon--violet">✓</span></div>
                                <div class="admin-kpi-value">${kpi.realSent}</div>
                                <p class="admin-kpi-sub">Acceptées/livrées hors simulation</p>
                            </article>
                            <article class="admin-kpi">
                                <div class="admin-kpi-top"><span class="admin-kpi-label">Simulées (démo)</span><span class="admin-kpi-icon admin-kpi-icon--gold">✦</span></div>
                                <div class="admin-kpi-value">${kpi.simulated}</div>
                                <p class="admin-kpi-sub"><a class="client-link" href="${ctx}/admin/notifications/demo">Voir la boîte démo</a></p>
                            </article>
                            <article class="admin-kpi">
                                <div class="admin-kpi-top"><span class="admin-kpi-label">En échec</span><span class="admin-kpi-icon admin-kpi-icon--coral">✕</span></div>
                                <div class="admin-kpi-value">${kpi.failed}</div>
                                <p class="admin-kpi-sub">${kpi.skippedOrCancelled} ignorée(s) / annulée(s)</p>
                            </article>
                        </section>

                        <section class="admin-panel" aria-label="Filtres de recherche">
                            <div class="admin-panel-header">
                                <h2>Historique &amp; file Outbox (${fn:length(notifications)})</h2>
                                <form method="post" action="${ctx}/admin/notifications" style="display:inline;">
                                    <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                    <input type="hidden" name="action" value="runCycle">
                                    <button class="button client-secondary admin-btn-sm" type="submit">Exécuter rappels &amp; file maintenant</button>
                                </form>
                            </div>

                            <form class="admin-toolbar" method="get" action="${ctx}/admin/notifications">
                                <div class="admin-field admin-field--wide">
                                    <label for="notif-q">Recherche</label>
                                    <input id="notif-q" class="admin-input" type="search" name="q" placeholder="EVT-..., INV-..., destinataire ou objet…" value="<c:out value='${query}' />">
                                </div>
                                <div class="admin-field">
                                    <label for="notif-ch">Canal</label>
                                    <select id="notif-ch" class="admin-select" name="channel">
                                        <option value="">Tous</option>
                                        <c:forEach var="ch" items="${channels}">
                                            <option value="${ch.name()}" ${selectedChannel eq ch.name() ? 'selected' : ''}><c:out value="${ch.label}" /></option>
                                        </c:forEach>
                                    </select>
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
                                        <h3>Aucune notification correspondante</h3>
                                        <p>Activez les e-mails ou SMS sur un événement depuis les <a class="client-link" href="${ctx}/admin/rules">règles de gestion</a>.</p>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div class="admin-table-wrap" style="margin-top:1rem;">
                                        <table class="admin-table">
                                            <thead>
                                                <tr>
                                                    <th>Référence</th>
                                                    <th>Canal &amp; Type</th>
                                                    <th>Destinataire</th>
                                                    <th>Événement</th>
                                                    <th>Mode &amp; Statut</th>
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
                                                            <span class="admin-badge admin-badge--${n.channelCode eq 'EMAIL' ? 'ONLINE' : 'GUICHET'}"><c:out value="${n.channelLabel}" /></span>
                                                            <span class="admin-cell-sub"><c:out value="${n.typeLabel}" /></span>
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
                                                            <span class="admin-cell-sub"><c:out value="${n.modeCode}" /></span>
                                                        </td>
                                                        <td>${n.attempts}/${n.maxAttempts}</td>
                                                        <td>
                                                            <span><c:out value="${n.createdAt}" /></span>
                                                            <c:if test="${not empty n.sentAt}"><span class="admin-cell-sub">Traité : <c:out value="${n.sentAt}" /></span></c:if>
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
                </div>
            </div>
        </div>
    </main>
    <%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
