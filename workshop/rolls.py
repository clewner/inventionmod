"""Rolls the dice for a new invention. The chances are in balance.py."""

import random

from balance import highestLuckPercent, impactLevels, weirdnessLevels


def rollLevel(levels):
    names = list(levels.keys())
    chances = [chance for chance, meaning in levels.values()]
    return random.choices(names, weights=chances)[0]


def rollNumbers():
    luckPercent = random.uniform(-highestLuckPercent, highestLuckPercent)
    return {
        "weirdness": rollLevel(weirdnessLevels),
        "impact": rollLevel(impactLevels),
        # The rarity of the recipe is multiplied by this.
        "luck": 1 + luckPercent / 100,
    }
