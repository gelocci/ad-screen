-- A cor que a pessoa escolheu fora da lista, e o desenho de fundo. Sem desenho escolhido, vale o do formato.
ALTER TABLE ad ADD COLUMN custom_color VARCHAR(7);
ALTER TABLE ad ADD COLUMN figure VARCHAR(20);
