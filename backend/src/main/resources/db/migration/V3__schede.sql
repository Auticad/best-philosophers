-- F1: contenuti delle schede. Regola del progetto: nessun testo senza provenienza.
ALTER TABLE philosopher
    ADD COLUMN thesis       text,
    ADD COLUMN born         text,
    ADD COLUMN died         text,
    ADD COLUMN places       text,
    ADD COLUMN language     text,
    ADD COLUMN content_hash text;          -- NULL = scheda non ancora scritta

CREATE TABLE source (
    key      text PRIMARY KEY,
    title    text NOT NULL,
    author   text NOT NULL,
    url      text NOT NULL CHECK (url LIKE 'https://%'),
    license  text NOT NULL,
    accessed date NOT NULL
);

CREATE TABLE section (
    id             integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    philosopher_id integer  NOT NULL REFERENCES philosopher (id) ON DELETE CASCADE,
    kind           text     NOT NULL CHECK (kind IN ('VITA', 'LOGICA', 'PENSIERO')),
    position       smallint NOT NULL,
    title          text     NOT NULL,
    body           text     NOT NULL,
    source_keys    text[]   NOT NULL CHECK (cardinality(source_keys) > 0),
    UNIQUE (philosopher_id, position)
);

CREATE TABLE work (
    id             integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    philosopher_id integer  NOT NULL REFERENCES philosopher (id) ON DELETE CASCADE,
    position       smallint NOT NULL,
    title          text     NOT NULL,
    original_title text,
    dating         text,
    summary        text     NOT NULL,
    source_keys    text[]   NOT NULL CHECK (cardinality(source_keys) > 0),
    UNIQUE (philosopher_id, position)
);

CREATE TABLE excerpt (
    id             integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    philosopher_id integer  NOT NULL REFERENCES philosopher (id) ON DELETE CASCADE,
    position       smallint NOT NULL,
    locus          text     NOT NULL,      -- opera e punto esatto
    lang           text     NOT NULL,
    original       text     NOT NULL,
    translation    text     NOT NULL,
    translator     text     NOT NULL,
    source_key     text     NOT NULL REFERENCES source (key),
    UNIQUE (philosopher_id, position)
);

CREATE TABLE relation (
    id          integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    from_id     integer NOT NULL REFERENCES philosopher (id) ON DELETE CASCADE,
    to_id       integer NOT NULL REFERENCES philosopher (id),
    kind        text    NOT NULL CHECK (kind IN ('ALLIEVO', 'CRITICA', 'RIPRESA', 'CONFRONTO')),
    description text    NOT NULL,
    source_keys text[]  NOT NULL CHECK (cardinality(source_keys) > 0),
    CHECK (from_id <> to_id),
    UNIQUE (from_id, to_id, kind)
);

CREATE TABLE exercise (
    id             integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    philosopher_id integer  NOT NULL REFERENCES philosopher (id) ON DELETE CASCADE,
    position       smallint NOT NULL,
    title          text     NOT NULL,
    situation      text     NOT NULL,
    question       text     NOT NULL,
    answer         text     NOT NULL,
    UNIQUE (philosopher_id, position)
);

-- Seconda barriera sui diritti: anche aggirando l'importazione, un autore protetto non puo' avere estratti.
CREATE FUNCTION forbid_protected_excerpt() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF (SELECT rights_protected FROM philosopher WHERE id = NEW.philosopher_id) THEN
        RAISE EXCEPTION 'Opere protette: nessun estratto ammesso per il filosofo %', NEW.philosopher_id;
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER excerpt_rights BEFORE INSERT OR UPDATE ON excerpt
    FOR EACH ROW EXECUTE FUNCTION forbid_protected_excerpt();
