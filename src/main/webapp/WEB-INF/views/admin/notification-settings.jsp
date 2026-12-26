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
                    <p class="admin-page-kicker">Configuration technique · API HTTPS Brevo</p>
                    <h1>Configuration e-mail</h1>
                    <p>Gérez les paramètres d’envoi réel des e-mails via l’API HTTPS Brevo, sans jamais stocker de clé API en base de données.</p>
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

                        <section class="admin-panel">
                            <h2>Paramètres d’envoi et reprises</h2>
                            <form method="post" action="${ctx}/admin/notifications">
                                <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                <input type="hidden" name="action" value="updateSettings">

                                <div class="admin-form-grid">
                                    <div class="admin-field">
                                        <label for="notif-retries">Nombre maximal de tentatives</label>
                                        <input id="notif-retries" class="admin-input" type="number" name="maxRetryAttempts"
                                               min="1" max="10" required value="${settings.maxRetryAttempts}">
                                        <p class="admin-field-hint">Paliers : immédiat, +1 min, +5 min, +15 min.</p>
                                    </div>
                                    <div class="admin-field admin-field--wide">
                                        <label for="notif-base-url">URL de base fiable pour les liens des e-mails</label>
                                        <input id="notif-base-url" class="admin-input" type="url" name="baseUrl"
                                               maxlength="255" value="<c:out value='${settings.baseUrl}' />" required>
                                    </div>
                                </div>

                                <div class="action-row" style="margin-top:1rem;">
                                    <button class="button button-primary" type="submit">Enregistrer la configuration</button>
                                </div>
                            </form>

                            <form method="post" action="${ctx}/admin/notifications" style="margin-top:.85rem;">
                                <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                <input type="hidden" name="action" value="runCycle">
                                <input type="hidden" name="returnTo" value="settings">
                                <button class="button client-secondary" type="submit">Exécuter maintenant un cycle (rappels + file d’envoi)</button>
                            </form>
                        </section>

                        <section class="admin-panel">
                            <h2>État du fournisseur Brevo (aucun secret affiché)</h2>
                            <div class="admin-rule-group">
                                <h3>API HTTPS Brevo</h3>
                                <dl class="admin-meta-grid">
                                    <div>
                                        <dt>Statut</dt>
                                        <dd>
                                            <span class="admin-badge ${providerSummary.brevoConfigured ? 'admin-badge--SENT' : 'admin-badge--FAILED'}">
                                                ${providerSummary.brevoConfigured ? 'Configuré' : 'Non configuré'}
                                            </span>
                                        </dd>
                                    </div>
                                    <div><dt>Expéditeur Brevo</dt><dd><c:out value="${providerSummary.brevoSender}" /></dd></div>
                                    <div><dt>URL publique effective</dt><dd><c:out value="${providerSummary.effectiveBaseUrlOverride}" /></dd></div>
                                </dl>
                                <p class="admin-field-hint" style="margin-top:.75rem;">
                                    Variables serveur requises : <code>EMAIL_PROVIDER=BREVO</code>, <code>BREVO_API_KEY</code>,
                                    <code>BREVO_SENDER_EMAIL</code>, <code>BREVO_SENDER_NAME</code>.
                                </p>
                            </div>
                        </section>
                    </div>
<%@ include file="/WEB-INF/views/fragments/admin-layout-end.jspf" %>
</html>
