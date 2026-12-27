"""Rolls the dice for a new invention. The chances are in balance.py."""

import random

from balance import impactLevels, weirdnessLevels


def rollLevel(levels):
    names = list(levels.keys())
    chances = [chance for chance, meaning in levels.values()]
    return random.choices(names, weights=chances)[0]


def rollNumbers():
    return {"weirdness": rollLevel(weirdnessLevels), "impact": rollLevel(impactLevels)}
