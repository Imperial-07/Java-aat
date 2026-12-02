

-- TABLE 1: energy_sources
-- Stores every registered solar panel / wind turbine.
-- "SERIAL" means PostgreSQL auto-generates the id (1, 2, 3...)
-- just like MySQL's AUTO_INCREMENT.
CREATE TABLE IF NOT EXISTS energy_sources (
    id          SERIAL PRIMARY KEY,
    type        VARCHAR(20)       NOT NULL,   
    name        VARCHAR(100)      NOT NULL,   
    location    VARCHAR(100)      NOT NULL,   -- 
    capacity_kw DOUBLE PRECISION  NOT NULL    
);

-- TABLE 2: generation_records
-- Every time a source generates energy, one row is inserted here.
-- source_id is a FOREIGN KEY → it must match an id in energy_sources.
-- ON DELETE CASCADE means: if a source is deleted, all its generation
-- records are automatically deleted too (no orphan rows).
CREATE TABLE IF NOT EXISTS generation_records (
    id          SERIAL PRIMARY KEY,
    source_id   INT              NOT NULL,
    raw_kwh     DOUBLE PRECISION NOT NULL,    
    net_kwh     DOUBLE PRECISION NOT NULL,    
    record_date DATE             NOT NULL,
    FOREIGN KEY (source_id) REFERENCES energy_sources(id) ON DELETE CASCADE
);

-- TABLE 3: consumption_records
-- Tracks how much electricity the campus/community consumed each day.
CREATE TABLE IF NOT EXISTS consumption_records (
    id          SERIAL PRIMARY KEY,
    kwh         DOUBLE PRECISION NOT NULL,    
    record_date DATE             NOT NULL
);




-- 3 energy sources: 2 Solar panels + 1 Wind turbine
INSERT INTO energy_sources (type, name, location, capacity_kw) VALUES
    ('Solar', 'Block A Rooftop Array',  'Main Campus',   50.0),
    ('Wind',  'North Ridge Turbine',    'Hilltop Zone',   80.0),
    ('Solar', 'Library Solar Canopy',   'Central Block',  35.0);

-- 6 generation records over the last 5 days


INSERT INTO generation_records (source_id, raw_kwh, net_kwh, record_date) VALUES
    (1, 210.0, 193.20, CURRENT_DATE - INTERVAL '4 days'),   
    (2, 340.0, 299.20, CURRENT_DATE - INTERVAL '4 days'),   
    (1, 235.0, 216.20, CURRENT_DATE - INTERVAL '3 days'),   
    (3, 150.0, 138.00, CURRENT_DATE - INTERVAL '2 days'),   
    (2, 410.0, 360.80, CURRENT_DATE - INTERVAL '1 day'),    
    (1, 245.0, 225.40, CURRENT_DATE);                        

-- 5 consumption records over the last 5 days
INSERT INTO consumption_records (kwh, record_date) VALUES
    (480.0, CURRENT_DATE - INTERVAL '4 days'),
    (310.0, CURRENT_DATE - INTERVAL '3 days'),
    (290.0, CURRENT_DATE - INTERVAL '2 days'),
    (350.0, CURRENT_DATE - INTERVAL '1 day'),
    (220.0, CURRENT_DATE);
