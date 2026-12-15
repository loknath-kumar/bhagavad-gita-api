# Bhagavad Gita — API

Spring Boot 4 (Java 21) + PostgreSQL backend for the Bhagavad Gita reading and listening companion.
Sibling repos: `bhagavad-gita-app` (Expo Android app) and `bhagavad-gita-web` (Next.js site).

## Phase 1 scope

- Serves the scripture: 18 chapters, 701 verses, Sanskrit, transliteration, word meanings and
  translations by 7 translators (defaults: Swami Ramsukhdas for Hindi, Swami Sivananda for English).
- `GET /api/v1/edition` is the one-shot download the app makes on first launch, then keeps offline.
- The schema already includes users, preferences, progress, bookmarks, favorites, collections, notes and
  history, keyed by the stable verse id (`BG2.47`) with `updated_at` / `deleted_at` for offline sync.
  The account and sync endpoints arrive in Phase 2.

## API

| Method | Path | Notes |
| --- | --- | --- |
| GET | `/api/v1/edition` | Whole edition, default translations. Weak ETag + `If-None-Match`, gzip (~280 KB). |
| GET | `/api/v1/chapters` | All chapters with summaries and verse counts. |
| GET | `/api/v1/chapters/{n}` | One chapter. |
| GET | `/api/v1/chapters/{n}/verses` | Verses of a chapter, with every translation. |
| GET | `/api/v1/verses/{id}` | One verse by stable id, e.g. `BG2.47`, with every translation. |
| GET | `/api/v1/verses/daily?date=YYYY-MM-DD` | Verse of the day (same formula as the app; default today in Asia/Kolkata). |
| GET | `/api/v1/search?q=&scope=all\|sanskrit\|hindi\|english&limit=` | Reference (`2.47`) and accent-insensitive text search. |

OpenAPI: `/v3/api-docs`, Swagger UI: `/docs`. Health: `/actuator/health`.

## Content

`src/main/resources/content/gita-gita/` holds unmodified copies of the public-domain
[gita/gita](https://github.com/gita/gita) data files (The Unlicense). On startup, if the database has no
verses, `ContentImporter` loads them. Sanskrit, transliteration and word meanings are stored exactly as
published (surrounding whitespace trimmed); translations lose their leading `।।2.47।।` number.
Confirm translation rights with each publisher before a commercial release.

## Run locally

```bash
docker compose up            # PostgreSQL + API on http://localhost:8080
# or, with your own PostgreSQL:
DATABASE_URL=jdbc:postgresql://localhost:5432/gita DATABASE_USERNAME=gita DATABASE_PASSWORD=gita ./mvnw spring-boot:run
```

Configuration (environment variables): `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `PORT`,
`CORS_ORIGINS` (comma-separated web origins, default `http://localhost:3000`).

## Test

```bash
./mvnw verify                # starts PostgreSQL with Testcontainers (needs Docker)
TEST_DATABASE_URL=jdbc:postgresql://localhost:5432/gita_test ./mvnw test   # or use an existing empty database
```
