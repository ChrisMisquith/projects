import os
from pathlib import Path

import psycopg
from psycopg.rows import dict_row


def connect():
    return psycopg.connect(os.environ["DATABASE_URL"], row_factory=dict_row)


def initialize(conn):
    directory = Path(__file__).parent
    conn.execute((directory / "schema.sql").read_text(encoding="utf-8"))
    conn.execute((directory / "seed.sql").read_text(encoding="utf-8"))


if __name__ == "__main__":
    with connect() as conn:
        initialize(conn)
    print("Database initialized with two locations and four demo turfs.")
