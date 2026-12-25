#!/bin/sh
set -eu

# ------------------------------------------------------------------------------
# 1. Dynamic Render port
# ------------------------------------------------------------------------------
PORT="${PORT:-8080}"
export PORT

# ------------------------------------------------------------------------------
# 2. External persistent MySQL/MariaDB database configuration
# ------------------------------------------------------------------------------
if [ -n "${DB_JDBC_URL:-}" ]; then
    # Bundled driver is MySQL Connector/J, which handles MySQL 8+ and MariaDB 10+/11+
    case "${DB_JDBC_URL}" in
        jdbc:mariadb://*)
            echo "[evently] Rewriting jdbc:mariadb:// URL to jdbc:mysql:// for bundled MySQL Connector/J driver." >&2
            DB_JDBC_URL="jdbc:mysql://${DB_JDBC_URL#jdbc:mariadb://}"
            ;;
    esac
    export DB_JDBC_URL
elif [ -n "${DB_HOST:-}" ]; then
    DB_PORT="${DB_PORT:-3306}"
    DB_NAME="${DB_NAME:-event_booking}"
    DB_TIMEZONE="${DB_TIMEZONE:-Africa/Casablanca}"
    if [ -n "${DB_SSL_MODE:-}" ]; then
        SSL_MODE="${DB_SSL_MODE}"
    elif [ "${RENDER:-false}" = "true" ]; then
        SSL_MODE="REQUIRED"
    else
        SSL_MODE="PREFERRED"
    fi
    DB_JDBC_URL="jdbc:mysql://${DB_HOST}:${DB_PORT}/${DB_NAME}?sslMode=${SSL_MODE}&allowPublicKeyRetrieval=true&serverTimezone=${DB_TIMEZONE}&characterEncoding=UTF-8"
    export DB_JDBC_URL
else
    echo "[evently] ERROR: Missing database configuration. Set DB_JDBC_URL (or DB_HOST, DB_PORT, DB_NAME, DB_USER, DB_PASSWORD)." >&2
    exit 1
fi

if [ -z "${DB_USER:-}" ]; then
    echo "[evently] WARNING: DB_USER is empty; connecting with an empty username will likely fail on external databases." >&2
fi
export DB_USER="${DB_USER:-}"
export DB_PASSWORD="${DB_PASSWORD:-}"

# ------------------------------------------------------------------------------
# 3. Public base URL override (Railway / Render automatic URL if EVENTLY_BASE_URL unset)
# ------------------------------------------------------------------------------
if [ -z "${EVENTLY_BASE_URL:-}" ]; then
    if [ -n "${RAILWAY_STATIC_URL:-}" ]; then
        export EVENTLY_BASE_URL="${RAILWAY_STATIC_URL%/}"
    elif [ -n "${RAILWAY_PUBLIC_DOMAIN:-}" ]; then
        case "${RAILWAY_PUBLIC_DOMAIN}" in
            http://*|https://*) export EVENTLY_BASE_URL="${RAILWAY_PUBLIC_DOMAIN%/}" ;;
            *) export EVENTLY_BASE_URL="https://${RAILWAY_PUBLIC_DOMAIN%/}" ;;
        esac
    elif [ -n "${RENDER_EXTERNAL_URL:-}" ]; then
        export EVENTLY_BASE_URL="${RENDER_EXTERNAL_URL%/}"
    fi
fi

# ------------------------------------------------------------------------------
# 4. SMTP handling (outbound TCP 25, 465, 587 blocked on Render Free / Railway)
#    EVENTLY_DISABLE_SMTP=true only disables SMTP and preserves Brevo HTTPS API.
# ------------------------------------------------------------------------------
if [ "${EVENTLY_DISABLE_SMTP:-false}" = "true" ]; then
    echo "[evently] EVENTLY_DISABLE_SMTP=true: SMTP env vars cleared (Brevo HTTPS API remains active if EMAIL_PROVIDER=BREVO)." >&2
    unset SMTP_HOST SMTP_USERNAME SMTP_PASSWORD SMTP_JNDI_NAME
elif [ "${EMAIL_PROVIDER:-}" != "BREVO" ] && [ "${RENDER:-false}" = "true" ] && [ -n "${SMTP_HOST:-}" ]; then
    EFFECTIVE_SMTP_PORT="${SMTP_PORT:-587}"
    case "${EFFECTIVE_SMTP_PORT}" in
        25|465|587)
            echo "[evently] WARNING: Render Free blocks outbound SMTP ports 25, 465 and 587 (configured: ${SMTP_HOST}:${EFFECTIVE_SMTP_PORT})." >&2
            echo "[evently] Use EMAIL_PROVIDER=BREVO (HTTPS 443), DEMO mode, or set EVENTLY_DISABLE_SMTP=true." >&2
            ;;
    esac
fi

# ------------------------------------------------------------------------------
# 5. JVM tuning for 512 MB RAM / 0.1 CPU container
# ------------------------------------------------------------------------------
APP_TIMEZONE="${APP_TIMEZONE:-Africa/Casablanca}"
export JAVA_OPTS="${JAVA_OPTS:--Xms128m -Xmx256m -XX:MaxMetaspaceSize=128m -XX:ReservedCodeCacheSize=48m -Xss256k -XX:+UseSerialGC -XX:ActiveProcessorCount=1 -XX:+ExitOnOutOfMemoryError -Djava.awt.headless=true -Djava.net.preferIPv4Stack=true -Djava.util.concurrent.ForkJoinPool.common.parallelism=1 -Duser.timezone=${APP_TIMEZONE} -Djboss.as.management.blocking.timeout=600 -Djboss.modules.system.pkgs=org.jboss.byteman}"

echo "[evently] Starting WildFly 41 on 0.0.0.0:${PORT} (DB configured via EventBookingDS, TZ=${APP_TIMEZONE})"
exec "${JBOSS_HOME}/bin/standalone.sh" \
    -b 0.0.0.0 \
    -bmanagement 127.0.0.1 \
    -Djboss.http.port="${PORT}"
