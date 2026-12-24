# The whole app in one image: the React pages and the Spring Boot API, served together.
#
#   docker build -t fin-books .
#
# Three stages; only the last one becomes the image. The first two hold build tools
# (Node, the JDK, Maven) that the running app does not need, so the image stays small
# and has less in it to attack.

# --- 1. Build the React app (frontend/dist) ---
FROM node:24-alpine AS frontend
WORKDIR /app/frontend
# Dependencies first: Docker reuses this layer while package*.json is unchanged,
# so a code change does not download every package again.
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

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

# --- 3. The image that runs: a Java runtime and the jar, nothing else ---
FROM eclipse-temurin:21-jre
# Never run as root: if the app were broken into, the attacker gets a user who owns nothing.
RUN useradd --system --uid 10001 --no-create-home finbooks
WORKDIR /app
COPY --from=backend /app/backend/app.jar app.jar

# Faster starts on a small machine (ADR 015). Two steps, both from Spring Boot's own docs:
# 1. Unpack the jar: the JVM reads classes from plain files faster than from a jar inside a jar.
# 2. Class Data Sharing: one practice start saves the classes it loaded into app.jsa, and every
#    real start maps that file instead of loading and checking each class again.
#    The practice start has no database, so it skips everything that would connect to one:
#    Flyway, Hibernate reading the database's details (it is told the dialect instead) and
#    Hibernate's schema check (real starts still run it).
#    spring.context.exit=onRefresh stops it as soon as the application context is ready.
RUN java -Djarmode=tools -jar app.jar extract --destination extracted && rm app.jar \
 && java -XX:ArchiveClassesAtExit=extracted/app.jsa \
      -Dspring.context.exit=onRefresh \
      -Dspring.flyway.enabled=false \
      -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
      -Dspring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
      -Dspring.jpa.hibernate.ddl-auto=none \
      -Dfinbooks.jwt.secret=dHJhaW5pbmctcnVuLW9ubHktbm90LWEtcmVhbC1rZXktMDEyMzQ1Njc4OQ== \
      -jar extracted/app.jar \
 && chown -R finbooks extracted
USER finbooks
ENV SPRING_PROFILES_ACTIVE=prod \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
ENTRYPOINT ["java", "-XX:SharedArchiveFile=/app/extracted/app.jsa", "-jar", "/app/extracted/app.jar"]
