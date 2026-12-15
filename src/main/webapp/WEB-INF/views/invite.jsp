<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="${empty event ? 'Invitation' : event.title}" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <meta name="referrer" content="no-referrer">
    <link rel="stylesheet" href="${ctx}/css/booking.css">
    <link rel="stylesheet" href="${ctx}/css/tickets.css">
    <script defer src="${ctx}/js/invite.js"></script>
</head>
<body class="site-page booking-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="booking-hero">
            <div class="site-container hero-copy">
                <nav aria-label="Fil d’Ariane">
                    <a href="${ctx}/">Accueil</a><span aria-hidden="true">/</span>
                    <a href="${ctx}/events#catalogue">Événements</a><span aria-hidden="true">/</span>
                    <span aria-current="page">Invitation privée</span>
                </nav>
                <c:choose>
                    <c:when test="${not empty receipt}">
                        <p class="site-kicker">Invitation confirmée</p>
                        <h1>Votre accès est <em>confirmé !</em></h1>
                    </c:when>
                    <c:when test="${not inviteFound}">
                        <p class="site-kicker">Lien d’invitation</p>
                        <h1>Invitation <em>indisponible.</em></h1>
                    </c:when>
                    <c:otherwise>
                        <p class="site-kicker">Invitation privée Evently · <c:out value="${inviteLabel}" /></p>
                        <h1><c:out value="${event.title}" /></h1>
                        <p><c:out value="${event.category}" /> · <c:out value="${event.date}" /> à <c:out value="${event.time}" /> · <c:out value="${event.venue}" /></p>
                    </c:otherwise>
                </c:choose>
            </div>
        </header>

        <div class="booking-surface">
            <div class="site-container booking-content">
                <c:choose>
                    <c:when test="${not empty receipt}">
                        <section class="booking-card booking-receipt" aria-labelledby="invite-receipt-title">
                            <span class="booking-mark" aria-hidden="true">✓</span>
                            <h2 id="invite-receipt-title"><c:out value="${receipt.title}" /></h2>
                            <p style="margin-top:.25rem; color:#54506a;">Origine : <strong>Invitation</strong> · <c:out value="${receipt.invitationLabel}" /></p>
                            <dl class="booking-totals">
                                <div><dt>Référence</dt><dd>EVT-${receipt.id}</dd></div>
                                <div><dt>Billets générés</dt><dd>${receipt.quantity}</dd></div>
                                <div class="booking-total"><dt>Montant total</dt><dd><c:out value="${receipt.total}" /></dd></div>
                            </dl>

                            <div style="margin: 1.35rem 0; display: grid; gap: .85rem;">
                                <c:forEach var="t" items="${receipt.tickets}">
                                    <article style="display:flex; flex-wrap:wrap; align-items:center; justify-content:space-between; gap:1rem; padding:.9rem 1rem; border:1px solid #e5e0ed; border-radius:12px; background:#fbfaff; text-align:left;">
                                        <div>
                                            <span class="booking-badge">Billet #${t.id}</span>
                                            <p style="margin:.35rem 0 0; font-family:ui-monospace,monospace; font-size:.86rem;"><c:out value="${t.code}" /></p>
                                            <a class="booking-link" href="${ctx}/my-tickets?ticket=${t.id}&amp;reservationId=${receipt.id}">Afficher / imprimer le billet</a>
                                        </div>
                                        <img src="${ctx}/my-tickets?qr=${t.id}" alt="QR code du billet ${t.id}" width="96" height="96"
                                             style="border-radius:8px; border:1px solid #e5e0ed; background:#fff; padding:4px;">
                                    </article>
                                </c:forEach>
                            </div>

                            <div class="action-row">
                                <a class="button button-primary" href="${ctx}/my-tickets?reservationId=${receipt.id}">Voir mes billets <span aria-hidden="true">↗</span></a>
                                <a class="button booking-secondary" href="${ctx}/my-reservations?reservationId=${receipt.id}">Détails de réservation</a>
                                <button type="button" class="button booking-secondary" data-invite-print>Imprimer</button>
                            </div>
                        </section>
                    </c:when>

                    <c:when test="${not inviteFound}">
                        <section class="booking-card booking-receipt">
                            <h2>Invitation introuvable</h2>
                            <p role="alert"><c:out value="${inviteError}" /></p>
                            <div class="action-row">
                                <a class="button button-primary" href="${ctx}/events#catalogue">Explorer le catalogue</a>
                                <a class="button booking-secondary" href="${ctx}/">Retour à l’accueil</a>
                            </div>
                        </section>
                    </c:when>

                    <c:otherwise>
                        <div class="booking-layout">
                            <div class="booking-card booking-form">
                                <c:if test="${not empty inviteError}">
                                    <p class="booking-error" role="alert"><c:out value="${inviteError}" /></p>
                                </c:if>

                                <section class="booking-step" aria-labelledby="invite-event-step">
                                    <div class="booking-step-heading">
                                        <span class="booking-mark" aria-hidden="true">✦</span>
                                        <h2 id="invite-event-step">Détails de l’événement</h2>
                                    </div>

                                    <div class="booking-event">
                                        <img src="${ctx}/images/<c:out value='${event.image}' />" width="96" height="96" alt="">
                                        <div>
                                            <span class="booking-badge"><c:out value="${event.category}" /></span>
                                            <h3><c:out value="${event.title}" /></h3>
                                            <p><c:out value="${event.venue}" /></p>
                                            <p><time datetime="<c:out value='${event.start}' />"><c:out value="${event.date}" /> · <c:out value="${event.time}" /></time></p>
                                        </div>
                                    </div>

                                    <c:if test="${not empty event.description}">
                                        <p style="margin-top:.85rem; white-space:pre-wrap;"><c:out value="${event.description}" /></p>
                                    </c:if>

                                    <div class="booking-ticket">
                                        <div>
                                            <strong>Tarif officiel Evently</strong>
                                            <p>L’invitation donne accès à la réservation au tarif indiqué.</p>
                                        </div>
                                        <strong><c:out value="${unitPrice}" /></strong>
                                    </div>

                                    <dl class="booking-totals" style="margin-top:.85rem;">
                                        <div><dt>Statut du lien</dt><dd><c:out value="${inviteStatusLabel}" /></dd></div>
                                        <div><dt>Validité jusqu’au</dt><dd><c:out value="${inviteExpiresAt}" /></dd></div>
                                        <div><dt>Utilisations restantes</dt><dd>${inviteRemainingUses} / ${inviteMaxUses}</dd></div>
                                        <div><dt>Places accessibles</dt><dd>${event.availablePlaces}<c:if test="${totalRemainingPlaces gt event.availablePlaces}"> (${totalRemainingPlaces} au total avec quotas protégés)</c:if></dd></div>
                                    </dl>
                                </section>

                                <c:choose>
                                    <c:when test="${not bookable}">
                                        <section class="booking-step" style="margin-top:1.25rem; padding-top:1.25rem; border-top:1px solid #e5e0ed;">
                                            <h3>Utilisation impossible pour le moment</h3>
                                            <p style="color:#54506a;">
                                                Une invitation ne garantit pas de place si l’événement est complet, expiré, révoqué ou déjà utilisé par votre compte.
                                            </p>
                                            <div class="action-row" style="margin-top:.85rem;">
                                                <c:if test="${alreadyUsedByClient}">
                                                    <a class="button button-primary" href="${ctx}/my-reservations">Mes réservations</a>
                                                    <a class="button booking-secondary" href="${ctx}/my-tickets">Mes billets</a>
                                                </c:if>
                                                <c:if test="${not alreadyUsedByClient}">
                                                    <a class="button button-primary" href="${ctx}/events#catalogue">Voir les événements</a>
                                                </c:if>
                                            </div>
                                        </section>
                                    </c:when>

                                    <c:when test="${not authenticated}">
                                        <section class="booking-step" style="margin-top:1.25rem; padding-top:1.25rem; border-top:1px solid #e5e0ed;">
                                            <div class="booking-step-heading">
                                                <span class="booking-mark" aria-hidden="true">◎</span>
                                                <h2>Connectez-vous pour utiliser votre invitation</h2>
                                            </div>
                                            <p>
                                                L’ouverture de cette page ne consomme pas votre invitation.
                                                Connectez-vous ou créez votre compte client Evently pour finaliser votre réservation : vous reviendrez automatiquement ici.
                                            </p>
                                            <div class="action-row" style="margin-top:1rem;">
                                                <c:url var="loginInviteUrl" value="/login"><c:param name="invite" value="${inviteToken}" /></c:url>
                                                <c:url var="registerInviteUrl" value="/register"><c:param name="invite" value="${inviteToken}" /></c:url>
                                                <a class="button button-primary" href="<c:out value='${loginInviteUrl}' />">Utiliser mon invitation · Se connecter ↗</a>
                                                <a class="button booking-secondary" href="<c:out value='${registerInviteUrl}' />">Créer un compte client</a>
                                            </div>
                                        </section>
                                    </c:when>

                                    <c:otherwise>
                                        <form id="invite-booking-form" method="post" action="${ctx}/invite/${inviteToken}"
                                              data-unit-cents="${unitCents}" style="margin-top:1.25rem; padding-top:1.25rem; border-top:1px solid #e5e0ed;">
                                            <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                            <input type="hidden" name="checkoutToken" value="<c:out value='${checkoutToken}' />">
                                            <input type="hidden" name="eventId" value="${event.id}">

                                            <section class="booking-step" aria-labelledby="invite-qty-title">
                                                <div class="booking-step-heading">
                                                    <span class="booking-mark" aria-hidden="true">▤</span>
                                                    <h2 id="invite-qty-title">Réserver via votre invitation</h2>
                                                </div>

                                                <dl class="booking-totals" style="margin:.75rem 0;">
                                                    <div><dt>Titulaire</dt><dd><c:out value="${clientName}" /><c:if test="${not empty clientPriorityCode and clientPriorityCode ne 'STANDARD'}"> <span class="booking-badge" style="margin-left:.35rem;background:${clientPriorityCode eq 'VIP' ? '#F7CB7A' : '#5145E8'};color:${clientPriorityCode eq 'VIP' ? '#0B1029' : '#FFFFFF'};"><c:out value="${clientPriorityLabel}" /></span></c:if></dd></div>
                                                    <div><dt>Adresse email</dt><dd><c:out value="${clientEmail}" /></dd></div>
                                                </dl>

                                                <div class="booking-quantity">
                                                    <div>
                                                        <label for="invite-quantity">Nombre de billets</label>
                                                        <p id="invite-limit">Maximum ${maximum} billet(s) autorisé(s)</p>
                                                    </div>
                                                    <div class="booking-stepper">
                                                        <button type="button" data-invite-qty="-1" aria-label="Retirer un billet">−</button>
                                                        <input id="invite-quantity" name="quantity" type="number" inputmode="numeric"
                                                               min="1" max="${maximum}" value="${quantity}" required>
                                                        <button type="button" data-invite-qty="1" aria-label="Ajouter un billet">+</button>
                                                    </div>
                                                </div>

                                                <label class="booking-confirm" style="margin-top:1rem;">
                                                    <input type="checkbox" name="confirmed" value="yes" required>
                                                    <span>Je confirme vouloir utiliser cette invitation (1 utilisation consommée pour mon compte).</span>
                                                </label>

                                                <div class="booking-actions" style="margin-top:1.15rem;">
                                                    <a class="booking-link" href="${ctx}/events/${event.id}">Voir la fiche événement</a>
                                                    <button class="button button-primary" type="submit">Confirmer la réservation ↗</button>
                                                </div>
                                            </section>
                                        </form>
                                    </c:otherwise>
                                </c:choose>
                            </div>

                            <aside class="booking-card booking-summary" aria-label="Récapitulatif de l’invitation">
                                <span class="booking-badge">Invitation · <c:out value="${inviteLabel}" /></span>
                                <h3><c:out value="${event.title}" /></h3>
                                <dl class="booking-totals">
                                    <div><dt>Tarif unitaire</dt><dd><c:out value="${unitPrice}" /></dd></div>
                                    <c:if test="${not empty total}">
                                        <div><dt>Billets sélectionnés</dt><dd id="invite-summary-qty">${quantity}</dd></div>
                                        <div class="booking-total"><dt>Total estimé</dt><dd id="invite-summary-total"><c:out value="${total}" /></dd></div>
                                    </c:if>
                                </dl>
                                <p class="booking-note">
                                    Une seule utilisation est autorisée par compte client. Les réservations confirmées restent soumises à la capacité disponible.
                                </p>
                            </aside>
                        </div>
                    </c:otherwise>
                </c:choose>
            </div>
        </div>
    </main>
    <%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
