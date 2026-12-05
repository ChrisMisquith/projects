CREATE TABLE IF NOT EXISTS locations (
    id text PRIMARY KEY,
    name text NOT NULL
);

CREATE TABLE IF NOT EXISTS turfs (
    id text PRIMARY KEY,
    location_id text NOT NULL REFERENCES locations (id),
    name text NOT NULL,
    supports_halves boolean NOT NULL
);

CREATE TABLE IF NOT EXISTS bookings (
    id uuid PRIMARY KEY,
    turf_id text NOT NULL REFERENCES turfs (id),
    starts_at timestamptz NOT NULL,
    part text NOT NULL CHECK (part IN ('full', 'half_a', 'half_b')),
    status text NOT NULL DEFAULT 'confirmed' CHECK (status IN ('confirmed', 'cancelled')),
    UNIQUE (id, turf_id, starts_at)
);

CREATE TABLE IF NOT EXISTS slot_claims (
    booking_id uuid NOT NULL,
    turf_id text NOT NULL,
    starts_at timestamptz NOT NULL,
    unit text NOT NULL CHECK (unit IN ('whole', 'half_a', 'half_b')),
    PRIMARY KEY (turf_id, starts_at, unit),
    FOREIGN KEY (booking_id, turf_id, starts_at)
        REFERENCES bookings (id, turf_id, starts_at)
);

CREATE INDEX IF NOT EXISTS slot_claims_booking_id_idx ON slot_claims (booking_id);
