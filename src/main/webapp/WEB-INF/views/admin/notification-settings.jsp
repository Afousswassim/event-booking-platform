<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Configuration e-mail" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/admin-head.jspf" %>
</head>
<c:set var="adminSubpage" value="Configuration e-mail" />
<%@ include file="/WEB-INF/views/fragments/admin-layout-start.jspf" %>
        <header class="admin-page-heading">
            <div class="admin-page-heading-inner">
                <div>
                    <h1>Configuration e-mail</h1>
                    <p>Gérez le service d’envoi des confirmations, invitations et rappels Evently.</p>
                </div>
                <div class="action-row">
                    <a class="button client-secondary" href="${ctx}/admin/notifications">Historique</a>
                </div>
            </div>
        </header>

        <div class="admin-main">
            <%@ include file="/WEB-INF/views/fragments/admin-alerts.jspf" %>
            <c:set var="notificationTab" value="settings" />
            <%@ include file="/WEB-INF/views/fragments/admin-notification-nav.jspf" %>

            <section class="admin-panel" aria-labelledby="email-status-title">
                <div class="admin-panel-header">
                    <div>
                        <h2 id="email-status-title">État du service e-mail</h2>
                        <p class="admin-panel-subtitle">Disponibilité du service d’expédition des messages clients.</p>
                    </div>
                    <span class="admin-badge ${providerSummary.brevoConfigured ? 'admin-badge--SENT' : 'admin-badge--FAILED'}">
                        ${providerSummary.brevoConfigured ? 'Disponible' : 'Non configuré'}
                    </span>
                </div>

                <dl class="admin-meta-grid">
                    <div>
                        <dt>Expéditeur</dt>
                        <dd><c:out value="${providerSummary.brevoSender}" /></dd>
                    </div>
                    <div>
                        <dt>Adresse des liens clients</dt>
                        <dd><c:out value="${providerSummary.effectiveBaseUrlOverride}" /></dd>
                    </div>
                </dl>
            </section>

            <section class="admin-panel" aria-labelledby="email-params-title">
                <div class="admin-panel-header">
                    <h2 id="email-params-title">Paramètres d’envoi</h2>
                </div>
                <form method="post" action="${ctx}/admin/notifications">
                    <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                    <input type="hidden" name="action" value="updateSettings">

                    <div class="admin-form-grid">
                        <div class="admin-field">
                            <label for="notif-retries">Tentatives d’envoi en cas d’échec</label>
                            <input id="notif-retries" class="admin-input" type="number" name="maxRetryAttempts"
                                   min="1" max="10" required value="${settings.maxRetryAttempts}">
                            <p class="admin-field-hint">Nombre de relances automatiques avant abandon.</p>
                        </div>
                        <div class="admin-field">
                            <label for="notif-base-url">Adresse du site utilisée dans les e-mails</label>
                            <input id="notif-base-url" class="admin-input" type="url" name="baseUrl"
                                   maxlength="255" value="<c:out value='${settings.baseUrl}' />" required>
                        </div>
                    </div>

                    <div class="admin-rule-actions">
                        <button class="button button-primary" type="submit">Enregistrer</button>
                    </div>
                </form>

                <details class="admin-advanced-details">
                    <summary>Paramètres avancés</summary>
                    <div class="admin-advanced-body">
                        <dl class="admin-meta-grid">
                            <div>
                                <dt>Prestataire d’envoi</dt>
                                <dd>Brevo</dd>
                            </div>
                            <div>
                                <dt>Calendrier de relance</dt>
                                <dd>Immédiat, puis +1 min, +5 min et +15 min</dd>
                            </div>
                            <div>
                                <dt>Sécurité</dt>
                                <dd>Les identifiants du prestataire sont protégés côté serveur et ne sont jamais affichés ni stockés en base.</dd>
                            </div>
                        </dl>
                        <form method="post" action="${ctx}/admin/notifications" style="margin-top:.85rem;">
                            <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                            <input type="hidden" name="action" value="runCycle">
                            <input type="hidden" name="returnTo" value="settings">
                            <button class="button client-secondary admin-btn-sm" type="submit">Traiter manuellement la file d’envoi</button>
                        </form>
                    </div>
                </details>
            </section>
        </div>
<%@ include file="/WEB-INF/views/fragments/admin-layout-end.jspf" %>
</html>
