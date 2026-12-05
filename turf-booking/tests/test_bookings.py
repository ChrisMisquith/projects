import asyncio
import os
from datetime import datetime, time, timedelta, timezone
from uuid import uuid4

import httpx
import psycopg
import pytest
from fastapi.testclient import TestClient
from psycopg import sql
from psycopg.conninfo import make_conninfo

from turf_booking.db import connect, initialize
from turf_booking.main import VENUE_TIMEZONE, app


@pytest.fixture
def client(monkeypatch):
    test_url = os.getenv("TEST_DATABASE_URL")
    if not test_url:
        pytest.fail("Set TEST_DATABASE_URL to a local PostgreSQL database before running these tests")

    schema_name = f"turf_test_{uuid4().hex}"
    schema = sql.Identifier(schema_name)
    with psycopg.connect(test_url, autocommit=True) as admin:
        admin.execute(sql.SQL("CREATE SCHEMA {}").format(schema))
        try:
            monkeypatch.setenv(
                "DATABASE_URL", make_conninfo(test_url, options=f"-c search_path={schema_name}")
            )
            with connect() as conn:
                initialize(conn)
            with TestClient(app) as test_client:
                yield test_client
        finally:
            admin.execute(sql.SQL("DROP SCHEMA {} CASCADE").format(schema))


@pytest.fixture
def start():
    tomorrow = datetime.now(VENUE_TIMEZONE).date() + timedelta(days=1)
    return datetime.combine(tomorrow, time(18), VENUE_TIMEZONE)


def request_body(start, part="full", turf_id="north-arena"):
    return {"starts_at": start.isoformat(), "part": part, "turf_id": turf_id}


def available_parts(client, start, turf_id="north-arena"):
    response = client.get(f"/turfs/{turf_id}/availability", params={"day": start.date().isoformat()})
    assert response.status_code == 200
    slot = next(slot for slot in response.json() if datetime.fromisoformat(slot["starts_at"]) == start)
    return slot["available_parts"]


async def book_concurrently(payloads):
    transport = httpx.ASGITransport(app=app)
    async with httpx.AsyncClient(transport=transport, base_url="http://testserver") as client:
        return await asyncio.gather(*(client.post("/bookings", json=body) for body in payloads))


def test_locations_have_their_own_turfs(client):
    assert [location["id"] for location in client.get("/locations").json()] == ["north", "south"]
    assert [turf["id"] for turf in client.get("/locations/north/turfs").json()] == [
        "north-arena", "north-court"
    ]
    assert [turf["id"] for turf in client.get("/locations/south/turfs").json()] == [
        "south-arena", "south-court"
    ]
    assert client.get("/locations/unknown/turfs").status_code == 404


def test_only_one_of_twenty_same_half_requests_succeeds(client, start):
    local_time = request_body(start, "half_a")
    utc_time = request_body(start.astimezone(timezone.utc), "half_a")
    responses = asyncio.run(book_concurrently([local_time, utc_time] * 10))

    assert sorted(response.status_code for response in responses) == [201] + [409] * 19
    confirmed = next(response.json() for response in responses if response.status_code == 201)
    confirmed_start = datetime.fromisoformat(confirmed["starts_at"])
    assert confirmed_start == start
    assert confirmed_start.utcoffset() == timedelta(0)
    assert available_parts(client, start) == ["half_b"]
    with connect() as conn:
        assert conn.execute("SELECT count(*) AS total FROM bookings").fetchone()["total"] == 1


def test_full_field_and_half_field_cannot_both_win(client, start):
    full, half = asyncio.run(book_concurrently([request_body(start), request_body(start, "half_b")]))

    assert sorted([full.status_code, half.status_code]) == [201, 409]
    expected = [] if full.status_code == 201 else ["half_a"]
    assert available_parts(client, start) == expected


def test_failed_full_booking_releases_first_claim(client, start):
    assert client.post("/bookings", json=request_body(start, "half_b")).status_code == 201
    assert client.post("/bookings", json=request_body(start)).status_code == 409
    assert available_parts(client, start) == ["half_a"]
    assert client.post("/bookings", json=request_body(start, "half_a")).status_code == 201


def test_different_halves_and_turfs_can_be_booked_together(client, start):
    responses = asyncio.run(book_concurrently([
        request_body(start, "half_a"),
        request_body(start, "half_b"),
        request_body(start, turf_id="north-court"),
        request_body(start, turf_id="south-arena"),
    ]))

    assert [response.status_code for response in responses] == [201] * 4
    assert available_parts(client, start) == []
    assert available_parts(client, start, "south-court") == ["full"]


def test_cancellation_reopens_both_halves_and_can_be_retried(client, start):
    response = client.post("/bookings", json=request_body(start))
    assert response.status_code == 201
    booking_url = f"/bookings/{response.json()['id']}"
    assert available_parts(client, start) == []

    cancelled = client.delete(booking_url)
    assert cancelled.status_code == 200
    assert cancelled.json()["status"] == "cancelled"
    assert available_parts(client, start) == ["full", "half_a", "half_b"]

    assert client.post("/bookings", json=request_body(start, "half_a")).status_code == 201
    assert client.delete(booking_url).status_code == 200
    assert available_parts(client, start) == ["half_b"]


def test_invalid_requests_do_not_create_bookings(client, start):
    requests = [
        request_body(start, "half_a", "north-court"),
        request_body(start.replace(minute=30)),
        request_body(start.replace(hour=22)),
        request_body(start.replace(tzinfo=None)),
        request_body(start - timedelta(days=3)),
    ]
    for body in requests:
        assert client.post("/bookings", json=body).status_code == 422

    assert client.post("/bookings", json=request_body(start, turf_id="unknown")).status_code == 404
    assert client.delete(f"/bookings/{uuid4()}").status_code == 404
    assert available_parts(client, start) == ["full", "half_a", "half_b"]
