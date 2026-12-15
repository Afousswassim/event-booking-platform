<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Mes notifications" />
<c:set var="clientTab" value="notifications" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
    <link rel="stylesheet" href="${ctx}/css/booking.css">
    <link rel="stylesheet" href="${ctx}/css/reservations.css?v=8">
</head>
<body class="site-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="client-hero">
            <div class="site-container client-hero-content">
                <div>
                    <p class="site-kicker">Espace client · Confirmations &amp; alertes (${unreadCount} non lue(s))</p>
                    <h1>Mes notifications</h1>
                    <p>Retrouvez l’historique de vos confirmations e-mail/SMS, rappels d’événements et mises à jour de réservations.</p>
                </div>
                <a class="button button-primary" href="${ctx}/my-reservations">Mes réservations ↗</a>
            </div>
        </header>

        <div class="client-surface">
            <div class="site-container client-content">
                <%@ include file="/WEB-INF/views/fragments/client-nav.jspf" %>

                <c:if test="${not empty clientSuccess}">
                    <p class="client-feedback" role="status"><c:out value="${clientSuccess}" /></p>
                </c:if>
                <c:if test="${not empty clientError}">
                    <p class="client-feedback client-error" role="alert"><c:out value="${clientError}" /></p>
                </c:if>

                <c:choose>
                    <c:when test="${empty notifications}">
                        <div class="client-empty">
                            <h3>Aucune notification pour le moment</h3>
                            <p>Les confirmations et mises à jour liées à vos réservations apparaîtront ici automatiquement.</p>
                            <a class="button button-primary" href="${ctx}/events#catalogue">Explorer les événements</a>
                        </div>
                    </c:when>
                    <c:otherwise>
                        <div class="client-notif-list">
                            <c:forEach var="n" items="${notifications}">
                                <article class="client-notif-card ${not n.read ? 'client-notif-card--unread' : ''}">
                                    <div class="client-notif-badges">
                                        <span class="client-notif-badge client-notif-badge--channel"><c:out value="${n.channelLabel}" /></span>
                                        <span class="client-notif-badge client-notif-badge--type"><c:out value="${n.typeLabel}" /></span>
                                        <c:if test="${not empty n.referenceCode}">
                                            <span class="client-notif-ref"><c:out value="${n.referenceCode}" /></span>
                                        </c:if>
                                        <span class="client-notif-badge ${n.simulated ? 'client-notif-badge--simulated' : 'client-notif-badge--sent'}">
                                            <c:out value="${n.statusLabel}" />
                                        </span>
                                        <c:if test="${not n.read}">
                                            <span class="client-notif-badge client-notif-badge--new">Nouveau</span>
                                        </c:if>
                                    </div>
                                    <h2 class="client-notif-subject"><c:out value="${n.subject}" /></h2>
                                    <p class="client-notif-meta">
                                        <c:if test="${not empty n.eventTitle}"><strong><c:out value="${n.eventTitle}" /></strong> · </c:if>
                                        <c:out value="${n.dateLabel}" />
                                    </p>
                                    <pre class="client-notif-body"><c:out value="${n.summary}" /></pre>
                                    <div class="action-row">
                                        <c:if test="${n.reservationId gt 0}">
                                            <a class="button client-secondary" href="${ctx}/my-reservations?reservationId=${n.reservationId}">Voir ma réservation</a>
                                        </c:if>
                                        <c:if test="${not n.read}">
                                            <form method="post" action="${ctx}/client/notifications">
                                                <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}' />">
                                                <input type="hidden" name="notificationId" value="${n.id}">
                                                <button class="button button-primary" type="submit">Marquer comme lue</button>
                                            </form>
                                        </c:if>
                                    </div>
                                </article>
                            </c:forEach>
                        </div>
                    </c:otherwise>
                </c:choose>
            </div>
        </div>
    </main>
    <%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
