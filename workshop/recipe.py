"""Checks a recipe that a game sent, and turns it into the key it is stored under."""

import hashlib
import re

itemPattern = re.compile(r"#?[a-z0-9_.-]{1,64}:[a-z0-9_./-]{1,100}")
fewestIngredients = 2


def isValidRecipe(recipe):
    if not isinstance(recipe, list) or not 1 <= len(recipe) <= 3:
        return False
    if not all(isinstance(row, list) for row in recipe):
        return False

    width = len(recipe[0])
    if not 1 <= width <= 3:
        return False

    hasItem = False
    for row in recipe:
        if len(row) != width:
            return False
        for item in row:
            if not isinstance(item, str):
                return False
            if item != "":
                hasItem = True
                if not itemPattern.fullmatch(item):
                    return False
    return hasItem


def hasEnoughIngredients(recipe):
    """One item alone cannot be invented from. Counts filled slots, the same as in RecipeShape.java in the mod."""
    filledSlotCount = 0
    for row in recipe:
        for item in row:
            if item != "":
                filledSlotCount += 1
    return filledSlotCount >= fewestIngredients


def makeRecipeKey(recipe):
    """The same shape gives the same key, wherever it sits in the grid and if it is mirrored."""
    rows = [list(row) for row in recipe]

    while all(item == "" for item in rows[0]):
        rows.pop(0)
    while all(item == "" for item in rows[-1]):
        rows.pop()
    while all(row[0] == "" for row in rows):
        rows = [row[1:] for row in rows]
    while all(row[-1] == "" for row in rows):
        rows = [row[:-1] for row in rows]

    mirroredRows = [list(reversed(row)) for row in rows]
    normalText = "/".join(",".join(row) for row in rows)
    mirroredText = "/".join(",".join(row) for row in mirroredRows)
    return min(normalText, mirroredText)


def makeRecipeFingerprint(recipeKey):
    """A game can compare a crafting grid with this, but nobody can read the recipe from it."""
    return hashlib.sha256(recipeKey.encode("utf-8")).hexdigest()
