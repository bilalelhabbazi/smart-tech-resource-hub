-- URL d'origine exacte ouverte par « Ouvrir la source » ; canonical_url reste la clé de dédoublonnage normalisée.
ALTER TABLE resources ADD COLUMN source_url VARCHAR(1000);
