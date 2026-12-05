# Backend design

[`main.py`](../turf_booking/main.py) defines the FastAPI endpoints. [`db.py`](../turf_booking/db.py) opens PostgreSQL connections through Psycopg and loads the schema and seed data.

## Storage model

- `locations` identifies venues. `turfs` belongs to a venue and records whether it supports half-field bookings.
- `bookings` records the requested turf, start time, part, and status. Cancelled bookings remain for history.
- `slot_claims` holds one row per occupied physical unit. A full booking on a split turf claims `half_a` and `half_b`. A full-only turf claims `whole`.

In the [schema](../turf_booking/schema.sql), `(turf_id, starts_at, unit)` is the claim’s primary key. It prevents two bookings from occupying the same unit at the same time. A composite foreign key ensures each claim uses the turf and start time of its booking.

## HTTP API

- `GET /locations` lists venues. `GET /locations/{location_id}/turfs` lists turfs at one venue.
- `GET /turfs/{turf_id}/availability?day=YYYY-MM-DD` shows remaining one-hour slots and the parts available at each slot.
- `POST /bookings` accepts `turf_id`, an offset-aware `starts_at`, and `part` (`full`, `half_a`, or `half_b`). It returns `201 Created` or `409 Conflict` if a required unit is occupied.
- `DELETE /bookings/{booking_id}` marks the reservation as cancelled and releases its claims in the same transaction. Repeating cancellation returns the cancelled reservation.

Venue hours are 06:00–22:00 India Standard Time. Availability uses the venue’s local time and booking responses use UTC. Unknown IDs return `404`. Invalid parts, past times, and starts outside operating hours return `422`.

## Concurrent bookings

An availability response is a snapshot. Another request can book the slot before a client submits its reservation. The database checks the claim’s primary key on each insert.

A full-field request inserts its booking and both claims in one transaction. If Half B is already occupied, the insert fails and the transaction rolls back the booking and the attempted claim for Half A. The handler maps the specific duplicate-claim error to `409 Conflict` after rollback. Half A remains available.

The [integration tests](../tests/test_bookings.py) exercise the same FastAPI routes against PostgreSQL. They cover the rollback case, concurrent requests for one slot, bookings on independent halves and venues, and repeated cancellation. The [README](../README.md) provides the commands to run them.

The API is configured as a local demo with seeded venues. A shared deployment would require authentication and reservation ownership checks.
