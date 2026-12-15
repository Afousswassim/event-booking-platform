<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}" />
<c:set var="pageTitle" value="Accès interdit" />
<!doctype html>
<html lang="fr">
<head>
    <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
    <link rel="stylesheet" href="${ctx}/css/client.css">
</head>
<body class="site-page">
    <%@ include file="/WEB-INF/views/fragments/header.jspf" %>
    <main id="main-content">
        <header class="client-hero">
            <div class="site-container client-hero-content">
                <div>
                    <p class="site-kicker">Erreur 403 · Accès refusé</p>
                    <h1>Accès réservé.</h1>
                    <p>Votre compte ne dispose pas des autorisations nécessaires pour consulter cette page.</p>
                </div>
            </div>
        </header>

        <div class="client-surface">
            <div class="site-container client-content">
                <section class="client-empty" aria-labelledby="forbidden-title">
                    <h2 id="forbidden-title" style="margin: 0 0 .5rem; font-size: 1.45rem; letter-spacing: -.03em;">
                        Vous n’êtes pas autorisé à accéder à cet espace.
                    </h2>
                    <p>
                        Cette section est réservée à un autre profil utilisateur. Retournez vers votre espace autorisé ou explorez le catalogue public d’Evently.
                    </p>
                    <div class="action-row" style="margin-top: 1.25rem;">
                        <c:choose>
                            <c:when test="${not empty forbiddenHomePath}">
                                <a class="button button-primary" href="${ctx}${forbiddenHomePath}">Retour à mon espace</a>
                            </c:when>
                            <c:otherwise>
                                <a class="button button-primary" href="${ctx}/">Retour à l’accueil</a>
                            </c:otherwise>
                        </c:choose>
                        <a class="button client-secondary" href="${ctx}/events#catalogue">Explorer les événements</a>
                    </div>
                </section>
            </div>
        </div>
    </main>
    <%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
