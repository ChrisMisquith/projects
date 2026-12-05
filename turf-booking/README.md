# Multi-Location Turf Booking API

A booking API for a fictional sports venue operator. Customers can browse locations and turfs, check available one-hour slots, and reserve a full field or a half field where supported.

## Booking rules

- The demo uses two locations with two turfs each.
- A full-only turf has one reservable unit. A split turf has two units, Half A and Half B.
- Half A and Half B can be reserved independently for the same hour. Booking a full split turf requires both units.
- Bookings on different turfs are independent, including turfs at different locations.
- Cancelling a booking releases the units it reserved.

## Technical design

The planned stack is FastAPI, PostgreSQL, and pytest. A unique database constraint on the turf, slot start, and unit prevents two bookings from claiming the same physical space. A transaction groups the booking and all its claims. If any claim conflicts, every write in that transaction rolls back and the API returns HTTP `409 Conflict`.

## First milestones

1. Create the database schema and seed the demo locations and turfs.
2. Add endpoints for availability, booking, and cancellation.
3. Test competing full-field and half-field requests against PostgreSQL.
4. Document local setup, test results, and the reasoning behind the schema and transaction design.

This is the project outline. The implementation and measured test results will follow.
