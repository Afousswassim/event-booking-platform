# syntax=docker/dockerfile:1

# ==============================================================================
# Stage 1: Build Evently WAR & fetch MySQL/MariaDB JDBC driver with Maven / JDK 21
# ==============================================================================
FROM maven:3.9.9-eclipse-temurin-21 AS builder

WORKDIR /build

# Resolve dependencies first for better Docker layer caching
COPY pom.xml .
RUN mvn -B -ntp dependency:go-offline || true

# Copy application sources and package WAR
# Tests run in CI/local (pass --build-arg SKIP_TESTS=false to run them during build)
COPY src ./src
ARG SKIP_TESTS=true
RUN mvn -B -ntp package -DskipTests=${SKIP_TESTS}

# Fetch JDBC driver compatible with external MySQL 8+ and MariaDB 10+/11+
ARG MYSQL_CONNECTOR_VERSION=8.3.0
RUN mvn -B -ntp dependency:copy \
    -Dartifact=com.mysql:mysql-connector-j:${MYSQL_CONNECTOR_VERSION} \
    -DoutputDirectory=/build/jdbc \
    -Dmdep.stripVersion=false

# ==============================================================================
# Stage 2: WildFly 41 (JDK 21) tuned for Render Free (512 MB RAM / 0.1 CPU)
# ==============================================================================
FROM quay.io/wildfly/wildfly:41.0.1.Final-jdk21 AS runtime

ARG MYSQL_CONNECTOR_VERSION=8.3.0
ENV JBOSS_HOME=/opt/jboss/wildfly \
    PORT=8080 \
    APP_TIMEZONE=Africa/Casablanca \
    EVENTLY_DISABLE_SMTP=false

USER root

# Install MySQL/MariaDB JDBC driver as a WildFly module (matches local com.mysql module)
COPY --from=builder /build/jdbc/mysql-connector-j-${MYSQL_CONNECTOR_VERSION}.jar \
     ${JBOSS_HOME}/modules/system/layers/base/com/mysql/main/mysql-connector-j-${MYSQL_CONNECTOR_VERSION}.jar
RUN printf '%s\n' \
    '<?xml version="1.0" encoding="UTF-8"?>' \
    '<module xmlns="urn:jboss:module:1.9" name="com.mysql">' \
    '    <resources>' \
    "        <resource-root path=\"mysql-connector-j-${MYSQL_CONNECTOR_VERSION}.jar\"/>" \
    '    </resources>' \
    '    <dependencies>' \
    '        <module name="java.logging"/>' \
    '        <module name="java.management"/>' \
    '        <module name="java.naming"/>' \
    '        <module name="java.security.sasl"/>' \
    '        <module name="java.sql"/>' \
    '        <module name="java.transaction.xa"/>' \
    '        <module name="java.xml"/>' \
    '    </dependencies>' \
    '</module>' \
    > ${JBOSS_HOME}/modules/system/layers/base/com/mysql/main/module.xml

# Copy CLI tuning script and container entrypoint (strip possible Windows CRLF)
COPY docker/configure-wildfly.cli /tmp/configure-wildfly.cli
COPY docker/entrypoint.sh /usr/local/bin/evently-entrypoint.sh
RUN sed -i 's/\r$//' /tmp/configure-wildfly.cli /usr/local/bin/evently-entrypoint.sh && \
    chmod 0755 /usr/local/bin/evently-entrypoint.sh

# Configure WildFly offline at build time so the container boots WildFly only once
RUN ${JBOSS_HOME}/bin/jboss-cli.sh --file=/tmp/configure-wildfly.cli && \
    rm -f /tmp/configure-wildfly.cli && \
    rm -rf ${JBOSS_HOME}/standalone/configuration/standalone_xml_history \
           ${JBOSS_HOME}/standalone/log/* \
           ${JBOSS_HOME}/standalone/tmp/* \
           ${JBOSS_HOME}/standalone/data/*

# Deploy Evently at root context (/) for Render URL and health checks
COPY --from=builder /build/target/event-booking-platform.war \
     ${JBOSS_HOME}/standalone/deployments/ROOT.war

# Ensure non-root jboss user owns all modified WildFly directories
RUN chown -R jboss:root \
        ${JBOSS_HOME}/modules/system/layers/base/com/mysql \
        ${JBOSS_HOME}/standalone && \
    chmod -R g+rwX ${JBOSS_HOME}/standalone

USER jboss

EXPOSE 8080

ENTRYPOINT ["/usr/local/bin/evently-entrypoint.sh"]
