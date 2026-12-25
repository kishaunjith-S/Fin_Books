# The whole app in one image: the React pages and the Spring Boot API, served together.
#
#   docker build -t fin-books .
#
# Three stages; only the last one becomes the image. The first two hold build tools
# (Node, the JDK, Maven) that the running app does not need, so the image stays small
# and has less in it to attack.

# --- 1. Build the React app (frontend/dist) ---
FROM node:26-alpine AS frontend
WORKDIR /app/frontend
# Dependencies first: Docker reuses this layer while package*.json is unchanged,
# so a code change does not download every package again.
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
# Error alerts (ADR 018): the live site's SENTRY_DSN, which Render passes to the build as a build
# argument, is built into the page as VITE_SENTRY_DSN. Empty (no alerts) everywhere else.
# A DSN is not a secret: it only allows sending error reports, and every visitor's browser sees it.
ARG SENTRY_DSN=""
RUN VITE_SENTRY_DSN="$SENTRY_DSN" npm run build

# --- 2. Build the Spring Boot jar, with the React files inside it ---
FROM eclipse-temurin:21-jdk AS backend
WORKDIR /app/backend
COPY backend/mvnw backend/pom.xml ./
COPY backend/.mvn .mvn
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline
COPY backend/src src
# Spring Boot serves whatever is in classpath:/static/ (FrontendConfig).
COPY --from=frontend /app/frontend/dist src/main/resources/static
# The tests run in CI before an image is built; here they would need Docker inside Docker.
RUN ./mvnw -B -q package -DskipTests && cp target/backend-*.jar app.jar
# Unpack the jar here, not in the final stage: a file copied into a layer and deleted in the
# next one still takes space in the image (66 MB here). The JVM reads classes from plain files
# faster than from a jar inside a jar (ADR 015).
RUN java -Djarmode=tools -jar app.jar extract --destination extracted

# --- 3. The image that runs: a Java runtime and the app, nothing else ---
# Alpine, not Ubuntu: the same Eclipse Temurin 21 runtime in about a third of the space
# (ADR 017). The invoice PDFs embed their own fonts, so no system font packages are needed.
FROM eclipse-temurin:21-jre-alpine
# Never run as root: if the app were broken into, the attacker gets a user who owns nothing.
RUN adduser -S -D -H -u 10001 finbooks
WORKDIR /app
# Owned by the app's user as they are copied: a "chown -R" afterwards would store every file
# a second time in a new layer.
COPY --from=backend --chown=finbooks /app/backend/extracted extracted
USER finbooks

# Class Data Sharing for faster starts on a small machine (ADR 015): one practice start saves
# the classes it loaded into app.jsa, and every real start maps that file instead of loading
# and checking each class again. It must be made by the same Java runtime that runs the app,
# so it is made here, in the final stage.
#    The practice start has no database, so it skips everything that would connect to one:
#    Flyway, Hibernate reading the database's details (it is told the dialect instead) and
#    Hibernate's schema check (real starts still run it).
#    spring.context.exit=onRefresh stops it as soon as the application context is ready.
RUN java -XX:ArchiveClassesAtExit=extracted/app.jsa \
      -Dspring.context.exit=onRefresh \
      -Dspring.flyway.enabled=false \
      -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
      -Dspring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
      -Dspring.jpa.hibernate.ddl-auto=none \
      -Dfinbooks.jwt.secret=dHJhaW5pbmctcnVuLW9ubHktbm90LWEtcmVhbC1rZXktMDEyMzQ1Njc4OQ== \
      -jar extracted/app.jar
ENV SPRING_PROFILES_ACTIVE=prod \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
ENTRYPOINT ["java", "-XX:SharedArchiveFile=/app/extracted/app.jsa", "-jar", "/app/extracted/app.jar"]
