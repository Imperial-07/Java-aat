-- ============================================================
--  EcoGrid EMS — PostgreSQL Schema (for Supabase)
-- ============================================================
--  Run this ONCE in Supabase → SQL Editor → New Query → Run.
--  Supabase already gives you a database, so NO "CREATE DATABASE"
--  or "USE" commands are needed.
-- ============================================================

-- TABLE 1: energy_sources
-- Stores every registered solar panel / wind turbine.
-- "SERIAL" means PostgreSQL auto-generates the id (1, 2, 3...)
-- just like MySQL's AUTO_INCREMENT.
CREATE TABLE IF NOT EXISTS energy_sources (
    id          SERIAL PRIMARY KEY,
    type        VARCHAR(20)       NOT NULL,   -- 'Solar' or 'Wind'
    name        VARCHAR(100)      NOT NULL,   -- e.g. 'Block A Rooftop Array'
    location    VARCHAR(100)      NOT NULL,   -- e.g. 'Main Campus'
    capacity_kw DOUBLE PRECISION  NOT NULL    -- max capacity in kilowatts
);

-- TABLE 2: generation_records
-- Every time a source generates energy, one row is inserted here.
-- source_id is a FOREIGN KEY → it must match an id in energy_sources.
-- ON DELETE CASCADE means: if a source is deleted, all its generation
-- records are automatically deleted too (no orphan rows).
CREATE TABLE IF NOT EXISTS generation_records (
    id          SERIAL PRIMARY KEY,
    source_id   INT              NOT NULL,
    raw_kwh     DOUBLE PRECISION NOT NULL,    -- raw meter reading
    net_kwh     DOUBLE PRECISION NOT NULL,    -- after efficiency loss
    record_date DATE             NOT NULL,
    FOREIGN KEY (source_id) REFERENCES energy_sources(id) ON DELETE CASCADE
);

-- TABLE 3: consumption_records
-- Tracks how much electricity the campus/community consumed each day.
CREATE TABLE IF NOT EXISTS consumption_records (
    id          SERIAL PRIMARY KEY,
    kwh         DOUBLE PRECISION NOT NULL,    -- kWh consumed
    record_date DATE             NOT NULL
);


-- ============================================================
--  SAMPLE / SEED DATA (run once to have test data in the app)
-- ============================================================
--  This matches the seed data from the original Java code.
--  CURRENT_DATE is a PostgreSQL function that returns today's date,
--  so the data is always relative to when you run this script.
-- ============================================================

-- 3 energy sources: 2 Solar panels + 1 Wind turbine
INSERT INTO energy_sources (type, name, location, capacity_kw) VALUES
    ('Solar', 'Block A Rooftop Array',  'Main Campus',   50.0),
    ('Wind',  'North Ridge Turbine',    'Hilltop Zone',   80.0),
    ('Solar', 'Library Solar Canopy',   'Central Block',  35.0);

-- 6 generation records over the last 5 days
-- net_kwh is calculated using efficiency factors:
--   Solar: raw × 0.92 (inverter efficiency)
--   Wind:  raw × 0.88 (turbine efficiency)
INSERT INTO generation_records (source_id, raw_kwh, net_kwh, record_date) VALUES
    (1, 210.0, 193.20, CURRENT_DATE - INTERVAL '4 days'),   -- Solar source 1
    (2, 340.0, 299.20, CURRENT_DATE - INTERVAL '4 days'),   -- Wind  source 2
    (1, 235.0, 216.20, CURRENT_DATE - INTERVAL '3 days'),   -- Solar source 1
    (3, 150.0, 138.00, CURRENT_DATE - INTERVAL '2 days'),   -- Solar source 3
    (2, 410.0, 360.80, CURRENT_DATE - INTERVAL '1 day'),    -- Wind  source 2
    (1, 245.0, 225.40, CURRENT_DATE);                        -- Solar source 1

-- 5 consumption records over the last 5 days
INSERT INTO consumption_records (kwh, record_date) VALUES
    (480.0, CURRENT_DATE - INTERVAL '4 days'),
    (310.0, CURRENT_DATE - INTERVAL '3 days'),
    (290.0, CURRENT_DATE - INTERVAL '2 days'),
    (350.0, CURRENT_DATE - INTERVAL '1 day'),
    (220.0, CURRENT_DATE);
