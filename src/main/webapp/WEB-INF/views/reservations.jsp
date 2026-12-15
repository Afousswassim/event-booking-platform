<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Mes réservations" />
<c:set var="clientTab" value="reservations" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
    <link rel="stylesheet" href="${ctx}/css/tickets.css">
    <link rel="stylesheet" href="${ctx}/css/reservations.css">
    <c:if test="${not empty reservations}"><script src="${ctx}/js/reservations.js" defer></script></c:if>
</head>
<body class="site-page tickets-page">
    <%@ include file="fragments/header.jspf" %>
    <main class="client-surface" id="main-content">
        <div class="site-container client-content">
            <%@ include file="fragments/client-nav.jspf" %>
            <nav class="ticket-breadcrumb" aria-label="Fil d’Ariane">
                <a href="${ctx}/client">Espace client</a><span aria-hidden="true">/</span>
                <c:choose>
                    <c:when test="${empty reservationDetail}"><span aria-current="page">Mes réservations</span></c:when>
                    <c:otherwise>
                        <a href="${ctx}/my-reservations">Mes réservations</a><span aria-hidden="true">/</span><span aria-current="page">EVT-${reservationDetail.id}</span>
                    </c:otherwise>
                </c:choose>
            </nav>
            <c:if test="${not empty cancellationSuccess}">
                <p class="client-empty" style="margin-bottom:1rem;background:#e9f8f0;border:1px solid #a7dfc0;color:#166534;padding:.85rem 1.1rem;border-radius:12px;" role="status">
                    <c:out value="${cancellationSuccess}" />
                </p>
            </c:if>
            <c:if test="${not empty cancellationError and empty reservationDetail}">
                <p class="reservation-error" role="alert"><c:out value="${cancellationError}" /></p>
            </c:if>
            <c:choose>
                <c:when test="${not empty reservationDetail}">
                    <section class="reservation-detail" aria-labelledby="reservations-title">
                        <header class="ticket-section-title"><h1 id="reservations-title">Réservation EVT-${reservationDetail.id}</h1></header>
                        <c:if test="${not empty cancellationError}">
                            <p class="reservation-error" role="alert"><c:out value="${cancellationError}" /></p>
                        </c:if>
                        <c:set var="booking" value="${reservationDetail}" />
                        <c:set var="featured" value="${true}" />
                        <%@ include file="fragments/reservation-card.jspf" %>

                        <div class="client-empty reservation-cancellation" style="text-align:left;">
                            <h2 style="margin:0 0 .65rem;font-size:1.05rem;">Conditions d’annulation &amp; suivi théorique</h2>
                            <dl style="display:grid;grid-template-columns:repeat(auto-fit,minmax(13rem,1fr));gap:.65rem 1.15rem;margin:0;">
                                <div><dt style="font-size:.8rem;color:#665e7a;">Mode applicable</dt><dd style="margin:.15rem 0 0;font-weight:700;"><c:out value="${reservationDetail.cancellationModeLabel}" /></dd></div>
                                <div><dt style="font-size:.8rem;color:#665e7a;">Délai limite</dt><dd style="margin:.15rem 0 0;font-weight:700;"><c:out value="${reservationDetail.cancellationDeadline}" /></dd></div>
                                <div><dt style="font-size:.8rem;color:#665e7a;">Politique théorique</dt><dd style="margin:.15rem 0 0;font-weight:700;"><c:out value="${reservationDetail.refundPolicyLabel}" /></dd></div>
                                <div>
                                    <dt style="font-size:.8rem;color:#665e7a;">Montant théoriquement remboursable</dt>
                                    <dd style="margin:.15rem 0 0;font-weight:700;"><c:out value="${reservationDetail.refundablePreview}" /> (${reservationDetail.refundRatePercent} % — suivi administratif)</dd>
                                </div>
                            </dl>
                        </div>

                        <c:if test="${reservationDetail.cancellationStatusCode eq 'PENDING'}">
                            <div class="client-empty reservation-cancellation" style="text-align:left;background:#fffaf0;border:1px solid #f7cb7a;" role="status">
                                <h2 style="margin:0 0 .35rem;font-size:1.05rem;">Demande en attente (ANN-${reservationDetail.cancellationRequestId})</h2>
                                <p style="margin:0 0 .75rem;">
                                    Votre demande du <c:out value="${reservationDetail.cancellationRequestedAt}" /> est en cours d’examen par l’administrateur.
                                    Vos billets restent valides et vos places restent réservées jusqu’à la décision.
                                </p>
                                <form method="post" action="${ctx}/client/cancellations">
                                    <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}' />">
                                    <input type="hidden" name="action" value="withdraw">
                                    <input type="hidden" name="requestId" value="${reservationDetail.cancellationRequestId}">
                                    <input type="hidden" name="reservationId" value="${reservationDetail.id}">
                                    <button type="submit" class="button client-secondary">Retirer ma demande</button>
                                </form>
                            </div>
                        </c:if>

                        <c:if test="${reservationDetail.cancellationStatusCode eq 'REJECTED' and reservationDetail.status ne 'Annulée'}">
                            <div class="client-empty reservation-cancellation" style="text-align:left;background:#fff5f3;border:1px solid #f4856b;" role="status">
                                <h2 style="margin:0 0 .35rem;font-size:1.05rem;">Demande précédente refusée (ANN-${reservationDetail.cancellationRequestId})</h2>
                                <p style="margin:0;">Motif du refus : <strong><c:out value="${reservationDetail.rejectionComment}" /></strong></p>
                            </div>
                        </c:if>

                        <c:if test="${reservationDetail.cancellationStatusCode eq 'EXPIRED' and reservationDetail.status ne 'Annulée'}">
                            <div class="client-empty reservation-cancellation" style="text-align:left;" role="status">
                                <h2 style="margin:0 0 .35rem;font-size:1.05rem;">Demande précédente expirée (ANN-${reservationDetail.cancellationRequestId})</h2>
                                <p style="margin:0;">Cette demande n’était plus traitable selon les règles ou l’état des billets.</p>
                            </div>
                        </c:if>

                        <c:if test="${reservationDetail.status eq 'Annulée' and reservationDetail.cancellationRequestId gt 0}">
                            <div class="client-empty reservation-cancellation" style="text-align:left;" role="status">
                                <h2 style="margin:0 0 .35rem;font-size:1.05rem;">Suivi administratif du remboursement théorique</h2>
                                <p style="margin:0;">
                                    Dossier <strong>ANN-${reservationDetail.cancellationRequestId}</strong> ·
                                    État : <strong><c:out value="${reservationDetail.refundStatusLabel}" /></strong> ·
                                    Montant théorique : <strong><c:out value="${reservationDetail.refundablePreview}" /></strong> sur <c:out value="${reservationDetail.total}" />.
                                </p>
                            </div>
                        </c:if>

                        <c:choose>
                            <c:when test="${reservationDetail.cancellable}">
                                <details class="client-empty reservation-cancellation" style="text-align:left;" ${confirmCancelStep ? 'open' : ''}>
                                    <summary>Annuler ma réservation</summary>
                                    <div style="margin-top:.85rem;display:grid;gap:.85rem;">
                                        <p style="margin:0;">
                                            <strong>Conséquences :</strong>
                                            <c:choose>
                                                <c:when test="${reservationDetail.cancellationModeCode eq 'ADMIN_APPROVAL'}">
                                                    votre demande sera transmise pour validation administrative. Vos billets resteront valides pendant l’attente ; si elle est acceptée, ils seront invalidés et vos places seront libérées.
                                                </c:when>
                                                <c:otherwise>
                                                    la réservation sera immédiatement annulée, vos places seront libérées et les billets ci-dessous deviendront définitivement inutilisables à l’entrée.
                                                </c:otherwise>
                                            </c:choose>
                                            <c:if test="${reservationDetail.sourceCode eq 'INVITATION'}">
                                                L’utilisation consommée de votre lien d’invitation n’est pas réactivée après annulation.
                                            </c:if>
                                        </p>

                                        <div style="padding:.75rem;border-radius:10px;background:#faf8f5;border:1px solid #e5e0ed;">
                                            <p style="margin:0 0 .4rem;font-size:.88rem;font-weight:700;">Billets concernés (${fn:length(detailTickets)}) · Total initial <c:out value="${reservationDetail.total}" /> · Remboursement théorique estimé : <c:out value="${reservationDetail.refundablePreview}" /></p>
                                            <ul style="margin:0;padding-left:1.1rem;font-size:.85rem;color:#54506a;">
                                                <c:forEach var="dt" items="${detailTickets}">
                                                    <li>Billet #${dt.id} (<code><c:out value="${dt.code}" /></code>) — <c:out value="${dt.statusLabel}" /></li>
                                                </c:forEach>
                                            </ul>
                                        </div>

                                        <form method="post" action="${ctx}/client/cancellations" style="display:grid;gap:.75rem;">
                                            <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}' />">
                                            <input type="hidden" name="action" value="request">
                                            <input type="hidden" name="reservationId" value="${reservationDetail.id}">
                                            <div>
                                                <label for="client-cancel-reason" style="display:block;font-weight:700;margin-bottom:.3rem;">
                                                    Motif de l’annulation ${reservationDetail.reasonRequired ? '* (obligatoire)' : '(facultatif)'}
                                                </label>
                                                <textarea id="client-cancel-reason" name="reason" maxlength="500" rows="3"
                                                          style="width:100%;padding:.65rem .75rem;border-radius:10px;border:1px solid #d5cfe3;font:inherit;"
                                                          ${reservationDetail.reasonRequired ? 'required' : ''}
                                                          placeholder="Précisez la raison de votre annulation…"></textarea>
                                            </div>
                                            <label style="display:flex;gap:.55rem;align-items:flex-start;font-size:.9rem;">
                                                <input type="checkbox" name="confirmed" value="yes" required style="margin-top:.2rem;">
                                                <span>Je comprends les conséquences ci-dessus (invalidation des billets valides après confirmation) et je confirme vouloir poursuivre.</span>
                                            </label>
                                            <div class="action-row">
                                                <button type="submit" class="button button-primary">
                                                    ${reservationDetail.cancellationModeCode eq 'ADMIN_APPROVAL' ? 'Soumettre la demande d’annulation' : 'Confirmer l’annulation définitive'}
                                                </button>
                                            </div>
                                        </form>
                                    </div>
                                </details>
                            </c:when>
                            <c:when test="${reservationDetail.group eq 'upcoming' and not empty reservationDetail.cancelReason and reservationDetail.cancellationStatusCode ne 'PENDING'}">
                                <div class="client-empty reservation-cancellation" role="status">
                                    <p><c:out value="${reservationDetail.cancelReason}" /></p>
                                </div>
                            </c:when>
                        </c:choose>
                    </section>
                </c:when>
                <c:otherwise>
                    <header class="ticket-hero">
                        <div>
                            <p class="site-kicker">Your next memories</p>
                            <h1>Vos événements.<br>Vos <em>histoires.</em></h1>
                            <p>Retrouvez vos réservations et préparez votre prochaine expérience.</p>
                        </div>
                        <span class="ticket-hero-symbol" aria-hidden="true">✳</span>
                    </header>
                    <dl class="client-stats ticket-stats" aria-label="Statistiques des réservations">
                        <div><dt>Total des réservations</dt><dd><span aria-hidden="true">▤</span>${fn:length(reservations)}</dd></div>
                        <div><dt>À venir</dt><dd><span aria-hidden="true">✳</span>${upcomingCount}</dd></div>
                        <div><dt>Terminées</dt><dd><span aria-hidden="true">✓</span>${finishedCount}</dd></div>
                        <div><dt>Annulées</dt><dd><span aria-hidden="true">⊘</span>${cancelledCount}</dd></div>
                    </dl>
                    <section aria-labelledby="reservations-title">
                        <header class="ticket-section-title">
                            <div>
                                <p class="site-kicker">Your booking history</p>
                                <h2 id="reservations-title">Mes réservations <span aria-hidden="true">✳</span></h2>
                            </div>
                        </header>
                        <c:choose>
                            <c:when test="${empty reservations}">
                                <div class="client-empty">
                                    <h3>Vos prochaines sorties commencent ici</h3>
                                    <p>Vos réservations apparaîtront ici dès leur confirmation.</p>
                                    <a class="button button-primary" href="${ctx}/events#catalogue">Explorer les événements</a>
                                </div>
                            </c:when>
                            <c:otherwise>
                                <div class="ticket-toolbar reservation-toolbar" hidden>
                                    <div class="ticket-filters" role="group" aria-label="Filtrer les réservations">
                                        <button type="button" data-reservation-filter="upcoming" aria-pressed="${upcomingCount gt 0}">À venir <span>${upcomingCount}</span></button>
                                        <button type="button" data-reservation-filter="finished" aria-pressed="false">Terminées <span>${finishedCount}</span></button>
                                        <button type="button" data-reservation-filter="cancelled" aria-pressed="false">Annulées <span>${cancelledCount}</span></button>
                                        <button type="button" data-reservation-filter="all" aria-pressed="${upcomingCount eq 0}">Toutes <span>${fn:length(reservations)}</span></button>
                                    </div>
                                    <form class="ticket-search" role="search">
                                        <label class="visually-hidden" for="reservation-search">Rechercher par événement ou référence</label>
                                        <input id="reservation-search" type="search" placeholder="Événement, référence…" maxlength="120">
                                        <button type="submit">Rechercher</button>
                                    </form>
                                    <label class="visually-hidden" for="reservation-sort">Trier les réservations</label>
                                    <select id="reservation-sort">
                                        <option value="upcoming">À venir en premier</option>
                                        <option value="recent">Réservées récemment</option>
                                        <option value="event-date">Date d’événement décroissante</option>
                                    </select>
                                </div>
                                <p class="ticket-results" id="reservation-results" role="status" hidden></p>
                                <div class="client-empty" id="reservation-no-match" hidden>
                                    <h3>Aucune réservation ne correspond à votre recherche</h3>
                                    <button class="button client-secondary" type="button" id="reservation-reset">Effacer les filtres</button>
                                </div>
                                <div class="reservation-list" id="reservation-list">
                                    <c:forEach var="booking" items="${reservations}" varStatus="loop">
                                        <c:set var="featured" value="${loop.first}" />
                                        <%@ include file="fragments/reservation-card.jspf" %>
                                        <c:if test="${loop.first}">
                                            <div class="reservation-more" id="reservation-more" ${fn:length(reservations) le 1 ? 'hidden' : ''}>
                                                <h3>Autres réservations</h3><span id="reservation-more-count"></span>
                                            </div>
                                        </c:if>
                                    </c:forEach>
                                </div>
                            </c:otherwise>
                        </c:choose>
                    </section>
                </c:otherwise>
            </c:choose>
        </div>
    </main>
    <%@ include file="fragments/footer.jspf" %>
</body>
</html>
