"""Gives 3D bodies to the flat creatures of inventions that were made before the mod could show bodies."""

import os
import sys

from inventor import Inventor
from recipeBook import RecipeBook


def needsBodies(invention):
    return any("model" not in entity for entity in invention["definition"]["entities"])


def giveBodies(recipeBook, inventor):
    for invention in recipeBook.listAll():
        if not needsBodies(invention):
            continue
        name = invention["definition"]["name"]
        print(f"Looking at {name}...", flush=True)
        try:
            improved = inventor.giveBodies(invention["definition"])
        except Exception as problem:
            print(f"  This one did not work, so it stays as it was: {problem}")
            continue
        recipeBook.replaceDefinition(invention["id"], improved)
        bodyNames = [entity["id"] for entity in improved["entities"] if entity["model"] is not None]
        print("  Now 3D: " + ", ".join(bodyNames) if bodyNames else "  Nothing in it needs a 3D body.")


def main():
    databasePath = os.environ.get("WORKSHOP_DATABASE", "inventions.db")
    if not os.path.exists(databasePath):
        sys.exit(f"There is no recipe book at {databasePath}. Run this in the folder where the workshop runs.")

    recipeBook = RecipeBook(databasePath)
    count = len([invention for invention in recipeBook.listAll() if needsBodies(invention)])
    if count == 0:
        print("No invention needs a new body.")
        return
    print(f"This asks Claude about {count} inventions, one at a time. Each one costs money, like a small new invention.")
    if input("Continue? (yes/no) ").strip().lower() != "yes":
        return
    giveBodies(recipeBook, Inventor())


if __name__ == "__main__":
    main()
