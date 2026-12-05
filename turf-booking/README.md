# Multi-Location Turf Booking API

FastAPI service for booking one-hour turf slots across venues. A split turf can be reserved as a whole or by the half. PostgreSQL enforces slot conflicts and commits both halves of a full-turf reservation in one transaction.

## Run locally on Windows

1. Open PowerShell in this folder with Python 3.11 or newer installed.

   ```powershell
   python -m venv .venv
   .\.venv\Scripts\python.exe -m pip install -r requirements-dev.txt
   ```

2. Start PostgreSQL and create an empty database in `psql` or pgAdmin. [PostgreSQL for Windows](https://www.postgresql.org/download/windows/)

   ```sql
   CREATE DATABASE turf_booking;
   ```

3. Set `DATABASE_URL` with your local database credentials. URL-encode special characters in the password. Initialize the schema and seed data, then start the API.

   ```powershell
   $env:DATABASE_URL = 'postgresql://postgres:YOUR_LOCAL_PASSWORD@127.0.0.1:5432/turf_booking'
   .\.venv\Scripts\python.exe -m turf_booking.db
   .\.venv\Scripts\python.exe -m uvicorn turf_booking.main:app --host 127.0.0.1 --port 8000
   ```

4. Open the interactive [API reference](http://127.0.0.1:8000/docs).

## Booking example

The seed data includes two venues and four turfs. Pick a future venue date for `YYYY-MM-DD`.

1. `GET /turfs/north-arena/availability?day=YYYY-MM-DD` shows the available parts for each hour. Pick a slot with both halves free.
2. Send the body below to `POST /bookings` for an open slot. Save the ID from the `201 Created` response.

   ```json
   {
     "turf_id": "north-arena",
     "starts_at": "YYYY-MM-DDT18:00:00+05:30",
     "part": "half_a"
   }
   ```

3. Repeat the request with `part` set to `full`. The API returns `409 Conflict` and Half B stays available.
4. Send `DELETE /bookings/{id}` with the saved ID to release Half A.

## Run the tests

Set `TEST_DATABASE_URL` to a local PostgreSQL database whose role can create schemas. Tests exercise the FastAPI app in-process and use an isolated schema per test.

```powershell
$env:TEST_DATABASE_URL = 'postgresql://postgres:YOUR_LOCAL_PASSWORD@127.0.0.1:5432/turf_booking'
.\.venv\Scripts\python.exe -m pytest -q
```

On PostgreSQL 18.7, all seven tests passed. In the 20-request test, one request returned `201`, the other 19 returned `409`, and one booking row committed.

See the [backend design](docs/backend.md) for the API contract, schema, and transaction behavior.
