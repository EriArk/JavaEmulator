# SPDX-License-Identifier: GPL-3.0-only
"""RMS storage for the BlackBerry execution probe."""

import sqlite3


class RecordStores:
    def __init__(self, database, suite):
        self.db = sqlite3.connect(database)
        self.suite = suite
        self.db.execute("PRAGMA foreign_keys = ON")
        self.db.executescript("""
            CREATE TABLE IF NOT EXISTS stores (
                suite TEXT, name TEXT, next_id INTEGER NOT NULL, PRIMARY KEY(suite, name));
            CREATE TABLE IF NOT EXISTS records (
                suite TEXT, name TEXT, id INTEGER, bytes BLOB NOT NULL, PRIMARY KEY(suite, name, id),
                FOREIGN KEY (suite, name) REFERENCES stores ON DELETE CASCADE);
        """)

    def open(self, name, create):
        with self.db:
            if create:
                self.db.execute(
                    "INSERT OR IGNORE INTO stores VALUES (?,?,1)", (self.suite, name)
                )
            if not self.db.execute(
                "SELECT 1 FROM stores WHERE suite=? AND name=?", (self.suite, name)
            ).fetchone():
                raise LookupError("No such record store")

    def count(self, name):
        return self.db.execute(
            "SELECT count(*) FROM records WHERE suite=? AND name=?", (self.suite, name)
        ).fetchone()[0]

    def get(self, name, record):
        row = self.db.execute(
            "SELECT bytes FROM records WHERE suite=? AND name=? AND id=?",
            (self.suite, name, record),
        ).fetchone()
        if row is None:
            raise LookupError("No such record")
        return bytearray(row[0])

    def add(self, name, data, offset, size):
        if offset < 0 or size < 0 or offset + size > len(data):
            raise ValueError("Invalid record slice")
        with self.db:
            (record,) = self.db.execute(
                "UPDATE stores SET next_id=next_id+1 WHERE suite=? AND name=? RETURNING next_id-1",
                (self.suite, name),
            ).fetchone()
            self.db.execute(
                "INSERT INTO records VALUES (?,?,?,?)",
                (
                    self.suite,
                    name,
                    record,
                    bytes(b & 255 for b in data[offset : offset + size]),
                ),
            )
            return record

    def delete(self, name):
        with self.db:
            self.db.execute(
                "DELETE FROM stores WHERE suite=? AND name=?", (self.suite, name)
            )
