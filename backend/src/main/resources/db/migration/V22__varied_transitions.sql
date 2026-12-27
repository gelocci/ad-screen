-- As TVs passam a variar a transição a cada anúncio. Quem quiser uma só escolhe de novo na página da TV.
ALTER TABLE screen ADD COLUMN vary_transition BOOLEAN NOT NULL DEFAULT TRUE;

-- Transição fixa de um anúncio. Vazia, ele entra como a TV estiver configurada.
ALTER TABLE ad ADD COLUMN transition VARCHAR(20);
