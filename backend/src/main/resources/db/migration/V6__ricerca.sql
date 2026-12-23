-- F3: brani su cui lavora la ricerca. Uno per sezione, opera, estratto, gruppo di legami, fallacia o parte di appunto.
CREATE TABLE note (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    title           text        NOT NULL,
    body            text        NOT NULL,
    origin          text        NOT NULL,       -- nome del file o 'Scritto da te'
    philosopher_id  integer REFERENCES philosopher (id),
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE passage (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    key         text   NOT NULL UNIQUE,         -- es. kant/sezione/2
    kind        text   NOT NULL,
    node        text   NOT NULL,                -- filosofo:kant, fallacia:uomo-di-paglia, appunto:<id>
    heading     text   NOT NULL,
    body        text   NOT NULL,
    source_keys text[] NOT NULL,
    link        text   NOT NULL,
    hash        text   NOT NULL,
    embedding   vector(1536),                   -- NULL finche' manca la chiave OpenAI
    model       text,
    tsv         tsvector GENERATED ALWAYS AS (
        setweight(to_tsvector('italian', heading), 'A') || setweight(to_tsvector('italian', body), 'B')) STORED
);
CREATE INDEX passage_tsv ON passage USING gin (tsv);
CREATE INDEX passage_node ON passage (node);
-- Poche centinaia di brani: la scansione completa e' esatta e immediata, un indice vettoriale non serve.
