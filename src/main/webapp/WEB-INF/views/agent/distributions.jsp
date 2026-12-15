<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Mes distributions au guichet" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
    <link rel="stylesheet" href="${ctx}/css/admin.css">
</head>
<body class="site-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="client-hero admin-hero">
            <div class="site-container client-hero-content">
                <div>
                    <p class="site-kicker">Traçabilité du guichet</p>
                    <h1>Mes distributions.</h1>
                    <p>Consultez l’historique de vos opérations au guichet, accédez aux billets générés et réimprimez les QR Codes.</p>
                </div>
                <a class="button button-primary" href="${ctx}/agent/counter">+ Nouvelle distribution</a>
            </div>
        </header>

        <div class="client-surface">
            <div class="site-container admin-content">
                <div class="admin-shell">
                    <%@ include file="/WEB-INF/views/fragments/agent-sidebar.jspf" %>

                    <div class="admin-main">
                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <section class="admin-panel" aria-label="Filtrer mes distributions">
                            <form class="admin-toolbar" method="get" action="${ctx}/agent/distributions">
                                <div class="admin-field admin-field--wide">
                                    <label for="dist-q">Recherche</label>
                                    <input id="dist-q" class="admin-input" type="search" name="q" maxlength="120"
                                           placeholder="Référence EVT-…, événement ou bénéficiaire…" value="<c:out value='${query}' />">
                                </div>
                                <div class="admin-field">
                                    <label for="dist-event">Événement</label>
                                    <select id="dist-event" class="admin-select" name="eventId">
                                        <option value="">Tous les événements</option>
                                        <c:forEach var="ev" items="${events}">
                                            <option value="${ev.id}" ${selectedEventId eq ev.id ? 'selected' : ''}>
                                                <c:out value="${ev.titre}" />
                                            </option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="dist-status">Statut</label>
                                    <select id="dist-status" class="admin-select" name="statut">
                                        <option value="">Tous les statuts</option>
                                        <option value="CONFIRMEE" ${selectedStatus eq 'CONFIRMEE' ? 'selected' : ''}>Confirmée</option>
                                        <option value="ANNULEE" ${selectedStatus eq 'ANNULEE' ? 'selected' : ''}>Annulée</option>
                                    </select>
                                </div>
                                <div class="admin-field">
                                    <label for="dist-from">Du</label>
                                    <input id="dist-from" class="admin-input" type="date" name="dateFrom" value="<c:out value='${dateFrom}' />">
                                </div>
                                <div class="admin-field">
                                    <label for="dist-to">Au</label>
                                    <input id="dist-to" class="admin-input" type="date" name="dateTo" value="<c:out value='${dateTo}' />">
                                </div>
                                <div class="admin-toolbar-actions">
                                    <button class="button button-primary" type="submit">Filtrer</button>
                                    <a class="button client-secondary" href="${ctx}/agent/distributions">Réinitialiser</a>
                                </div>
                            </form>
                        </section>

                        <section class="admin-panel" aria-labelledby="dist-list-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="dist-list-title">Distributions (${fn:length(distributions)})</h2>
                                    <p class="admin-panel-subtitle">${totalTickets} billet(s) confirmé(s) sur les résultats affichés</p>
                                </div>
                            </div>

                            <c:choose>
                                <c:when test="${empty distributions}">
                                    <div class="admin-empty">
                                        <h3>Aucune distribution trouvée</h3>
                                        <p>Aucune opération ne correspond à vos critères.</p>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div class="admin-table-wrap">
                                        <table class="admin-table">
                                            <thead>
                                                <tr>
                                                    <th>Référence</th>
                                                    <th>Bénéficiaire</th>
                                                    <th>Événement</th>
                                                    <th>Date</th>
                                                    <th>Billets</th>
                                                    <th>Montant</th>
                                                    <th>Statut</th>
                                                    <th>Action</th>
                                                </tr>
                                            </thead>
                                            <tbody>
                                                <c:forEach var="dist" items="${distributions}">
                                                    <tr>
                                                        <td><a class="admin-cell-title" href="${ctx}/agent/distributions/${dist.id}">EVT-${dist.id}</a></td>
                                                        <td>
                                                            <strong><c:out value="${dist.beneficiaryName}" /></strong>
                                                            <span class="admin-cell-sub">
                                                                ${dist.registeredClient ? 'Client inscrit' : 'Sans compte'}
                                                                <c:if test="${not empty dist.beneficiaryEmail}"> · <c:out value="${dist.beneficiaryEmail}" /></c:if>
                                                            </span>
                                                        </td>
                                                        <td>
                                                            <strong><c:out value="${dist.eventTitle}" /></strong>
                                                            <span class="admin-cell-sub"><c:out value="${dist.eventDate}" /> · <c:out value="${dist.eventTime}" /></span>
                                                        </td>
                                                        <td><c:out value="${dist.distributedAt}" /></td>
                                                        <td>${dist.quantity}</td>
                                                        <td><strong><c:out value="${dist.total}" /></strong></td>
                                                        <td><span class="admin-badge admin-badge--${dist.statusCode}"><c:out value="${dist.statusLabel}" /></span></td>
                                                        <td>
                                                            <a class="button client-secondary admin-btn-sm" href="${ctx}/agent/distributions/${dist.id}">Détails &amp; billets</a>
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
