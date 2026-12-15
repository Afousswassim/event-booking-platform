<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Valider un billet" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
    <link rel="stylesheet" href="${ctx}/css/admin.css">
</head>
<body class="site-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="client-hero admin-hero">
            <div class="site-container client-hero-content">
                <div>
                    <p class="site-kicker">Contrôle d’entrée</p>
                    <h1>Valider un billet.</h1>
                    <p>Saisissez ou scannez le code unique du billet (en ligne ou guichet) pour enregistrer l’entrée.</p>
                </div>
                <a class="button button-outline" href="${ctx}/agent">Tableau de bord</a>
            </div>
        </header>

        <div class="client-surface">
            <div class="site-container admin-content">
                <div class="admin-shell">
                    <%@ include file="/WEB-INF/views/fragments/agent-sidebar.jspf" %>

                    <div class="admin-main">
                        <section class="admin-panel" aria-labelledby="ticket-title">
                            <div class="admin-panel-header">
                                <div>
                                    <h2 id="ticket-title">Validation par code unique</h2>
                                    <p class="admin-panel-subtitle">Un billet déjà utilisé ou annulé est automatiquement refusé.</p>
                                </div>
                            </div>

                            <c:if test="${ticketSuccess}">
                                <div class="admin-alert admin-alert-success" style="margin-bottom: 1rem;" role="status">
                                    <span>
                                        Le billet <code class="admin-code"><c:out value="${validatedCode}" /></code> a été validé.
                                        <c:if test="${not empty validatedEvent}">
                                            (<c:out value="${validatedRef}" /> · <c:out value="${validatedEvent}" /> — <c:out value="${validatedBeneficiary}" />)
                                        </c:if>
                                    </span>
                                </div>
                            </c:if>
                            <c:if test="${not empty ticketError}">
                                <div class="admin-alert admin-alert-error" style="margin-bottom: 1rem;" role="alert">
                                    <span><c:out value="${ticketError}" /></span>
                                </div>
                            </c:if>

                            <form class="admin-toolbar" method="post" action="${ctx}/agent/tickets">
                                <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}' />">
                                <div class="admin-field admin-field--wide">
                                    <label for="ticket-code">Code du billet</label>
                                    <input id="ticket-code" class="admin-input" name="code" maxlength="100" required autocomplete="off"
                                           spellcheck="false" placeholder="Collez ou scannez le code UUID du billet…">
                                </div>
                                <div class="admin-toolbar-actions">
                                    <button class="button button-primary" type="submit">Valider le billet</button>
                                </div>
                            </form>
                        </section>
                    </div>
                </div>
            </div>
        </div>
    </main>
    <%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
