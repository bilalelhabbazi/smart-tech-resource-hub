-- =====================================================================
-- Smart Tech Resource Hub — schéma principal (PostgreSQL 16)
-- =====================================================================
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE EXTENSION IF NOT EXISTS unaccent;

-- Recherche plein texte (config 'simple' + unaccent : FR/EN sans stemming agressif)
CREATE OR REPLACE FUNCTION sth_unaccent(text) RETURNS text
    LANGUAGE sql IMMUTABLE PARALLEL SAFE STRICT AS $$ SELECT public.unaccent('public.unaccent', $1) $$;

CREATE OR REPLACE FUNCTION fts_match(doc text, q text) RETURNS boolean
    LANGUAGE sql IMMUTABLE PARALLEL SAFE AS
$$ SELECT to_tsvector('simple', sth_unaccent(coalesce(doc, ''))) @@ plainto_tsquery('simple', sth_unaccent(coalesce(q, ''))) $$;

-- ------------------------------------------------------------ utilisateurs
CREATE TABLE roles (
    id   SMALLSERIAL PRIMARY KEY,
    name VARCHAR(30) NOT NULL UNIQUE
);
INSERT INTO roles (name) VALUES ('USER'), ('ADMIN');

CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    email         VARCHAR(190) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    display_name  VARCHAR(120) NOT NULL,
    role_id       SMALLINT     NOT NULL REFERENCES roles (id),
    enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    last_login_at TIMESTAMPTZ
);

CREATE TABLE password_reset_tokens (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash VARCHAR(100) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ  NOT NULL,
    used       BOOLEAN      NOT NULL DEFAULT FALSE
);

-- ------------------------------------------------------------ taxonomie
CREATE TABLE categories (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(100) NOT NULL UNIQUE,
    slug        VARCHAR(120) NOT NULL UNIQUE,
    description TEXT
);

CREATE TABLE technologies (
    id   BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    slug VARCHAR(120) NOT NULL UNIQUE
);

CREATE TABLE sources (
    id               BIGSERIAL PRIMARY KEY,
    name             VARCHAR(100) NOT NULL UNIQUE,
    kind             VARCHAR(20)  NOT NULL DEFAULT 'MANUAL',   -- MANUAL | API
    connector        VARCHAR(40),                              -- GITHUB | YOUTUBE | STACKEXCHANGE
    base_url         VARCHAR(500),
    enabled          BOOLEAN      NOT NULL DEFAULT TRUE,
    sync_query       VARCHAR(500),
    sync_interval_h  INT          NOT NULL DEFAULT 24,
    daily_quota      INT          NOT NULL DEFAULT 100,
    auto_approve     BOOLEAN      NOT NULL DEFAULT FALSE,
    last_sync_at     TIMESTAMPTZ,
    terms_url        VARCHAR(500)
);

CREATE TABLE user_preferences (
    user_id         BIGINT PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    level           VARCHAR(20),
    goals           TEXT,
    onboarding_done BOOLEAN NOT NULL DEFAULT FALSE,
    tracking_opt_in BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE TABLE user_preferred_languages (
    user_id  BIGINT      NOT NULL REFERENCES user_preferences (user_id) ON DELETE CASCADE,
    language VARCHAR(10) NOT NULL,
    PRIMARY KEY (user_id, language)
);
CREATE TABLE user_preferred_technologies (
    user_id       BIGINT NOT NULL REFERENCES user_preferences (user_id) ON DELETE CASCADE,
    technology_id BIGINT NOT NULL REFERENCES technologies (id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, technology_id)
);

-- ------------------------------------------------------------ ressources
CREATE TABLE resources (
    id                 BIGSERIAL PRIMARY KEY,
    source_id          BIGINT REFERENCES sources (id),
    external_id        VARCHAR(200),
    title              VARCHAR(300)  NOT NULL,
    description        TEXT,
    canonical_url      VARCHAR(1000) NOT NULL UNIQUE,
    embed_url          VARCHAR(1000),
    thumbnail_url      VARCHAR(1000),
    resource_type      VARCHAR(30)   NOT NULL,
    category_id        BIGINT REFERENCES categories (id),
    level              VARCHAR(20),
    language           VARCHAR(10),
    estimated_duration INT,                     -- minutes
    author             VARCHAR(200),
    publisher          VARCHAR(200),
    published_at       DATE,
    license            VARCHAR(120),
    license_status     VARCHAR(30)   NOT NULL DEFAULT 'TO_VERIFY',
    attribution        VARCHAR(500),
    usage_notes        TEXT,
    status             VARCHAR(30)   NOT NULL DEFAULT 'PENDING_REVIEW',
    collected_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    last_checked_at    TIMESTAMPTZ,
    created_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uq_resource_source_external UNIQUE (source_id, external_id)
);
CREATE INDEX idx_resources_status ON resources (status);
CREATE INDEX idx_resources_type ON resources (resource_type);
CREATE INDEX idx_resources_category ON resources (category_id);
CREATE INDEX idx_resources_title_trgm ON resources USING gin (title gin_trgm_ops);
CREATE INDEX idx_resources_fts ON resources
    USING gin (to_tsvector('simple', sth_unaccent(coalesce(title, '') || ' ' || coalesce(description, ''))));

CREATE TABLE resource_technologies (
    resource_id   BIGINT NOT NULL REFERENCES resources (id) ON DELETE CASCADE,
    technology_id BIGINT NOT NULL REFERENCES technologies (id) ON DELETE CASCADE,
    PRIMARY KEY (resource_id, technology_id)
);
CREATE TABLE resource_tags (
    resource_id BIGINT      NOT NULL REFERENCES resources (id) ON DELETE CASCADE,
    tag         VARCHAR(60) NOT NULL,
    PRIMARY KEY (resource_id, tag)
);

-- ------------------------------------------------------------ interactions
CREATE TABLE favorites (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    resource_id BIGINT      NOT NULL REFERENCES resources (id) ON DELETE CASCADE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (user_id, resource_id)
);

CREATE TABLE ratings (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    resource_id BIGINT      NOT NULL REFERENCES resources (id) ON DELETE CASCADE,
    score       SMALLINT    NOT NULL CHECK (score BETWEEN 1 AND 5),
    comment     VARCHAR(2000),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (user_id, resource_id)
);

CREATE TABLE resource_progress (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    resource_id BIGINT      NOT NULL REFERENCES resources (id) ON DELETE CASCADE,
    status      VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS',
    percent     SMALLINT    NOT NULL DEFAULT 0 CHECK (percent BETWEEN 0 AND 100),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (user_id, resource_id)
);

CREATE TABLE searches (
    id            BIGSERIAL PRIMARY KEY,
    user_id       BIGINT REFERENCES users (id) ON DELETE SET NULL,
    session_id    VARCHAR(64),
    query         VARCHAR(300),
    filters       VARCHAR(1000),
    results_count INT,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_searches_created ON searches (created_at);

CREATE TABLE user_events (
    id            BIGSERIAL PRIMARY KEY,
    event_id      UUID        NOT NULL UNIQUE,              -- idempotence (rejeu Kafka)
    user_id       BIGINT REFERENCES users (id) ON DELETE CASCADE,
    session_id    VARCHAR(64),
    resource_id   BIGINT REFERENCES resources (id) ON DELETE CASCADE,
    event_type    VARCHAR(30) NOT NULL,
    slot          VARCHAR(30),
    request_id    UUID,
    model_name    VARCHAR(60),
    model_version VARCHAR(40),
    position      INT,
    dwell_ms      BIGINT,
    value         DOUBLE PRECISION,
    metadata      VARCHAR(2000),
    synthetic     BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_events_user_created ON user_events (user_id, created_at);
CREATE INDEX idx_events_resource_created ON user_events (resource_id, created_at);
CREATE INDEX idx_events_type_created ON user_events (event_type, created_at);

CREATE TABLE recommendation_impressions (
    id            BIGSERIAL PRIMARY KEY,
    request_id    UUID        NOT NULL UNIQUE,
    user_id       BIGINT REFERENCES users (id) ON DELETE CASCADE,
    session_id    VARCHAR(64),
    slot          VARCHAR(30) NOT NULL,
    mode          VARCHAR(20) NOT NULL,
    model_name    VARCHAR(60) NOT NULL,
    model_version VARCHAR(40),
    fallback      BOOLEAN     NOT NULL DEFAULT FALSE,
    resource_ids  VARCHAR(2000) NOT NULL,                   -- liste ordonnée affichée
    latency_ms    INT,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_impressions_created ON recommendation_impressions (created_at);

CREATE TABLE recommendation_clicks (
    id          BIGSERIAL PRIMARY KEY,
    request_id  UUID        NOT NULL REFERENCES recommendation_impressions (request_id) ON DELETE CASCADE,
    user_id     BIGINT REFERENCES users (id) ON DELETE CASCADE,
    resource_id BIGINT      NOT NULL REFERENCES resources (id) ON DELETE CASCADE,
    position    INT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ------------------------------------------------------------ ML / pilotage
CREATE TABLE model_versions (
    id             BIGSERIAL PRIMARY KEY,
    model_name     VARCHAR(60)  NOT NULL,          -- content | popularity | trending | item_cf | als | hybrid
    version        VARCHAR(40)  NOT NULL,
    status         VARCHAR(20)  NOT NULL DEFAULT 'CANDIDATE', -- CANDIDATE | VALIDATED | REJECTED | ARCHIVED
    is_default     BOOLEAN      NOT NULL DEFAULT FALSE,
    trained_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    params         TEXT,
    metrics        TEXT,
    mlflow_run_id  VARCHAR(64),
    artifact_path  VARCHAR(500),
    data_snapshot  VARCHAR(200),
    n_users        INT,
    n_items        INT,
    n_interactions INT,
    passes_gate    BOOLEAN      NOT NULL DEFAULT FALSE,
    validated_by   VARCHAR(190),
    validated_at   TIMESTAMPTZ,
    notes          TEXT,
    UNIQUE (model_name, version)
);

CREATE TABLE model_evaluations (
    id               BIGSERIAL PRIMARY KEY,
    model_version_id BIGINT      NOT NULL REFERENCES model_versions (id) ON DELETE CASCADE,
    k                INT         NOT NULL,
    precision_at_k   DOUBLE PRECISION,
    recall_at_k      DOUBLE PRECISION,
    ndcg_at_k        DOUBLE PRECISION,
    map_at_k         DOUBLE PRECISION,
    mrr              DOUBLE PRECISION,
    coverage         DOUBLE PRECISION,
    diversity        DOUBLE PRECISION,
    novelty          DOUBLE PRECISION,
    n_eval_users     INT,
    split_at         TIMESTAMPTZ,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE recommendation_configs (
    slot              VARCHAR(30) PRIMARY KEY,   -- FOR_YOU | SIMILAR | POPULAR | TRENDING | BY_TECHNOLOGY | NEW | CONTINUE
    mode              VARCHAR(20) NOT NULL DEFAULT 'DEFAULT',
    model_name        VARCHAR(60) NOT NULL,
    model_version     VARCHAR(40),
    default_model     VARCHAR(60) NOT NULL,
    top_n             INT         NOT NULL DEFAULT 12,
    weights           VARCHAR(1000),           -- JSON : {"content":0.5,"collab":0.3,"popularity":0.2}
    time_window_days  INT         NOT NULL DEFAULT 30,
    diversity         DOUBLE PRECISION NOT NULL DEFAULT 0.3,
    freshness         DOUBLE PRECISION NOT NULL DEFAULT 0.1,
    min_score         DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    exclude_seen_days INT         NOT NULL DEFAULT 7,
    updated_by        VARCHAR(190),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE recommendation_config_history (
    id         BIGSERIAL PRIMARY KEY,
    slot       VARCHAR(30)  NOT NULL,
    changed_by VARCHAR(190) NOT NULL,
    changed_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    old_config TEXT,
    new_config TEXT         NOT NULL,
    reason     VARCHAR(500)
);

INSERT INTO recommendation_configs (slot, mode, model_name, default_model, top_n, weights) VALUES
    ('FOR_YOU',       'DEFAULT', 'hybrid',     'content',    12, '{"content":0.55,"collab":0.25,"popularity":0.2}'),
    ('SIMILAR',       'DEFAULT', 'content',    'content',     8, NULL),
    ('POPULAR',       'DEFAULT', 'popularity', 'popularity', 12, NULL),
    ('TRENDING',      'DEFAULT', 'trending',   'trending',   12, NULL),
    ('BY_TECHNOLOGY', 'DEFAULT', 'popularity', 'popularity', 12, NULL),
    ('NEW',           'DEFAULT', 'recency',    'recency',    12, NULL),
    ('CONTINUE',      'DEFAULT', 'progress',   'progress',   12, NULL);

-- ------------------------------------------------------------ ingestion & audit
CREATE TABLE ingestion_jobs (
    id               BIGSERIAL PRIMARY KEY,
    source_id        BIGINT REFERENCES sources (id) ON DELETE SET NULL,
    kind             VARCHAR(20) NOT NULL,      -- CSV | JSON | URL | API_SYNC | LINK_CHECK
    status           VARCHAR(20) NOT NULL,      -- RUNNING | SUCCESS | PARTIAL | FAILED
    dry_run          BOOLEAN     NOT NULL DEFAULT FALSE,
    started_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    finished_at      TIMESTAMPTZ,
    items_found      INT NOT NULL DEFAULT 0,
    items_created    INT NOT NULL DEFAULT 0,
    items_updated    INT NOT NULL DEFAULT 0,
    items_duplicates INT NOT NULL DEFAULT 0,
    items_failed     INT NOT NULL DEFAULT 0,
    log              TEXT,
    triggered_by     VARCHAR(190)
);

CREATE TABLE admin_audit_log (
    id         BIGSERIAL PRIMARY KEY,
    actor      VARCHAR(190) NOT NULL,
    action     VARCHAR(60)  NOT NULL,
    target     VARCHAR(200),
    details    TEXT,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
