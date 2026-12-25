<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="${empty event ? 'Événement introuvable' : event.title}" />
<!doctype html>
<html lang="fr">
<head><%@ include file="/WEB-INF/views/fragments/head.jspf" %></head>
<body class="site-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main class="site-container detail-page" id="main-content">
        <a class="text-link" href="${ctx}/events#catalogue">← Tous les événements</a>
        <c:choose>
            <c:when test="${empty event}">
                <section class="empty-state"><h1>Événement introuvable.</h1><p>Cet événement n’est pas disponible dans le catalogue.</p></section>
            </c:when>
            <c:otherwise>
                <article class="event-detail">
                    <img src="${ctx}/images/${event.image}" alt="" width="752" height="540">
                    <div class="detail-copy">
                        <p class="site-kicker">
                            <c:out value="${event.category}" />
                            <c:if test="${not empty clientPriorityCode and clientPriorityCode ne 'STANDARD'}">
                                · <span style="display:inline-block;padding:.18rem .55rem;border-radius:999px;font-size:.78rem;font-weight:700;background:${clientPriorityCode eq 'VIP' ? '#F7CB7A' : '#5145E8'};color:${clientPriorityCode eq 'VIP' ? '#0B1029' : '#FFFFFF'};">Statut <c:out value="${clientPriorityLabel}" /></span>
                            </c:if>
                        </p>
                        <h1><c:out value="${event.title}" /></h1>
                        <dl class="event-facts">
                            <div><dt>Date et heure</dt><dd><time datetime="${event.start}"><c:out value="${event.date}" /> à <c:out value="${event.time}" /></time></dd></div>
                            <div><dt>Lieu</dt><dd><c:out value="${event.venue}" /></dd></div>
                            <div><dt>Tarif</dt><dd><c:out value="${event.price}" /></dd></div>
                        </dl>
                        <c:if test="${not empty event.description}"><p class="event-description"><c:out value="${event.description}" /></p></c:if>
                        <c:choose>
                            <c:when test="${bookingAllowed and sessionScope.userRole eq 'CLIENT'}">
                                <div class="action-row"><a class="button button-primary" href="${ctx}/my-reservations?eventId=${event.id}">Réserver</a></div>
                                <p class="site-muted" style="margin-top:.65rem;font-size:.9rem;">
                                    Maximum ${maxTicketsPerReservation} ${maxTicketsPerReservation eq 1 ? 'billet' : 'billets'} par réservation
                                    (${availablePlaces} ${availablePlaces eq 1 ? 'place accessible' : 'places accessibles'}<c:if test="${not empty quotaState and quotaState.quotasActive}"> · dont ${quotaState.publicRemaining} publique(s), ${quotaState.protectedPriorityRemaining} Prioritaire, ${quotaState.protectedVipRemaining} VIP</c:if>).
                                </p>
                            </c:when>
                            <c:when test="${bookingAllowed and empty sessionScope.authUser}">
                                <div class="action-row"><a class="button button-primary" href="${ctx}/login?eventId=${event.id}">Réserver</a></div>
                                <p class="site-muted" style="margin-top:.65rem;font-size:.9rem;">
                                    Maximum ${maxTicketsPerReservation} ${maxTicketsPerReservation eq 1 ? 'billet' : 'billets'} par réservation
                                    (${availablePlaces} ${availablePlaces eq 1 ? 'place publique disponible' : 'places publiques disponibles'}<c:if test="${not empty quotaState and quotaState.quotasActive and quotaState.protectedTotalRemaining gt 0}"> · ${quotaState.protectedTotalRemaining} place(s) protégée(s) VIP/Prioritaire</c:if>).
                                </p>
                            </c:when>
                            <c:when test="${not empty bookingUnavailableReason}">
                                <p role="status"><c:out value="${bookingUnavailableReason}" /></p>
                                <c:if test="${empty sessionScope.authUser and not empty quotaState and quotaState.quotasActive and quotaState.publicRemaining eq 0 and quotaState.protectedTotalRemaining gt 0}">
                                    <p class="site-muted" style="margin-top:.4rem;font-size:.9rem;">Vous disposez d’un statut VIP ou Prioritaire ? <a class="text-link" href="${ctx}/login?eventId=${event.id}">Connectez-vous pour accéder aux places réservées</a>.</p>
                                </c:if>
                            </c:when>
                        </c:choose>
                    </div>
                </article>
            </c:otherwise>
        </c:choose>
    </main>
    <%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
