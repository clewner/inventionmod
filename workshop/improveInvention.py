"""Changes one invention that players already have, for example to give an old scope a real zoom.

Use it like this: python improveInvention.py "Copper Scope" "Use the zoom and an overlay instead of slowness."
"""

import os
import sys

from codeLab import makeCodeLab
from inventor import Inventor
from recipeBook import RecipeBook


def findByName(recipeBook, name):
    wantedName = name.strip().lower()
    return [
        invention for invention in recipeBook.listAll()
        if invention["definition"]["name"].strip().lower() == wantedName
    ]


def improveInvention(recipeBook, inventor, invention, wish):
    improved = inventor.improve(invention["definition"], wish)
    recipeBook.replaceDefinition(invention["id"], improved)
    return improved


def main():
    databasePath = os.environ.get("WORKSHOP_DATABASE", "inventions.db")
    if not os.path.exists(databasePath):
        sys.exit(f"There is no recipe book at {databasePath}. Run this in the folder where the workshop runs.")
    recipeBook = RecipeBook(databasePath)

    if len(sys.argv) != 3:
        print(__doc__)
        print("These are the inventions:")
        for invention in recipeBook.listAll():
            print("  " + invention["definition"]["name"])
        return

    name = sys.argv[1]
    wish = sys.argv[2]
    found = findByName(recipeBook, name)
    if not found:
        sys.exit(f"There is no invention called {name}. Run this without anything behind it to see all names.")

    print(f"This asks Claude to change {len(found)} invention(s) called {name}. It costs about as much as a new invention.")
    if input("Continue? (yes/no) ").strip().lower() != "yes":
        return
    inventor = Inventor(makeCodeLab())
    for invention in found:
        try:
            improveInvention(recipeBook, inventor, invention, wish)
        except Exception as problem:
            print(f"This did not work, so it stays as it was: {problem}")
            continue
        print(f"{name} is changed. Everyone who has one gets the new version once the workshop runs again.")


if __name__ == "__main__":
    main()
