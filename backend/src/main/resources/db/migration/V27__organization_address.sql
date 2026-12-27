-- O slug vira endereço (padaria-da-bia.adscreen.gelocci.com.br): só letras minúsculas, números e hífen,
-- com até 63 caracteres, e sem os nomes reservados em OrganizationService.
UPDATE organization SET slug = rtrim(left(slug, 54), '-') || '-' || left(id::text, 8)
WHERE length(slug) > 63
   OR slug IN ('www', 'admin', 'platform', 'adscreen', 'gelocci', 'login', 'auth', 'conta', 'account', 'register',
               'activate', 'tv', 'api', 'app', 'mail', 'email', 'smtp', 'ftp', 'static', 'cdn', 'status', 'suporte',
               'support', 'ajuda', 'help', 'pagamento', 'billing');

UPDATE organization SET slug = 'org-' || left(id::text, 8)
WHERE slug !~ '^[a-z0-9]([a-z0-9-]*[a-z0-9])?$';
