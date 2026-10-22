# Multi-stage build so no local JDK/Maven install is required to build or run the API.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# Import any locally-exported corporate TLS-inspection CA certs (see certs/README.md)
# into the JDK trust store, so Maven can reach Maven Central behind such a proxy.
# The wildcard copy + shopt keeps this a no-op when certs/ is empty (open network, CI).
COPY certs/ /tmp/certs/
RUN if [ -n "$(ls -A /tmp/certs 2>/dev/null)" ]; then \
      for cert in /tmp/certs/*.crt; do \
        name=$(basename "$cert" .crt); \
        keytool -importcert -noprompt -trustcacerts \
          -alias "$name" -file "$cert" \
          -keystore "$JAVA_HOME/lib/security/cacerts" -storepass changeit; \
      done; \
    fi

COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app

# Same corporate TLS-inspection CA import as the build stage above, but for the actual
# runtime JVM's own trust store — needed the moment the running application makes its own
# outbound HTTPS call (e.g. com.aeroops.feed.opensky's OpenSky Network client), as opposed
# to Maven's build-time dependency downloads, which only needed the build stage's import.
# Confirmed live: without this, the container could still reach the internet (TCP/DNS were
# fine), but the JVM's TLS handshake failed with "unable to find valid certification path
# to requested target" — a trust-store problem, not a network reachability one. No-op when
# certs/ is empty, same as the build stage.
COPY certs/ /tmp/certs/
RUN if [ -n "$(ls -A /tmp/certs 2>/dev/null)" ]; then \
      for cert in /tmp/certs/*.crt; do \
        name=$(basename "$cert" .crt); \
        keytool -importcert -noprompt -trustcacerts \
          -alias "$name" -file "$cert" \
          -keystore "$JAVA_HOME/lib/security/cacerts" -storepass changeit; \
      done; \
    fi && rm -rf /tmp/certs

COPY --from=build /build/target/api-*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
