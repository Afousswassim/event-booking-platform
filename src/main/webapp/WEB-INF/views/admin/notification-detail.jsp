<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Notification NOTIF-${notif.id}" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
    <link rel="stylesheet" href="${ctx}/css/admin.css?v=7">
</head>
<body class="site-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="client-hero admin-hero">
            <div class="site-container client-hero-content">
                <div>
                    <p class="site-kicker">Notification NOTIF-${notif.id} · <c:out value="${notif.channelLabel}" /> · <c:out value="${notif.modeCode}" /></p>
                    <h1><c:out value="${not empty notif.subject ? notif.subject : notif.typeLabel}" /></h1>
                    <p>Destinataire : <c:out value="${notif.recipient}" /> · <c:out value="${notif.referenceCode}" /></p>
                </div>
                <div class="action-row">
                    <a class="button client-secondary" href="${ctx}/admin/notifications">Toutes les notifications</a>
                    <c:if test="${notif.statusCode eq 'SIMULATED'}">
                        <a class="button button-primary" href="${ctx}/admin/notifications/demo">Boîte démo</a>
                    </c:if>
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
                            <a href="${ctx}/admin/notifications">Notifications</a>
                            <span aria-hidden="true">/</span>
                            <span aria-current="page">NOTIF-${notif.id}</span>
                        </nav>

                        <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>

                        <section class="admin-panel" aria-labelledby="notif-meta-title">
                            <div class="admin-panel-header">
                                <h2 id="notif-meta-title">Cycle &amp; traçabilité</h2>
                                <span class="admin-badge admin-badge--${notif.statusCode}"><c:out value="${notif.statusLabel}" /></span>
                            </div>

                            <dl class="admin-meta-grid">
                                <div><dt>Type</dt><dd><c:out value="${notif.typeLabel}" /></dd></div>
                                <div><dt>Canal</dt><dd><c:out value="${notif.channelLabel}" /></dd></div>
                                <div><dt>Mode initial</dt><dd><c:out value="${notif.initialModeLabel}" /></dd></div>
                                <div><dt>Mode dernière tentative</dt><dd><c:out value="${notif.modeLabel}" /></dd></div>
                                <div><dt>Destinataire</dt><dd><c:out value="${notif.recipient}" /> <c:if test="${not empty notif.recipientName}">(<c:out value="${notif.recipientName}" />)</c:if></dd></div>
                                <div><dt>Créée le</dt><dd><c:out value="${notif.createdAt}" /></dd></div>
                                <div><dt>Traitée le</dt><dd><c:out value="${not empty notif.sentAt ? notif.sentAt : '—'}" /></dd></div>
                                <div><dt>Tentatives</dt><dd>${notif.attempts} / ${notif.maxAttempts}</dd></div>
                                <div><dt>Prochaine tentative</dt><dd><c:out value="${not empty notif.nextRetryAt ? notif.nextRetryAt : '—'}" /></dd></div>
                                <div><dt>ID fournisseur</dt><dd><code><c:out value="${not empty notif.providerMessageId ? notif.providerMessageId : '—'}" /></code></dd></div>
                                <div>
                                    <dt>Éléments liés</dt>
                                    <dd>
                                        <c:if test="${notif.eventId gt 0}"><a class="client-link" href="${ctx}/admin/events/${notif.eventId}">Événement #${notif.eventId}</a> </c:if>
                                        <c:if test="${notif.reservationId gt 0}"><a class="client-link" href="${ctx}/admin/reservations/${notif.reservationId}">EVT-${notif.reservationId}</a> </c:if>
                                        <c:if test="${notif.invitationId gt 0}"><a class="client-link" href="${ctx}/admin/invitations/${notif.invitationId}">INV-${notif.invitationId}</a> </c:if>
                                        <c:if test="${notif.cancellationRequestId gt 0}"><a class="client-link" href="${ctx}/admin/cancellations/${notif.cancellationRequestId}">ANN-${notif.cancellationRequestId}</a></c:if>
                                    </dd>
                                </div>
                            </dl>

                            <c:if test="${not empty notif.lastError}">
                                <div class="admin-warn-box" style="margin-top:1rem;">
                                    <strong>Dernière information technique / justification :</strong> <c:out value="${notif.lastError}" />
                                </div>
                            </c:if>

                            <div class="action-row" style="margin-top:1.15rem;padding-top:1rem;border-top:1px solid var(--client-border);">
                                <c:if test="${canRetry}">
                                    <form method="post" action="${ctx}/admin/notifications">
                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                        <input type="hidden" name="action" value="retry">
                                        <input type="hidden" name="id" value="${notif.id}">
                                        <button class="button button-primary" type="submit">Relancer l’envoi</button>
                                    </form>
                                </c:if>
                                <c:if test="${needsConfirmResend}">
                                    <form method="post" action="${ctx}/admin/notifications" style="display:flex;gap:.75rem;align-items:center;flex-wrap:wrap;">
                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                        <input type="hidden" name="action" value="retry">
                                        <input type="hidden" name="id" value="${notif.id}">
                                        <label class="admin-check">
                                            <input type="checkbox" name="confirmResend" value="yes" required>
                                            <span>Confirmer le ré-envoi explicite</span>
                                        </label>
                                        <button class="button client-secondary" type="submit">Ré-envoyer</button>
                                    </form>
                                </c:if>
                                <c:if test="${canCancel}">
                                    <form method="post" action="${ctx}/admin/notifications">
                                        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                        <input type="hidden" name="action" value="cancel">
                                        <input type="hidden" name="id" value="${notif.id}">
                                        <button class="button admin-btn-warning" type="submit">Annuler l’envoi</button>
                                    </form>
                                </c:if>
                            </div>
                        </section>

                        <section class="admin-panel" aria-labelledby="notif-content-title">
                            <h2 id="notif-content-title">Contenu généré</h2>
                            <c:choose>
                                <c:when test="${notif.channelCode eq 'SMS'}">
                                    <div class="notif-sms-phone">
                                        <div class="notif-sms-header">
                                            <span>Evently SMS</span>
                                            <span><c:out value="${notif.recipient}" /></span>
                                        </div>
                                        <div class="notif-sms-bubble"><c:out value="${textContent}" /></div>
                                        <div class="notif-sms-meta">
                                            <span>${notif.charCount} caractère(s)</span>
                                            <span>${notif.smsSegments} segment(s)</span>
                                        </div>
                                    </div>
                                </c:when>
                                <c:otherwise>
                                    <div class="notif-demo-grid">
                                        <div>
                                            <h3>Aperçu HTML</h3>
                                            <iframe class="notif-email-frame" sandbox="" title="Aperçu e-mail Evently"
                                                    srcdoc="<c:out value='${htmlContent}' />"></iframe>
                                        </div>
                                        <div>
                                            <h3>Version texte brut</h3>
                                            <pre class="notif-pre"><c:out value="${textContent}" /></pre>
                                        </div>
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
