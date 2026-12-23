-- Alcune biblioteche di testi in pubblico dominio (per esempio Zeno.org) pubblicano solo in http.
ALTER TABLE source DROP CONSTRAINT source_url_check;
ALTER TABLE source ADD CONSTRAINT source_url_check CHECK (url ~ '^https?://');
