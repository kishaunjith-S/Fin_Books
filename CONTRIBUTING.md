# Contributing to Fin_Books

Thanks for taking an interest. Fin_Books is a learning and portfolio project, but bug reports, ideas and pull requests are welcome.

## Before you start

- **Found a bug?** Open an issue with what you did, what you expected and what happened instead. Screenshots and the `X-Request-Id` header of a failed request help a lot.
- **Want to add a feature?** Open an issue first, so we can agree on the approach before you write code.
- **Found a security problem?** Please do not open a public issue. Use GitHub's private "Report a vulnerability" button on the repository's Security tab instead.

## Getting it running

Follow [docs/development.md](docs/development.md): PostgreSQL 18, Java 21 and Node 24 locally, or Docker for the whole stack. The backend tests run on a throwaway PostgreSQL in Docker (Testcontainers).

## Finding your way around

[docs/codebase-guide.md](docs/codebase-guide.md) maps the repository: which document answers which question, where the code for each feature lives, and the steps for common changes. If you work with an AI coding agent, point it at [AGENTS.md](AGENTS.md).

## Making a change

1. Fork the repository and create a branch from `main` (`feat/short-name`, `fix/short-name`).
2. Follow [PROJECT_GUIDELINES.md](PROJECT_GUIDELINES.md). The ones most often missed:
   - money is `BigDecimal` (`NUMERIC(15,2)` in the database), never `double`
   - every query on business data filters by the organization, which comes from the logged-in user, never from the request
   - every schema change is a new Flyway migration; applied migrations are never edited
   - DTOs at the API boundary, constructor injection, no Lombok
   - in the frontend, colours come from the theme variables (`bg-surface`, `text-slate-*`, `brand-*`), not hex values, so dark mode keeps working ([ADR 016](docs/decisions/016-themes-and-design-system.md))
3. Add tests for what you change. Each test should say what behaviour it protects.
4. Run the checks before you push:

   ```bash
   cd backend && ./mvnw test            # backend tests (needs Docker; .\mvnw.cmd test on Windows)
   cd frontend && npm run lint && npm test && npm run build
   ```

5. Use [Conventional Commits](https://www.conventionalcommits.org/) (`feat:`, `fix:`, `docs:`, `test:`, `refactor:`, `chore:`), one logical change per commit.
6. Open a pull request that says what changed, why, and how you checked it. CI must pass before it can be merged.

## Bigger decisions

A change that affects the architecture (a new dependency, a new module, a different way of storing data) gets a short decision record in [docs/decisions/](docs/decisions/), following the existing ones.

## Never commit

`.env` files, passwords, JWT secrets, `node_modules/`, `target/` or `dist/`. CI fails if a `.env` file is tracked.

## Licence

By contributing you agree that your contribution is released under the project's [MIT License](LICENSE).
