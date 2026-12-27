"""Forgets all inventions, so that every recipe can be invented again. The old ones are kept in a backup file.

Stop the workshop first. Every world that uses this workshop forgets them too, a few seconds after it is opened."""

import datetime
import os
import socket
import sys
from pathlib import Path


def isWorkshopRunning():
    port = int(os.environ.get("PORT", "8787"))
    with socket.socket() as connection:
        connection.settimeout(2)
        return connection.connect_ex(("127.0.0.1", port)) == 0


def setAside(databaseFile):
    """Renames the file, so that the workshop starts with an empty one. Returns the new name."""
    time = datetime.datetime.now().strftime("%Y-%m-%d-%H%M%S")
    backupFile = databaseFile.with_name(f"{databaseFile.stem}-before-{time}{databaseFile.suffix}")
    databaseFile.rename(backupFile)
    return backupFile


def main():
    databaseFile = Path(os.environ.get("WORKSHOP_DATABASE", "inventions.db"))
    if not databaseFile.exists():
        sys.exit(f"There is no {databaseFile} here, so there is nothing to forget. Run this in the workshop folder.")
    if isWorkshopRunning():
        sys.exit("The workshop is still running. Stop it first, and then run this again.")

    print("This forgets every invention, for everyone who uses this workshop.")
    if input("Type yes to go on: ").strip().lower() != "yes":
        sys.exit("Nothing was changed.")
    backupFile = setAside(databaseFile)
    print(f"Done. The old inventions are in {backupFile}.")
    print(f"To get them back, stop the workshop and rename that file to {databaseFile}.")


if __name__ == "__main__":
    main()
