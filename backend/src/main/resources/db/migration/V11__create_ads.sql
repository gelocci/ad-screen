-- Quem anuncia pode ser o próprio local ou outra organização.
CREATE TABLE ad (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
    title           VARCHAR(60) NOT NULL,
    subtitle        VARCHAR(90),
    badge           VARCHAR(24),
    color           VARCHAR(20) NOT NULL,
    image_version   UUID,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_ad_organization_id ON ad(organization_id);

-- Separada para que as listagens não carreguem as fotos.
CREATE TABLE ad_image (
    ad_id        UUID PRIMARY KEY REFERENCES ad(id) ON DELETE CASCADE,
    content_type VARCHAR(20) NOT NULL,
    data         BYTEA NOT NULL
);

-- Um anúncio em uma TV. Nasce aprovado se os dois são da mesma organização.
CREATE TABLE ad_placement (
    id               UUID PRIMARY KEY,
    ad_id            UUID NOT NULL REFERENCES ad(id) ON DELETE CASCADE,
    screen_id        UUID NOT NULL REFERENCES screen(id) ON DELETE CASCADE,
    status           VARCHAR(20) NOT NULL,
    enabled          BOOLEAN NOT NULL DEFAULT TRUE,
    duration_seconds INTEGER NOT NULL,
    position         INTEGER NOT NULL,
    created_at       TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ad_placement UNIQUE (ad_id, screen_id),
    CONSTRAINT chk_ad_placement_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT chk_ad_placement_duration CHECK (duration_seconds BETWEEN 4 AND 60)
);
CREATE INDEX idx_ad_placement_screen_id ON ad_placement(screen_id, status, position);

-- O dono do local decide se a TV aparece para anunciantes de fora.
ALTER TABLE screen ADD COLUMN accepts_third_party BOOLEAN NOT NULL DEFAULT FALSE;
