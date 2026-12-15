-- AquaSense database foundation (Phase 1)
-- Business tables begin in Phase 2 (tenant / organization).

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- PostGIS is enabled when using the postgis/postgis image; skip gracefully on plain PostgreSQL.
DO $$
BEGIN
    CREATE EXTENSION IF NOT EXISTS postgis;
EXCEPTION
    WHEN OTHERS THEN
        RAISE NOTICE 'PostGIS extension not available: %', SQLERRM;
END $$;
