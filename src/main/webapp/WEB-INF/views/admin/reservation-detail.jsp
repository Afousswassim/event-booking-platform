<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Réservation EVT-${reservation.id}" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
    <link rel="stylesheet" href="${ctx}/css/admin.css?v=6">
    <script defer src="${ctx}/js/admin.js?v=6"></script>
</head>
<body class="site-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="client-hero admin-hero">
            <div class="site-container client-hero-content">
                <div>
                    <p class="site-kicker">Suivi administratif</p>
                    <h1>Réservation EVT-${reservation.id}.</h1>
                    <p>Consultez les informations du client, le récapitulatif de l’événement et les billets associés.</p>
                </div>
                <a class="button button-outline" href="${ctx}/admin/reservations">Toutes les réservations</a>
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
                            <a href="${ctx}/admin/reservations">Réservations</a>
                            <span aria-hidden="true">/</span>
                            <span aria-current="page">EVT-${reservation.id}</span>
                        </nav>

                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <div class="admin-grid-2">
                            <section class="admin-panel" aria-labelledby="res-summary-title">
                                <div class="admin-panel-header">
                                    <h2 id="res-summary-title">Informations de réservation</h2>
                                    <span class="admin-badge admin-badge--${reservation.statusCode}"><c:out value="${reservation.statusLabel}" /></span>
                                </div>
                                <dl class="admin-meta-grid" style="grid-template-columns: repeat(2, minmax(0, 1fr));">
                                    <div><dt>Référence</dt><dd>EVT-${reservation.id}</dd></div>
                                    <div><dt>Source</dt><dd><span class="admin-badge ${reservation.sourceCode eq 'INVITATION' ? 'admin-badge--INVITATION' : (reservation.sourceCode eq 'GUICHET' ? 'admin-badge--UTILISE' : 'admin-badge--BROUILLON')}"><c:out value="${reservation.sourceLabel}" /></span></dd></div>
                                    <c:if test="${not empty reservation.agentName}">
                                        <div><dt>Agent responsable</dt><dd><c:out value="${reservation.agentName}" /></dd></div>
                                    </c:if>
                                    <c:if test="${reservation.invitationId gt 0}">
                                        <div>
                                            <dt>Lien d’invitation</dt>
                                            <dd><a class="admin-cell-title" href="${ctx}/admin/invitations/${reservation.invitationId}">INV-${reservation.invitationId} · <c:out value="${reservation.invitationLabel}" /></a></dd>
                                        </div>
                                    </c:if>
                                    <div><dt>Date de réservation</dt><dd><c:out value="${reservation.bookedAt}" /></dd></div>
                                    <div><dt>Quantité</dt><dd>${reservation.quantity} ${reservation.quantity eq 1 ? 'billet' : 'billets'}</dd></div>
                                    <div><dt>Tarif unitaire</dt><dd><c:out value="${reservation.unitPrice}" /></dd></div>
                                    <div><dt>Montant total</dt><dd><c:out value="${reservation.total}" /></dd></div>
                                    <div>
                                        <dt>Priorité enregistrée</dt>
                                        <dd>
                                            <span class="admin-badge admin-badge--${reservation.priorityCode}"><c:out value="${reservation.priorityLabel}" /></span>
                                            <span class="admin-cell-sub"><c:out value="${reservation.prioritySourceLabel}" /></span>
                                        </dd>
                                    </div>
                                    <div>
                                        <dt>Allocation des places</dt>
                                        <dd>${reservation.allocatedVipPlaces} VIP · ${reservation.allocatedPriorityPlaces} Prioritaire · ${reservation.allocatedPublicPlaces} Public</dd>
                                    </div>
                                    <c:if test="${reservation.statusCode eq 'ANNULEE'}">
                                        <div><dt>Annulée le</dt><dd><c:out value="${empty reservation.cancelledAt ? 'Historique' : reservation.cancelledAt}" /><c:if test="${not empty reservation.cancelledByName}"> par <c:out value="${reservation.cancelledByName}" /></c:if></dd></div>
                                        <c:if test="${not empty reservation.cancellationReason}">
                                            <div><dt>Motif enregistré</dt><dd><c:out value="${reservation.cancellationReason}" /></dd></div>
                                        </c:if>
                                    </c:if>
                                    <c:if test="${reservation.cancellationRequestId gt 0}">
                                        <div>
                                            <dt>Suivi d’annulation</dt>
                                            <dd><a class="admin-cell-title" href="${ctx}/admin/cancellations/${reservation.cancellationRequestId}">ANN-${reservation.cancellationRequestId} · <c:out value="${reservation.cancellationStatusLabel}" /></a> (<c:out value="${reservation.refundStatusLabel}" />)</dd>
                                        </div>
                                    </c:if>
                                </dl>
                            </section>

                            <section class="admin-panel" aria-labelledby="client-info-title">
                                <div class="admin-panel-header">
                                    <h2 id="client-info-title">Bénéficiaire &amp; Événement</h2>
                                </div>
                                <dl class="admin-meta-grid" style="grid-template-columns: repeat(2, minmax(0, 1fr));">
                                    <div>
                                        <dt>Bénéficiaire</dt>
                                        <dd>
                                            <c:out value="${reservation.clientName}" />
                                            <span class="admin-cell-sub">${reservation.registeredClient ? 'Client inscrit Evently' : 'Bénéficiaire sans compte'}</span>
                                        </dd>
                                    </div>
                                    <div>
                                        <dt>Coordonnées</dt>
                                        <dd>
                                            <c:if test="${not empty reservation.clientEmail}"><c:out value="${reservation.clientEmail}" /><br></c:if>
                                            <c:if test="${not empty reservation.beneficiaryPhone}"><c:out value="${reservation.beneficiaryPhone}" /></c:if>
                                            <c:if test="${empty reservation.clientEmail and empty reservation.beneficiaryPhone}">Non renseignées</c:if>
                                        </dd>
                                    </div>
                                    <div>
                                        <dt>Événement</dt>
                                        <dd><a class="admin-cell-title" href="${ctx}/admin/events/${reservation.eventId}"><c:out value="${reservation.eventTitle}" /></a></dd>
                                    </div>
                                    <div><dt>Catégorie</dt><dd><c:out value="${reservation.eventCategory}" /></dd></div>
                                    <div><dt>Date de l’événement</dt><dd><c:out value="${reservation.eventDateTime}" /></dd></div>
                                    <div><dt>Lieu</dt><dd><c:out value="${reservation.eventVenue}" /></dd></div>
                                </dl>
                            </section>
                        </div>

                        <section class="admin-panel" aria-labelledby="tickets-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="tickets-title">Billets associés (${fn:length(tickets)})</h2>
                                    <p class="admin-panel-subtitle">Codes uniques générés et état de validation à l’entrée</p>
                                </div>
                            </div>

                            <c:choose>
                                <c:when test="${empty tickets}">
                                    <div class="admin-empty">
                                        <h3>Aucun billet associé</h3>
                                        <p>Aucun billet n’est rattaché à cette réservation.</p>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div class="admin-table-wrap">
                                        <table class="admin-table">
                                            <thead>
                                                <tr>
                                                    <th># Billet</th>
                                                    <th>Code unique</th>
                                                    <th>Statut</th>
                                                    <th>Date d’utilisation</th>
                                                </tr>
                                            </thead>
                                            <tbody>
                                                <c:forEach var="t" items="${tickets}">
                                                    <tr>
                                                        <td>#${t.id}</td>
                                                        <td><code class="admin-code"><c:out value="${t.code}" /></code></td>
                                                        <td><span class="admin-badge admin-badge--${t.statusCode}"><c:out value="${t.statusLabel}" /></span></td>
                                                        <td>
                                                            <c:choose>
                                                                <c:when test="${not empty t.usedAt}"><c:out value="${t.usedAt}" /></c:when>
                                                                <c:otherwise><span class="admin-cell-sub">Non utilisé</span></c:otherwise>
                                                            </c:choose>
                                                        </td>
                                                    </tr>
                                                </c:forEach>
                                            </tbody>
                                        </table>
                                    </div>
                                </c:otherwise>
                            </c:choose>
                        </section>

                        <section class="admin-panel" aria-labelledby="admin-direct-cancel-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="admin-direct-cancel-title">Action administrative d’annulation</h2>
                                    <p class="admin-panel-subtitle">Annulation directe d’une réservation (en ligne, guichet avec ou sans compte, ou invitation) avec traçabilité complète.</p>
                                </div>
                            </div>
                            <c:choose>
                                <c:when test="${reservation.statusCode eq 'ANNULEE'}">
                                    <p class="admin-field-hint">Cette réservation est déjà annulée et ne peut plus être modifiée.</p>
                                </c:when>
                                <c:when test="${hasUsedTickets}">
                                    <div class="admin-alert admin-alert-error" role="status">
                                        <span>Annulation individuelle refusée : au moins un billet associé a déjà été utilisé à l’entrée (UTILISE).</span>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <form class="admin-rule-group" method="post" action="${ctx}/admin/reservations"
                                          data-confirm="Confirmer l’annulation administrative directe de EVT-${reservation.id} ?">
                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                        <input type="hidden" name="action" value="adminCancel">
                                        <input type="hidden" name="id" value="${reservation.id}">
                                        <c:if test="${not standardRuleAllowed}">
                                            <div class="admin-warn-box" role="status">
                                                Règle standard dépassée ou fermée : <c:out value="${standardRuleReason}" />
                                            </div>
                                            <label class="admin-check" for="admin-cancel-override">
                                                <input id="admin-cancel-override" type="checkbox" name="allowOverride" value="true">
                                                <span>Dérogation administrative explicite (tracé dans le dossier d’annulation)</span>
                                            </label>
                                        </c:if>
                                        <div class="admin-field">
                                            <label for="admin-cancel-reason">Motif administratif obligatoire *</label>
                                            <textarea id="admin-cancel-reason" class="admin-textarea" name="reason" maxlength="500" required
                                                      placeholder="Ex. Erreur de saisie au guichet / demande exceptionnelle…"></textarea>
                                        </div>
                                        <label class="admin-check" for="admin-cancel-confirm">
                                            <input id="admin-cancel-confirm" type="checkbox" name="confirmed" value="yes" required>
                                            <span>Je confirme l’annulation de EVT-${reservation.id}, l’invalidation des billets valides et le suivi théorique selon la politique de l’événement.</span>
                                        </label>
                                        <div class="action-row">
                                            <button class="button admin-btn-danger" type="submit">Annuler directement la réservation</button>
                                        </div>
                                    </form>
                                </c:otherwise>
                            </c:choose>
                        </section>

                        <c:if test="${not empty cancellationHistory}">
                            <section class="admin-panel" aria-labelledby="res-cancel-history-title">
                                <div class="admin-panel-header">
                                    <h2 id="res-cancel-history-title">Historique des demandes d’annulation (${fn:length(cancellationHistory)})</h2>
                                </div>
                                <div class="admin-table-wrap">
                                    <table class="admin-table">
                                        <thead>
                                            <tr>
                                                <th>Dossier</th>
                                                <th>Date</th>
                                                <th>Mode</th>
                                                <th>Statut</th>
                                                <th>Remboursement théorique</th>
                                            </tr>
                                        </thead>
                                        <tbody>
                                            <c:forEach var="ch" items="${cancellationHistory}">
                                                <tr>
                                                    <td><a class="admin-cell-title" href="${ctx}/admin/cancellations/${ch.id}">ANN-${ch.id}</a></td>
                                                    <td><c:out value="${ch.createdAt}" /></td>
                                                    <td><c:out value="${ch.modeLabel}" /></td>
                                                    <td><span class="admin-badge admin-badge--${ch.statusCode}"><c:out value="${ch.statusLabel}" /></span></td>
                                                    <td><span class="admin-badge admin-badge--${ch.refundStatusCode}"><c:out value="${ch.refundStatusLabel}" /></span> <c:out value="${ch.refundableAmount}" /></td>
                                                </tr>
                                            </c:forEach>
                                        </tbody>
                                    </table>
                                </div>
                            </section>
                        </c:if>
                    </div>
                </div>
            </div>
        </div>
    </main>
    <%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
