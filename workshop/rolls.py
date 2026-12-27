"""Rolls the dice for a new invention. The chances are in balance.py."""

import random

from balance import highestLuckPercent, impactLevels, rarityForDoubleGrowth, weirdnessLevels
from rarity import canHaveLuck


def readChances(levels):
    return {name: chance for name, (chance, meaning) in levels.items()}


def findImpactChances(rarity):
    """Each level gets more likely than the one below it by the same factor, which grows with the rarity."""
    startChances = readChances(impactLevels)
    materialChance = startChances.pop("material")
    growth = 1 + rarity / rarityForDoubleGrowth
    grownChances = {level: chance * growth ** level for level, chance in startChances.items()}

    # Together, the levels stay as likely as they were.
    scale = sum(startChances.values()) / sum(grownChances.values())
    chances = {level: chance * scale for level, chance in grownChances.items()}
    chances["material"] = materialChance
    return chances


def rollLevel(chances):
    return random.choices(list(chances.keys()), weights=list(chances.values()))[0]


def rollLuck(ingredientScores):
    """The rarity of the recipe is multiplied by this."""
    if not canHaveLuck(ingredientScores):
        return 1
    return 1 + random.uniform(-highestLuckPercent, highestLuckPercent) / 100


def rollNumbers(rarity):
    return {"weirdness": rollLevel(readChances(weirdnessLevels)), "impact": rollLevel(findImpactChances(rarity))}
