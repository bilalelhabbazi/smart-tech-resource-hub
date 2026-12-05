-- Agrégat par séance de visionnage (une séance = un chargement du lecteur sur une fiche)
CREATE TABLE video_watch_sessions (
    id               BIGSERIAL PRIMARY KEY,
    watch_session_id UUID        NOT NULL UNIQUE,
    user_id          BIGINT REFERENCES users (id) ON DELETE CASCADE,
    session_id       VARCHAR(64),
    resource_id      BIGINT      NOT NULL REFERENCES resources (id) ON DELETE CASCADE,
    watched_seconds  DOUBLE PRECISION NOT NULL DEFAULT 0,   -- temps de contenu réellement lu
    max_position     DOUBLE PRECISION NOT NULL DEFAULT 0,   -- position la plus avancée atteinte (s)
    last_position    DOUBLE PRECISION NOT NULL DEFAULT 0,
    duration         DOUBLE PRECISION,
    completed        BOOLEAN     NOT NULL DEFAULT FALSE,
    play_count       INT         NOT NULL DEFAULT 0,
    pause_count      INT         NOT NULL DEFAULT 0,
    seek_count       INT         NOT NULL DEFAULT 0,
    rate_changes     INT         NOT NULL DEFAULT 0,
    last_rate        DOUBLE PRECISION,
    started_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_vws_resource ON video_watch_sessions (resource_id, updated_at);
CREATE INDEX idx_vws_user ON video_watch_sessions (user_id, updated_at);
