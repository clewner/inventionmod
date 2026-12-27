"""What a player in creative mode can choose instead of leaving it to the dice and the formula."""

from balance import impactLevels, weirdnessLevels

highestChosenRarity = 1000


def areValidChoices(choices):
    """Everything that is not in there is left to the dice and the formula."""
    if not isinstance(choices, dict):
        return False
    if "weirdness" in choices and choices["weirdness"] not in list(weirdnessLevels):
        return False
    if "impact" in choices and choices["impact"] not in list(impactLevels):
        return False
    if "rarity" in choices:
        rarity = choices["rarity"]
        isNumber = isinstance(rarity, (int, float)) and not isinstance(rarity, bool)
        return isNumber and 0 <= rarity <= highestChosenRarity
    return True
