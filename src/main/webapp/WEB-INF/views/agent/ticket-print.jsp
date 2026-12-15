<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Impression billet #${pass.id}" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
    <link rel="stylesheet" href="${ctx}/css/tickets.css">
</head>
<body class="site-page tickets-page ticket-detail-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content" class="client-surface">
        <div class="site-container client-content">
            <a class="client-link ticket-back" href="${ctx}/agent/distributions/${pass.reservationId}">← Retour à la distribution EVT-${pass.reservationId}</a>
            <section class="ticket-detail" aria-labelledby="print-title">
                <header class="ticket-section-title">
                    <h1 id="print-title">Billet guichet #${pass.id}</h1>
                    <div class="action-row ticket-actions">
                        <button class="button button-primary" type="button" onclick="window.print()">Imprimer ce billet</button>
                    </div>
                </header>
                <article class="ticket-pass is-featured" aria-labelledby="single-ticket-title">
                    <div class="ticket-pass-cover">
                        <div class="ticket-pass-heading">
                            <span class="ticket-pass-category"><c:out value="${pass.eventCategory}" /></span>
                            <span class="ticket-reference">EVT-${pass.reservationId}</span>
                            <h3 id="single-ticket-title"><c:out value="${pass.eventTitle}" /></h3>
                            <p><c:out value="${pass.eventDate}" /> · <c:out value="${pass.eventTime}" /></p>
                        </div>
                    </div>
                    <div class="ticket-pass-body">
                        <div class="ticket-pass-info">
                            <span class="ticket-status" data-status="${pass.statusCode}"><c:out value="${pass.statusLabel}" /></span>
                            <p class="ticket-venue"><c:out value="${pass.eventVenue}" /></p>
                            <dl>
                                <div><dt>Bénéficiaire</dt><dd><c:out value="${pass.beneficiaryName}" /></dd></div>
                                <div><dt>Canal</dt><dd>Guichet</dd></div>
                                <div><dt>Code du billet</dt><dd><code class="ticket-code"><c:out value="${pass.code}" /></code></dd></div>
                            </dl>
                        </div>
                        <div class="ticket-pass-qr">
                            <img src="${ctx}/agent/distributions?qr=${pass.id}" alt="QR code du billet ${pass.id}" width="256" height="256">
                        </div>
                    </div>
                </article>
            </section>
        </div>
    </main>
    <%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
