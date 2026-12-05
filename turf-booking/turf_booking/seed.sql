INSERT INTO locations (id, name) VALUES
    ('north', 'North Sports Centre'),
    ('south', 'South Sports Centre')
ON CONFLICT (id) DO NOTHING;

INSERT INTO turfs (id, location_id, name, supports_halves) VALUES
    ('north-arena', 'north', 'Arena Turf', true),
    ('north-court', 'north', 'Court Turf', false),
    ('south-arena', 'south', 'Arena Turf', true),
    ('south-court', 'south', 'Court Turf', false)
ON CONFLICT (id) DO NOTHING;
