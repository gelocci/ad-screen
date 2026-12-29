-- Rodapé livre: a pessoa escolhe o que passa nele. strip_shows: "TEXT,CLOCK". strip_api: de onde vêm os valores do texto.
ALTER TABLE screen ADD COLUMN strip_shows VARCHAR(100);
ALTER TABLE screen ADD COLUMN strip_text VARCHAR(400);
ALTER TABLE screen ADD COLUMN strip_api VARCHAR(300);
ALTER TABLE screen ADD COLUMN strip_every INTEGER;
ALTER TABLE screen ADD COLUMN strip_still BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE screen DROP CONSTRAINT chk_screen_footer;
ALTER TABLE screen ADD CONSTRAINT chk_screen_footer
    CHECK (footer IN ('NONE', 'INFO', 'TICKER', 'NEWS', 'STORE', 'FORECAST', 'NEXT', 'FREE'));
