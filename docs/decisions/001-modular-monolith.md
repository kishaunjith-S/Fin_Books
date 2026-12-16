# 001: Modular monolith, not microservices

Date: 2026-12-14 · Status: Accepted

## Context
Fin_Books has many features (customers, invoices, payments, accounting) that share data closely. Recording a payment must update the invoice balance in the same transaction. The team is one developer.

## Decision
Build one Spring Boot application, split into feature packages under `com.finbooks` (`customer`, `invoice`, `payment`, ...). Modules call each other only through services, never through each other's repositories.

## Consequences
- One database transaction can cover several modules; no distributed-transaction problems.
- One thing to build, run, test and deploy.
- Boundaries are kept by convention, not by the network, so code review must watch for modules reaching into each other.
- A module could later be split out into a service if there were a real reason; clean boundaries keep that option open.
