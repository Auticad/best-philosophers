-- F2/F6: catalogo delle fallacie e quiz. I contenuti arrivano dai file YAML come per le schede.
CREATE TABLE fallacy (
    slug         text PRIMARY KEY,
    position     smallint NOT NULL,
    name         text     NOT NULL,
    aka          text,
    family       text     NOT NULL,
    definition   text     NOT NULL,
    example      text     NOT NULL,
    why          text     NOT NULL,
    reply        text     NOT NULL,
    legitimate   text     NOT NULL,        -- quando il ragionamento e' corretto
    source_keys  text[]   NOT NULL CHECK (cardinality(source_keys) > 0),
    content_hash text     NOT NULL
);

CREATE TABLE quiz_question (
    id          text PRIMARY KEY,
    position    smallint NOT NULL,
    area        text     NOT NULL CHECK (area IN ('FALLACIE', 'LOGICA', 'DECISIONI', 'FILOSOFI')),
    question    text     NOT NULL,
    options     text[]   NOT NULL CHECK (cardinality(options) = 4),   -- la prima e' quella giusta
    explanation text     NOT NULL,
    source_keys text[]   NOT NULL CHECK (cardinality(source_keys) > 0),
    link        text
);

-- Nessun legame rigido con quiz_question: i progressi restano anche se una domanda viene riscritta.
CREATE TABLE quiz_attempt (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    question_id text        NOT NULL,
    correct     boolean     NOT NULL,
    created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX quiz_attempt_question ON quiz_attempt (question_id, id DESC);

-- Modifiche personali. L'originale resta nel file YAML: basta cancellare la riga per tornare indietro.
CREATE TABLE content_edit (
    kind       text        NOT NULL CHECK (kind IN ('FILOSOFO', 'FALLACIA')),
    slug       text        NOT NULL,
    data       jsonb       NOT NULL,
    base_hash  text        NOT NULL,       -- versione del file da cui la modifica e' partita
    updated_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (kind, slug)
);

-- I testi scritti dall'utente hanno una provenienza propria, senza indirizzo.
ALTER TABLE source DROP CONSTRAINT source_url_check;
ALTER TABLE source ADD CONSTRAINT source_url_check CHECK (url = '' OR url ~ '^https?://');
INSERT INTO source (key, title, author, url, license, accessed)
VALUES ('modifica-personale', 'Modifica personale', 'Aggiunta o cambiata da te', '', 'Testo tuo', current_date);
