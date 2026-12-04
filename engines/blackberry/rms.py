# SPDX-License-Identifier: GPL-3.0-only
"""RMS storage for the BlackBerry execution probe."""

import sqlite3


class RecordStores:
    def __init__(self, database, suite):
        # Guest Runnables take turns with the primary thread.
        self.db = sqlite3.connect(database, check_same_thread=False)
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

    def names(self):
        return [
            row[0]
            for row in self.db.execute(
                "SELECT name FROM stores WHERE suite=? ORDER BY name", (self.suite,)
            )
        ]

    def next_id(self, name):
        return self.db.execute(
            "SELECT next_id FROM stores WHERE suite=? AND name=?", (self.suite, name)
        ).fetchone()[0]

    def remove(self, name, record):
        with self.db:
            changed = self.db.execute(
                "DELETE FROM records WHERE suite=? AND name=? AND id=?",
                (self.suite, name, record),
            ).rowcount
            if not changed:
                raise LookupError("No such record")

    def replace(self, name, record, data, offset, size):
        value = self.slice(data, offset, size)
        with self.db:
            changed = self.db.execute(
                "UPDATE records SET bytes=? WHERE suite=? AND name=? AND id=?",
                (value, self.suite, name, record),
            ).rowcount
            if not changed:
                raise LookupError("No such record")

    @staticmethod
    def slice(data, offset, size):
        if data is None and offset == size == 0:
            return b""
        if offset < 0 or size < 0 or offset + size > len(data):
            raise ValueError("Invalid record slice")
        return bytes(b & 255 for b in data[offset : offset + size])

    def add(self, name, data, offset, size):
        value = self.slice(data, offset, size)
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
                    value,
                ),
            )
            return record

    def delete(self, name):
        with self.db:
            self.db.execute(
                "DELETE FROM stores WHERE suite=? AND name=?", (self.suite, name)
            )
