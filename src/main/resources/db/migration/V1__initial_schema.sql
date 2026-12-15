-- Bhagavad Gita companion: initial schema.
-- Content tables hold one fixed edition. Personal tables always reference the
-- stable verse id (e.g. 'BG2.47'), never translated text.

-- ---------- Content ----------

CREATE TABLE content_sources (
    id           TEXT PRIMARY KEY,           -- e.g. 'gita-gita'
    name         TEXT NOT NULL,
    url          TEXT,
    license      TEXT NOT NULL,
    notes        TEXT,
    imported_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE chapters (
    number               SMALLINT PRIMARY KEY CHECK (number BETWEEN 1 AND 18),
    name                 TEXT NOT NULL,       -- Devanagari
    name_transliterated  TEXT NOT NULL,
    name_translation     TEXT NOT NULL,
    name_meaning         TEXT,
    summary_en           TEXT,
    summary_hi           TEXT,
    verse_count          SMALLINT NOT NULL
);

CREATE TABLE verses (
    id               TEXT PRIMARY KEY,        -- stable id, 'BG<chapter>.<verse>'
    chapter_number   SMALLINT NOT NULL REFERENCES chapters (number),
    verse_number     SMALLINT NOT NULL,
    sanskrit         TEXT NOT NULL,           -- stored exactly as published
    transliteration  TEXT NOT NULL,
    word_meanings    TEXT,
    source_id        TEXT NOT NULL REFERENCES content_sources (id),
    UNIQUE (chapter_number, verse_number)
);

CREATE TABLE authors (
    id    TEXT PRIMARY KEY,                   -- e.g. 'swami-sivananda'
    name  TEXT NOT NULL
);

CREATE TABLE translations (
    verse_id    TEXT NOT NULL REFERENCES verses (id),
    author_id   TEXT NOT NULL REFERENCES authors (id),
    language    TEXT NOT NULL CHECK (language IN ('hi', 'en')),
    text        TEXT NOT NULL,
    is_default  BOOLEAN NOT NULL DEFAULT false,
    source_id   TEXT NOT NULL REFERENCES content_sources (id),
    PRIMARY KEY (verse_id, author_id, language)
);
CREATE UNIQUE INDEX translations_one_default ON translations (verse_id, language) WHERE is_default;

CREATE TABLE commentaries (
    id          BIGSERIAL PRIMARY KEY,
    verse_id    TEXT NOT NULL REFERENCES verses (id),
    author_id   TEXT NOT NULL REFERENCES authors (id),
    language    TEXT NOT NULL,
    text        TEXT NOT NULL,
    source_id   TEXT NOT NULL REFERENCES content_sources (id)
);

CREATE TABLE audio_assets (
    id                BIGSERIAL PRIMARY KEY,
    verse_id          TEXT NOT NULL REFERENCES verses (id),
    track             TEXT NOT NULL CHECK (track IN ('sa', 'hi', 'en')),
    voice             TEXT NOT NULL,
    url               TEXT NOT NULL,
    duration_ms       INTEGER,
    license           TEXT NOT NULL,
    source_id         TEXT REFERENCES content_sources (id),
    UNIQUE (verse_id, track, voice)
);

-- Full-text-ish search: trigram indexes work for Devanagari and Roman text alike.
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE EXTENSION IF NOT EXISTS unaccent;
CREATE INDEX verses_sanskrit_trgm ON verses USING gin (sanskrit gin_trgm_ops);
CREATE INDEX verses_translit_trgm ON verses USING gin (transliteration gin_trgm_ops);
CREATE INDEX translations_text_trgm ON translations USING gin (text gin_trgm_ops);

-- ---------- Users and personal data (used from Phase 2: accounts and sync) ----------

CREATE TABLE users (
    id             UUID PRIMARY KEY,
    email          TEXT UNIQUE,
    display_name   TEXT,
    password_hash  TEXT,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at     TIMESTAMPTZ
);

CREATE TABLE user_preferences (
    user_id     UUID PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    prefs       JSONB NOT NULL DEFAULT '{}'::jsonb,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Every personal row carries updated_at and deleted_at so devices can sync
-- offline changes (last write wins, deletes kept as tombstones).

CREATE TABLE reading_progress (
    user_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    verse_id    TEXT NOT NULL REFERENCES verses (id),
    read_at     TIMESTAMPTZ NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at  TIMESTAMPTZ,
    PRIMARY KEY (user_id, verse_id)
);

CREATE TABLE reading_history (
    id          BIGSERIAL PRIMARY KEY,
    user_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    verse_id    TEXT NOT NULL REFERENCES verses (id),
    opened_at   TIMESTAMPTZ NOT NULL
);
CREATE INDEX reading_history_user_time ON reading_history (user_id, opened_at DESC);

CREATE TABLE bookmarks (
    user_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    target      TEXT NOT NULL CHECK (target ~ '^(BG\d{1,2}\.\d{1,2}|CH\d{1,2})$'),  -- verse or chapter
    note        TEXT,
    created_at  TIMESTAMPTZ NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at  TIMESTAMPTZ,
    PRIMARY KEY (user_id, target)
);

CREATE TABLE favorites (
    user_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    verse_id    TEXT NOT NULL REFERENCES verses (id),
    created_at  TIMESTAMPTZ NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at  TIMESTAMPTZ,
    PRIMARY KEY (user_id, verse_id)
);

CREATE TABLE collections (
    id           TEXT NOT NULL,               -- client-generated, so offline creates sync cleanly
    user_id      UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name         TEXT NOT NULL,
    description  TEXT,
    created_at   TIMESTAMPTZ NOT NULL,
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at   TIMESTAMPTZ,
    PRIMARY KEY (user_id, id)
);

CREATE TABLE collection_verses (
    user_id        UUID NOT NULL,
    collection_id  TEXT NOT NULL,
    verse_id       TEXT NOT NULL REFERENCES verses (id),
    position       INTEGER NOT NULL,
    added_at       TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (user_id, collection_id, verse_id),
    FOREIGN KEY (user_id, collection_id) REFERENCES collections (user_id, id) ON DELETE CASCADE
);

CREATE TABLE personal_notes (
    user_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    verse_id    TEXT NOT NULL REFERENCES verses (id),
    text        TEXT NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at  TIMESTAMPTZ,
    PRIMARY KEY (user_id, verse_id)
);
