"""Rolls the dice for a new invention. The chances are in balance.py."""

import random

from balance import impactAbovePower, impactLevels, weirdnessLevels
from rarity import findPower


def rollLevel(levels):
    names = list(levels.keys())
    chances = [chance for chance, meaning in levels.values()]
    return random.choices(names, weights=chances)[0]


def limitImpact(impact, power):
    """Being just a material is always allowed."""
    if impact == "material":
        return impact
    return min(impact, power + impactAbovePower, 5)


def rollNumbers(score):
    power = findPower(score)
    return {
        "score": score,
        "power": power,
        "weirdness": rollLevel(weirdnessLevels),
        "impact": limitImpact(rollLevel(impactLevels), power),
    }
