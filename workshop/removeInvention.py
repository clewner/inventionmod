"""Removes an invention for everyone, so that its recipe can be used for something new.

Use it like this: python removeInvention.py "Copper Scope"
"""

import os
import sys

from improveInvention import findByName
from recipeBook import RecipeBook


def main():
    databasePath = os.environ.get("WORKSHOP_DATABASE", "inventions.db")
    if not os.path.exists(databasePath):
        sys.exit(f"There is no recipe book at {databasePath}. Run this in the folder where the workshop runs.")
    recipeBook = RecipeBook(databasePath)

    if len(sys.argv) != 2:
        print(__doc__)
        print("These are the inventions:")
        for invention in recipeBook.listAll():
            print("  " + invention["definition"]["name"])
        return

    name = sys.argv[1]
    found = findByName(recipeBook, name)
    if not found:
        sys.exit(f"There is no invention called {name}. Run this without a name to see all of them.")
    print(f"This removes {name} from every game that uses this workshop. It cannot be undone.")
    if input("Continue? (yes/no) ").strip().lower() != "yes":
        return
    for invention in found:
        recipeBook.remove(invention["id"])
    print(f"{name} is gone. Its recipe can be invented again.")


if __name__ == "__main__":
    main()
