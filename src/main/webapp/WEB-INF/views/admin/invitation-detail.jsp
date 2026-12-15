<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Invitation INV-${invitation.id}" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
    <link rel="stylesheet" href="${ctx}/css/admin.css?v=4">
    <script defer src="${ctx}/js/admin.js?v=4"></script>
</head>
<body class="site-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="client-hero admin-hero">
            <div class="site-container client-hero-content">
                <div>
                    <p class="site-kicker">Invitation INV-${invitation.id}</p>
                    <h1><c:out value="${invitation.label}" /></h1>
                    <p><c:out value="${invitation.eventTitle}" /> · <c:out value="${invitation.eventDateTime}" /></p>
                </div>
                <div class="action-row">
                    <a class="button button-primary" href="${ctx}/admin/invitations/new?eventId=${invitation.eventId}">+ Nouvelle pour cet événement</a>
                    <a class="button button-outline" href="${ctx}/admin/invitations">Toutes les invitations</a>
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
                            <a href="${ctx}/admin/invitations">Invitations</a>
                            <span aria-hidden="true">/</span>
                            <span aria-current="page">INV-${invitation.id}</span>
                        </nav>

                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <section class="admin-panel" aria-labelledby="inv-share-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="inv-share-title">Lien de partage sécurisé</h2>
                                    <p class="admin-panel-subtitle">Jeton cryptographique unique — copiez ce lien pour le partager manuellement à vos invités.</p>
                                </div>
                                <span class="admin-badge admin-badge--${invitation.statusCode}"><c:out value="${invitation.statusLabel}" /></span>
                            </div>

                            <div class="admin-copy-row">
                                <label class="visually-hidden" for="inv-share-url">URL du lien d’invitation</label>
                                <input id="inv-share-url" class="admin-input" type="text" readonly value="<c:out value='${invitation.inviteUrl}' />">
                                <button type="button" class="button button-primary" data-copy-invite data-copy-target="inv-share-url">Copier le lien</button>
                                <a class="button client-secondary" href="<c:out value='${invitation.inviteUrl}' />" target="_blank" rel="noopener noreferrer">Ouvrir la page ↗</a>
                            </div>
                        </section>

                        <section class="admin-panel" aria-labelledby="inv-detail-title">
                            <div class="admin-panel-header">
                                <h2 id="inv-detail-title">Informations de l’invitation</h2>
                            </div>

                            <dl class="admin-meta-grid">
                                <div><dt>Libellé</dt><dd><c:out value="${invitation.label}" /></dd></div>
                                <div>
                                    <dt>Événement</dt>
                                    <dd><a class="admin-cell-title" href="${ctx}/admin/events/${invitation.eventId}"><c:out value="${invitation.eventTitle}" /></a></dd>
                                </div>
                                <div><dt>Utilisations</dt><dd>${invitation.usedCount} / ${invitation.maxUses} (${invitation.remainingUses} restante(s))</dd></div>
                                <div><dt>Créée le</dt><dd><c:out value="${invitation.createdAt}" /> · <c:out value="${invitation.creatorName}" /></dd></div>
                                <div><dt>Expire le</dt><dd><c:out value="${invitation.expiresAt}" /></dd></div>
                                <div>
                                    <dt>Révocation</dt>
                                    <dd>
                                        <c:choose>
                                            <c:when test="${not empty invitation.revokedAt}">Révoquée le <c:out value="${invitation.revokedAt}" /></c:when>
                                            <c:otherwise>Non révoquée</c:otherwise>
                                        </c:choose>
                                    </dd>
                                </div>
                            </dl>

                            <div class="action-row" style="margin-top: 1.25rem; padding-top: 1rem; border-top: 1px solid var(--client-border);">
                                <c:if test="${invitation.revocable}">
                                    <form method="post" action="${ctx}/admin/invitations"
                                          data-confirm="Révoquer cette invitation ? Les réservations déjà confirmées resteront conservées.">
                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                        <input type="hidden" name="action" value="revoke">
                                        <input type="hidden" name="id" value="${invitation.id}">
                                        <button class="button admin-btn-warning" type="submit">Révoquer l’invitation</button>
                                    </form>
                                </c:if>
                                <a class="button client-secondary" href="${ctx}/admin/events/${invitation.eventId}">Fiche événement</a>
                            </div>
                        </section>

                        <section class="admin-panel" aria-labelledby="inv-notify-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="inv-notify-title">Envoyer ce lien d’invitation (E-mail / SMS)</h2>
                                    <p class="admin-panel-subtitle">Mode actif : <strong><c:out value="${notifModeLabel}" /></strong> · L’envoi ne consomme aucune utilisation de l’invitation.</p>
                                </div>
                                <a class="button client-secondary admin-btn-sm" href="${ctx}/admin/notifications/demo">Boîte démo</a>
                            </div>

                            <c:choose>
                                <c:when test="${invitation.statusCode ne 'ACTIVE'}">
                                    <div class="admin-warn-box">
                                        Cette invitation est actuellement « <c:out value="${invitation.statusLabel}" /> » : aucun envoi de notification n’est autorisé.
                                    </div>
                                </c:when>
                                <c:when test="${not notifRules.notificationsEnabled or not notifRules.invitationNotifEnabled or (not notifRules.emailNotificationsEnabled and not notifRules.smsNotificationsEnabled)}">
                                    <div class="admin-warn-box">
                                        Les notifications d’invitation ou les canaux E-mail / SMS sont désactivés pour cet événement.
                                        <a class="client-link" href="${ctx}/admin/rules?eventId=${invitation.eventId}">Configurer les règles</a>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div class="admin-grid-2" style="margin-bottom:1.1rem;">
                                        <div class="admin-rule-group">
                                            <h3>Aperçu E-mail (<c:out value="${previewEmailSubject}" />)</h3>
                                            <pre class="notif-pre"><c:out value="${previewEmailText}" /></pre>
                                        </div>
                                        <div class="admin-rule-group">
                                            <h3>Aperçu SMS</h3>
                                            <div class="notif-sms-phone">
                                                <div class="notif-sms-header"><span>Evently SMS</span><span>Aperçu</span></div>
                                                <div class="notif-sms-bubble"><c:out value="${previewSmsText}" /></div>
                                                <div class="notif-sms-meta"><span>${fn:length(previewSmsText)} car.</span><span>Lien sécurisé inclus</span></div>
                                            </div>
                                        </div>
                                    </div>

                                    <form method="post" action="${ctx}/admin/invitations">
                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                        <input type="hidden" name="action" value="sendNotification">
                                        <input type="hidden" name="id" value="${invitation.id}">

                                        <div class="admin-form-grid">
                                            <div class="admin-field">
                                                <label for="inv-send-channel">Canal d’envoi</label>
                                                <select id="inv-send-channel" class="admin-select" name="sendChannel">
                                                    <c:if test="${notifRules.emailNotificationsEnabled}">
                                                        <option value="EMAIL">E-mail uniquement</option>
                                                    </c:if>
                                                    <c:if test="${notifRules.smsNotificationsEnabled}">
                                                        <option value="SMS">SMS uniquement</option>
                                                    </c:if>
                                                    <c:if test="${notifRules.emailNotificationsEnabled and notifRules.smsNotificationsEnabled}">
                                                        <option value="BOTH" selected>E-mail et SMS</option>
                                                    </c:if>
                                                </select>
                                            </div>
                                            <div class="admin-field">
                                                <label for="inv-send-email">Adresse e-mail destinataire</label>
                                                <input id="inv-send-email" class="admin-input" type="email" name="recipientEmail" maxlength="150" placeholder="invite@exemple.ma">
                                            </div>
                                            <div class="admin-field">
                                                <label for="inv-send-phone">Numéro SMS (+212 / E.164)</label>
                                                <input id="inv-send-phone" class="admin-input" type="tel" name="recipientPhone" maxlength="30" placeholder="+212612345678">
                                            </div>
                                            <div class="admin-field admin-field--wide">
                                                <label for="inv-send-note">Message d’accompagnement (facultatif)</label>
                                                <input id="inv-send-note" class="admin-input" name="customNote" maxlength="250" placeholder="Nous avons le plaisir de vous convier à cet événement.">
                                            </div>
                                        </div>
                                        <label class="admin-check" for="inv-send-confirm" style="margin-top:.85rem;">
                                            <input id="inv-send-confirm" type="checkbox" name="confirmed" value="yes" required>
                                            <span>Je confirme l’envoi de ce lien d’invitation aux coordonnées ci-dessus (sans consommer d’utilisation).</span>
                                        </label>
                                        <div class="action-row" style="margin-top:1rem;">
                                            <button class="button button-primary" type="submit">Envoyer l’invitation</button>
                                        </div>
                                    </form>
                                </c:otherwise>
                            </c:choose>
                        </section>

                        <section class="admin-panel" aria-labelledby="inv-res-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="inv-res-title">Réservations générées (${fn:length(reservations)})</h2>
                                    <p class="admin-panel-subtitle">Historique conservé même après expiration ou révocation.</p>
                                </div>
                            </div>

                            <c:choose>
                                <c:when test="${empty reservations}">
                                    <div class="admin-empty">
                                        <h3>Aucune réservation pour le moment</h3>
                                        <p>Les réservations confirmées via ce lien apparaîtront ici.</p>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div class="admin-table-wrap">
                                        <table class="admin-table">
                                            <thead>
                                                <tr>
                                                    <th>Référence</th>
                                                    <th>Client</th>
                                                    <th>Date</th>
                                                    <th>Billets</th>
                                                    <th>Statut</th>
                                                    <th>Action</th>
                                                </tr>
                                            </thead>
                                            <tbody>
                                                <c:forEach var="res" items="${reservations}">
                                                    <tr>
                                                        <td><a class="admin-cell-title" href="${ctx}/admin/reservations/${res.id}">EVT-${res.id}</a></td>
                                                        <td>
                                                            <strong><c:out value="${res.clientName}" /></strong>
                                                            <span class="admin-cell-sub"><c:out value="${res.clientEmail}" /></span>
                                                        </td>
                                                        <td><c:out value="${res.bookedAt}" /></td>
                                                        <td>${res.quantity}</td>
                                                        <td><span class="admin-badge admin-badge--${res.statusCode}"><c:out value="${res.statusLabel}" /></span></td>
                                                        <td><a class="button client-secondary admin-btn-sm" href="${ctx}/admin/reservations/${res.id}">Voir</a></td>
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
