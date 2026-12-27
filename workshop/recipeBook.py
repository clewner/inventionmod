"""Stores every invention in one database file."""

import json
import sqlite3
import threading
import uuid

# This takes the place of the recipe of an invention that was removed. No real recipe looks like it.
removedStart = "removed "


class RecipeBook:
    def __init__(self, databasePath):
        self.lock = threading.Lock()
        self.connection = sqlite3.connect(databasePath, check_same_thread=False)
        self.connection.execute("""
            CREATE TABLE IF NOT EXISTS inventions (
                recipeKey TEXT PRIMARY KEY,
                inventionId TEXT UNIQUE NOT NULL,
                revision INTEGER NOT NULL,
                changeNumber INTEGER NOT NULL,
                repairCount INTEGER NOT NULL,
                definition TEXT NOT NULL
            )
        """)
        self.connection.execute("""
            CREATE TABLE IF NOT EXISTS usage (
                day TEXT NOT NULL,
                requester TEXT NOT NULL,
                amount INTEGER NOT NULL,
                PRIMARY KEY (day, requester)
            )
        """)
        # What the dice said and which ideas there were. This stays in the workshop.
        self.connection.execute("""
            CREATE TABLE IF NOT EXISTS rolls (
                inventionId TEXT PRIMARY KEY,
                details TEXT NOT NULL
            )
        """)
        self.connection.execute("""
            CREATE TABLE IF NOT EXISTS guessedScores (
                item TEXT PRIMARY KEY,
                score INTEGER NOT NULL
            )
        """)
        self.connection.execute("CREATE TABLE IF NOT EXISTS identity (bookId TEXT NOT NULL)")
        row = self.connection.execute("SELECT bookId FROM identity").fetchone()
        if row is None:
            row = (uuid.uuid4().hex,)
            self.connection.execute("INSERT INTO identity VALUES (?)", row)
        # Games use this to notice that they are talking to a different recipe book than before.
        self.bookId = row[0]
        self.connection.commit()

    def readRow(self, row):
        if row is None:
            return None
        return {
            "recipeKey": row[0],
            "id": row[1],
            "revision": row[2],
            "changeNumber": row[3],
            "repairCount": row[4],
            "definition": json.loads(row[5]),
            "isRemoved": row[0].startswith(removedStart),
        }

    def findByRecipe(self, recipeKey):
        with self.lock:
            row = self.connection.execute("SELECT * FROM inventions WHERE recipeKey = ?", (recipeKey,)).fetchone()
        return self.readRow(row)

    def findById(self, inventionId):
        with self.lock:
            row = self.connection.execute("SELECT * FROM inventions WHERE inventionId = ?", (inventionId,)).fetchone()
        return self.readRow(row)

    def listChangesAfter(self, changeNumber, limit):
        with self.lock:
            rows = self.connection.execute(
                "SELECT * FROM inventions WHERE changeNumber > ? ORDER BY changeNumber LIMIT ?",
                (changeNumber, limit),
            ).fetchall()
        return [self.readRow(row) for row in rows]

    def listAll(self):
        """Every invention that was not removed."""
        with self.lock:
            rows = self.connection.execute("SELECT * FROM inventions ORDER BY changeNumber").fetchall()
        inventions = [self.readRow(row) for row in rows]
        return [invention for invention in inventions if not invention["isRemoved"]]

    def nextChangeNumber(self):
        highest = self.connection.execute("SELECT MAX(changeNumber) FROM inventions").fetchone()[0]
        return (highest or 0) + 1

    def add(self, recipeKey, inventionId, definition):
        with self.lock:
            self.connection.execute(
                "INSERT INTO inventions VALUES (?, ?, 1, ?, 0, ?)",
                (recipeKey, inventionId, self.nextChangeNumber(), json.dumps(definition)),
            )
            self.connection.commit()

    def addRolls(self, inventionId, rolls):
        with self.lock:
            self.connection.execute("INSERT INTO rolls VALUES (?, ?)", (inventionId, json.dumps(rolls)))
            self.connection.commit()

    def findRolls(self, inventionId):
        """None for an invention from before there were dice."""
        with self.lock:
            row = self.connection.execute("SELECT details FROM rolls WHERE inventionId = ?", (inventionId,)).fetchone()
        return None if row is None else json.loads(row[0])

    def addGuessedScore(self, item, score):
        with self.lock:
            self.connection.execute("INSERT OR IGNORE INTO guessedScores VALUES (?, ?)", (item, score))
            self.connection.commit()

    def findGuessedScore(self, item):
        with self.lock:
            row = self.connection.execute("SELECT score FROM guessedScores WHERE item = ?", (item,)).fetchone()
        return None if row is None else row[0]

    def replaceDefinition(self, inventionId, definition):
        with self.lock:
            self.connection.execute(
                "UPDATE inventions SET revision = revision + 1, changeNumber = ?, definition = ? WHERE inventionId = ?",
                (self.nextChangeNumber(), json.dumps(definition), inventionId),
            )
            self.connection.commit()

    def remove(self, inventionId):
        """Games hear that it is gone, and its recipe can be used for a new invention."""
        with self.lock:
            self.connection.execute(
                "UPDATE inventions SET recipeKey = ?, changeNumber = ? WHERE inventionId = ?",
                (removedStart + inventionId, self.nextChangeNumber(), inventionId),
            )
            self.connection.commit()

    def countRepair(self, inventionId):
        with self.lock:
            self.connection.execute(
                "UPDATE inventions SET repairCount = repairCount + 1 WHERE inventionId = ?", (inventionId,)
            )
            self.connection.commit()

    def tryToUse(self, day, limits):
        """limits maps each requester to its highest amount for the day. Counts one use and returns None, or returns
        the requester whose limit is reached."""
        with self.lock:
            for requester, limit in limits.items():
                row = self.connection.execute(
                    "SELECT amount FROM usage WHERE day = ? AND requester = ?", (day, requester)
                ).fetchone()
                if row is not None and row[0] >= limit:
                    return requester
            for requester in limits:
                self.connection.execute(
                    "INSERT INTO usage VALUES (?, ?, 1) "
                    "ON CONFLICT (day, requester) DO UPDATE SET amount = amount + 1",
                    (day, requester),
                )
            self.connection.commit()
            return None
