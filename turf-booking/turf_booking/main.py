from collections import defaultdict
from datetime import date, datetime, time, timezone
from typing import Annotated, Literal
from uuid import UUID, uuid4
from zoneinfo import ZoneInfo

from fastapi import FastAPI, HTTPException, Query
from pydantic import AwareDatetime, BaseModel, field_serializer
from psycopg.errors import UniqueViolation

from .db import connect

app = FastAPI(title="Multi-Location Turf Booking API")

VENUE_TIMEZONE = ZoneInfo("Asia/Kolkata")
OPEN_HOUR = 6
CLOSE_HOUR = 22
BookingPart = Literal["full", "half_a", "half_b"]
SPLIT_OPTIONS = {"full": ("half_a", "half_b"), "half_a": ("half_a",), "half_b": ("half_b",)}
WHOLE_OPTIONS = {"full": ("whole",)}


class Location(BaseModel):
    id: str
    name: str


class Turf(BaseModel):
    id: str
    location_id: str
    name: str
    supports_halves: bool


class SlotAvailability(BaseModel):
    starts_at: datetime
    available_parts: list[BookingPart]


class BookingRequest(BaseModel):
    turf_id: str
    starts_at: AwareDatetime
    part: BookingPart = "full"


class Booking(BaseModel):
    id: UUID
    turf_id: str
    starts_at: datetime
    part: BookingPart
    status: Literal["confirmed", "cancelled"]

    @field_serializer("starts_at")
    def serialize_starts_at(self, value: datetime) -> datetime:
        return value.astimezone(timezone.utc)


def get_turf(conn, turf_id):
    turf = conn.execute(
        "SELECT id, location_id, name, supports_halves FROM turfs WHERE id = %s",
        (turf_id,),
    ).fetchone()
    if turf is None:
        raise HTTPException(404, "Turf not found")
    return turf


@app.get("/locations", response_model=list[Location])
def list_locations():
    with connect() as conn:
        return conn.execute("SELECT id, name FROM locations ORDER BY id").fetchall()


@app.get("/locations/{location_id}/turfs", response_model=list[Turf])
def list_turfs(location_id: str):
    with connect() as conn:
        exists = conn.execute("SELECT id FROM locations WHERE id = %s", (location_id,)).fetchone()
        if exists is None:
            raise HTTPException(404, "Location not found")
        return conn.execute(
            """
            SELECT id, location_id, name, supports_halves
            FROM turfs WHERE location_id = %s ORDER BY id
            """,
            (location_id,),
        ).fetchall()


@app.get("/turfs/{turf_id}/availability", response_model=list[SlotAvailability])
def get_availability(turf_id: str, day: Annotated[date, Query(description="Local venue date")]):
    opens = datetime.combine(day, time(OPEN_HOUR), VENUE_TIMEZONE)
    closes = datetime.combine(day, time(CLOSE_HOUR), VENUE_TIMEZONE)
    with connect() as conn:
        turf = get_turf(conn, turf_id)
        claims = conn.execute(
            """
            SELECT starts_at, unit FROM slot_claims
            WHERE turf_id = %s AND starts_at >= %s AND starts_at < %s
            """,
            (turf_id, opens, closes),
        ).fetchall()

    occupied = defaultdict(set)
    for claim in claims:
        occupied[claim["starts_at"]].add(claim["unit"])

    now = datetime.now(VENUE_TIMEZONE)
    options = SPLIT_OPTIONS if turf["supports_halves"] else WHOLE_OPTIONS
    slots = []
    for hour in range(OPEN_HOUR, CLOSE_HOUR):
        starts_at = opens.replace(hour=hour)
        if starts_at >= now:
            slots.append({
                "starts_at": starts_at,
                "available_parts": [
                    part for part, units in options.items() if occupied[starts_at].isdisjoint(units)
                ],
            })
    return slots


@app.post("/bookings", response_model=Booking, status_code=201)
def create_booking(request: BookingRequest):
    try:
        starts_at = request.starts_at.astimezone(VENUE_TIMEZONE)
    except OverflowError as exc:
        raise HTTPException(422, "Slot start is outside the supported date range") from exc

    if (
        not OPEN_HOUR <= starts_at.hour < CLOSE_HOUR
        or starts_at.minute or starts_at.second or starts_at.microsecond
        or starts_at < datetime.now(VENUE_TIMEZONE)
    ):
        raise HTTPException(422, "Choose a future one-hour slot beginning between 06:00 and 21:00 IST")

    booking_id = uuid4()
    try:
        with connect() as conn:
            turf = get_turf(conn, request.turf_id)
            options = SPLIT_OPTIONS if turf["supports_halves"] else WHOLE_OPTIONS
            units = options.get(request.part)
            if units is None:
                raise HTTPException(422, "This turf only supports full bookings")

            booking = conn.execute(
                """
                INSERT INTO bookings (id, turf_id, starts_at, part) VALUES (%s, %s, %s, %s)
                RETURNING id, turf_id, starts_at, part, status
                """,
                (booking_id, request.turf_id, starts_at, request.part),
            ).fetchone()
            with conn.cursor() as cursor:
                cursor.executemany(
                    """
                    INSERT INTO slot_claims (booking_id, turf_id, starts_at, unit)
                    VALUES (%s, %s, %s, %s)
                    """,
                    [(booking_id, request.turf_id, starts_at, unit) for unit in units],
                )
    except UniqueViolation as exc:
        if exc.diag.constraint_name != "slot_claims_pkey":
            raise
        raise HTTPException(409, "One or more units are already booked for this slot") from exc
    return booking


@app.delete("/bookings/{booking_id}", response_model=Booking)
def cancel_booking(booking_id: UUID):
    with connect() as conn:
        booking = conn.execute(
            """
            UPDATE bookings SET status = 'cancelled' WHERE id = %s
            RETURNING id, turf_id, starts_at, part, status
            """,
            (booking_id,),
        ).fetchone()
        if booking is None:
            raise HTTPException(404, "Booking not found")
        conn.execute("DELETE FROM slot_claims WHERE booking_id = %s", (booking_id,))
    return booking
