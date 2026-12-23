-- Fondamenta: estensione vettoriale e utente dell'app.
-- La password sta in app_user come hash BCrypt, mai in chiaro.
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE app_user (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    username      text        NOT NULL UNIQUE,
    password_hash text        NOT NULL,
    role          text        NOT NULL CHECK (role IN ('ADMIN', 'USER')),
    enabled       boolean     NOT NULL DEFAULT true,
    created_at    timestamptz NOT NULL DEFAULT now()
);
