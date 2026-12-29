# 5thbrain-android

Native Android client replacing 5thbrain-mobile: tutor with voice, learn, library, assessments, flashcards, goals. Source: TotalEducationn/5thbrain-mobile (read-only, Expo app kept as reference).

Stack: Kotlin / Jetpack Compose.

## Rules for every agent working here
- Read `docs/plan.md` first; if it is a stub, write the full plan before spawning any sub-agent.
- One task, one commit on main, green CI. A task is done when its tests exist and pass, not when the code is written.
- Tests: unit on domain code, contract tests against the OpenAPI or protocol, integration against real containers where the service has a database or queue.
- Never talk to another service's database. Cross-service calls are versioned HTTP with a contract.
- No secrets in the repo, in logs or in test fixtures. Read them from the environment.
- Keep modules small: if a file passes ~600 lines it is split before the next task lands.

## Repo-specific rules
- Ktor client generated from the backend OpenAPI
- tutor socket sends the auth frame first and is tested for it
- Room cache layer in place from M1 so offline packs can land later
- baseline profile and macrobenchmark with a stated cold-start budget
- no Google Play Services assumption in core flows

## Context
The platform is a JEE study product rebuilt from the TotalEducationn org repos, which stay read-only as reference.
Product surface: AI tutor over text and voice, question bank with pgvector search, PYQ papers, answer-script
evaluation with AI grading, lessons and roadmap, mastery tracking, SRS flashcards, generated worksheets.
The shared contracts (OpenAPI, socket protocol, error envelope, job model) live in website_backend and are the
only source of truth for shapes.
