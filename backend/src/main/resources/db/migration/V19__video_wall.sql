-- Painel: várias TVs mostrando um anúncio só. A programação é a da TV lead_screen_id.
CREATE TABLE wall (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
    lead_screen_id  UUID NOT NULL REFERENCES screen(id) ON DELETE CASCADE,
    name            VARCHAR(60) NOT NULL,
    shape           VARCHAR(20) NOT NULL CHECK (shape IN ('SIX', 'FOUR', 'ROW', 'STANDING', 'MIXED')),
    -- Falso enquanto as TVs mostram o número delas para a pessoa dizer a ordem.
    ready           BOOLEAN NOT NULL DEFAULT FALSE,
    -- Moldura entre duas telas, em centésimos da largura de uma TV.
    gap             INTEGER NOT NULL DEFAULT 2 CHECK (gap BETWEEN 0 AND 10),
    turned_left     BOOLEAN NOT NULL DEFAULT FALSE,
    info_text       VARCHAR(60),
    info_link       VARCHAR(300)
);
CREATE INDEX idx_wall_organization_id ON wall(organization_id);

-- wall_position começa em 0, da esquerda para a direita e de cima para baixo.
ALTER TABLE screen ADD COLUMN wall_id UUID REFERENCES wall(id) ON DELETE SET NULL;
ALTER TABLE screen ADD COLUMN wall_position INTEGER;
CREATE INDEX idx_screen_wall_id ON screen(wall_id);
