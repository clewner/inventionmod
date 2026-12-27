"""Shows every invention with its dice, its rarity and the other ideas there were. Careful, this spoils the recipes."""

import os
import sys

from recipeBook import RecipeBook


def describeInvention(invention, rolls):
    definition = invention["definition"]
    lines = [f"{definition['name']}: {definition['description']}", f"  recipe: {invention['recipeKey']}"]
    if rolls is None:
        lines.append("  made before there were dice")
        return "\n".join(lines)
    lines.append(
        # The first inventions with dice called it a score.
        f"  weirdness {rolls['weirdness']}, impact {rolls['impact']}, rarity {rolls.get('rarity', rolls.get('score'))}"
    )
    if "relation" in rolls:
        lines.append(f"  {rolls['relation']} of {rolls['relatedItem']}")
    for idea in rolls["ideas"]:
        mark = "picked" if idea == rolls["chosenIdea"] else "other idea"
        lines.append(f"  {mark}: {idea['name']}. {idea['whatItDoes']}")
    return "\n".join(lines)


def main():
    databasePath = os.environ.get("WORKSHOP_DATABASE", "inventions.db")
    if not os.path.exists(databasePath):
        sys.exit(f"There is no recipe book at {databasePath}. Run this in the folder where the workshop runs.")
    recipeBook = RecipeBook(databasePath)
    for invention in recipeBook.listAll():
        print(describeInvention(invention, recipeBook.findRolls(invention["id"])) + "\n")


if __name__ == "__main__":
    main()
