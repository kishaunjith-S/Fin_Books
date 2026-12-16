# 006: Spring Boot 4.2 instead of 3.5

Date: 2026-12-16 · Status: Accepted

## Context
The original plan named Spring Boot 3.5.x. When the project was created, Spring Initializr offered only 4.0, 4.1 and 4.2.

## Decision
Use Spring Boot 4.2.0 (the default stable release) with Java 21.

## Consequences
- Current and supported, with compatible library versions chosen by the starter parent.
- Some names differ from most tutorials, which still target Boot 3: for example `spring-boot-starter-web` is now `spring-boot-starter-webmvc`, and Flyway needs `spring-boot-starter-flyway`. Underlying versions are newer too (Spring Framework 7, Hibernate 7, Jackson 3, Spring Security 7).
- When a tutorial does not match, check the Boot 4 documentation before copying configuration.
