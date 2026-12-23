-- I 42 filosofi scelti da Pietro il 22 dicembre 2026. Le schede (vita, logica, opere, fonti) arrivano con F1 e F2.
CREATE TABLE era (
    id       smallint PRIMARY KEY,
    name     text     NOT NULL UNIQUE,
    position smallint NOT NULL UNIQUE
);

CREATE TABLE philosopher (
    id               integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    slug             text     NOT NULL UNIQUE,
    name             text     NOT NULL,
    era_id           smallint NOT NULL REFERENCES era (id),
    position         smallint NOT NULL,
    -- autore morto da meno di 70 anni: opere protette, solo sintesi originali e nessun estratto
    rights_protected boolean  NOT NULL DEFAULT false,
    UNIQUE (era_id, position)
);

INSERT INTO era (id, name, position) VALUES
    (1, 'Grecia antica', 1),
    (2, 'Ellenismo e Roma', 2),
    (3, 'Oriente', 3),
    (4, 'Medioevo', 4),
    (5, 'Età moderna', 5),
    (6, 'Ottocento', 6),
    (7, 'Logici', 7),
    (8, 'Novecento', 8);

INSERT INTO philosopher (slug, name, era_id, position, rights_protected) VALUES
    ('eraclito', 'Eraclito', 1, 1, false),
    ('parmenide', 'Parmenide', 1, 2, false),
    ('socrate', 'Socrate', 1, 3, false),
    ('platone', 'Platone', 1, 4, false),
    ('aristotele', 'Aristotele', 1, 5, false),
    ('epicuro', 'Epicuro', 2, 1, false),
    ('cicerone', 'Cicerone', 2, 2, false),
    ('seneca', 'Seneca', 2, 3, false),
    ('plotino', 'Plotino', 2, 4, false),
    ('buddha', 'Buddha', 3, 1, false),
    ('confucio', 'Confucio', 3, 2, false),
    ('agostino', 'Agostino', 4, 1, false),
    ('anselmo', 'Anselmo', 4, 2, false),
    ('abelardo', 'Abelardo', 4, 3, false),
    ('averroe', 'Averroè', 4, 4, false),
    ('tommaso-d-aquino', 'Tommaso d''Aquino', 4, 5, false),
    ('ockham', 'Ockham', 4, 6, false),
    ('machiavelli', 'Machiavelli', 5, 1, false),
    ('giordano-bruno', 'Giordano Bruno', 5, 2, false),
    ('galileo', 'Galileo', 5, 3, false),
    ('pascal', 'Pascal', 5, 4, false),
    ('locke', 'Locke', 5, 5, false),
    ('leibniz', 'Leibniz', 5, 6, false),
    ('voltaire', 'Voltaire', 5, 7, false),
    ('kant', 'Kant', 5, 8, false),
    ('fichte', 'Fichte', 6, 1, false),
    ('hegel', 'Hegel', 6, 2, false),
    ('schopenhauer', 'Schopenhauer', 6, 3, false),
    ('nietzsche', 'Nietzsche', 6, 4, false),
    ('hilbert', 'Hilbert', 7, 1, false),
    ('russell', 'Russell', 7, 2, true),
    ('wittgenstein', 'Wittgenstein', 7, 3, false),
    ('carnap', 'Carnap', 7, 4, true),
    ('godel', 'Gödel', 7, 5, true),
    ('husserl', 'Husserl', 8, 1, false),
    ('heidegger', 'Heidegger', 8, 2, true),
    ('popper', 'Popper', 8, 3, true),
    ('sartre', 'Sartre', 8, 4, true),
    ('simone-weil', 'Simone Weil', 8, 5, false),
    ('camus', 'Camus', 8, 6, true),
    ('kuhn', 'Kuhn', 8, 7, true),
    ('foucault', 'Foucault', 8, 8, true);
