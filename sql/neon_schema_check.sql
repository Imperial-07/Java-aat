-- Run this first in Neon SQL Editor to inspect whether the tables expected
-- by the existing Java EnergyRepository already exist.
SELECT table_name
FROM information_schema.tables
WHERE table_schema = 'public'
  AND table_name IN ('energy_sources', 'generation_records', 'consumption_records')
ORDER BY table_name;

-- If all three tables already exist, do NOT run CREATE TABLE statements.
-- Inspect their columns with:
SELECT table_name, column_name, data_type, is_nullable
FROM information_schema.columns
WHERE table_schema = 'public'
  AND table_name IN ('energy_sources', 'generation_records', 'consumption_records')
ORDER BY table_name, ordinal_position;
