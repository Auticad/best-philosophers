-- F4: consumi. ai_request = una domanda dell'utente; ai_usage = ogni chiamata a pagamento che ne deriva.
CREATE TABLE ai_request (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    kind       text        NOT NULL,
    counted    boolean     NOT NULL,            -- false per indicizzazione e prove: contano solo nella spesa
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ai_request_time ON ai_request (created_at);

CREATE TABLE ai_usage (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    request_id    uuid           NOT NULL REFERENCES ai_request (id),
    kind          text           NOT NULL,
    provider      text           NOT NULL,
    model         text           NOT NULL,
    input_tokens  integer        NOT NULL,
    output_tokens integer        NOT NULL,
    cost_eur      numeric(12, 6) NOT NULL,      -- prima della chiamata il costo massimo, dopo quello reale
    settled       boolean        NOT NULL DEFAULT false,
    created_at    timestamptz    NOT NULL DEFAULT now()
);
CREATE INDEX ai_usage_time ON ai_usage (created_at);

CREATE TABLE conversation (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    mode       text        NOT NULL CHECK (mode IN ('DOMANDA', 'CONFRONTO', 'DECISIONE', 'DIBATTITO')),
    title      text        NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE message (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    conversation_id uuid        NOT NULL REFERENCES conversation (id) ON DELETE CASCADE,
    role            text        NOT NULL CHECK (role IN ('UTENTE', 'APP')),
    title           text,
    body            text        NOT NULL,
    sources         jsonb       NOT NULL DEFAULT '[]',
    note            text,                        -- avvisi: ricerca esterna usata, nessuna citazione, allegato tagliato
    created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX message_conversation ON message (conversation_id, id);

-- Allegati: si conserva solo il testo estratto, mai il file.
CREATE TABLE attachment (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    filename   text        NOT NULL,
    type       text        NOT NULL CHECK (type IN ('PDF', 'DOCX', 'IMMAGINE')),
    body       text        NOT NULL,
    truncated  boolean     NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

-- F5: schede salvate. Si rileggono, si stampano e si modificano senza nuove chiamate.
CREATE TABLE saved_card (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    title      text        NOT NULL,
    question   text        NOT NULL,
    body       text        NOT NULL,
    sources    jsonb       NOT NULL DEFAULT '[]',
    edited     boolean     NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now()
);

-- F8: pagine esterne gia' lette, riusate per 30 giorni.
CREATE TABLE external_page (
    url        text PRIMARY KEY,
    title      text        NOT NULL,
    body       text        NOT NULL,
    fetched_at timestamptz NOT NULL DEFAULT now()
);
