"""Works out how rare a recipe is, from 0 to 100. The scores of raw things are in balance.py."""

import fnmatch
import json
from pathlib import Path

from balance import highestBonusForOthers, powerLevels, rawScores

itemsFile = Path(__file__).with_name("minecraftItems.json")
minecraftPrefix = "minecraft:"


class ScoreProblem(Exception):
    pass


def findRawScore(shortName):
    """A full name in balance.py wins over a name with a *. Of several with a *, the longest wins."""
    bestPattern = None
    bestScore = None
    for score, patterns in rawScores.items():
        if shortName in patterns:
            return score
        for pattern in patterns:
            isLonger = bestPattern is None or len(pattern) > len(bestPattern)
            if "*" in pattern and isLonger and fnmatch.fnmatchcase(shortName, pattern):
                bestPattern = pattern
                bestScore = score
    return bestScore


def findPower(score):
    power = 1
    for level, (lowestScore, meaning) in powerLevels.items():
        if score >= lowestScore:
            power = level
    return power


class MinecraftItems:
    """What Minecraft itself knows about its items, and how rare each of them is."""

    def __init__(self):
        content = json.loads(itemsFile.read_text(encoding="utf-8"))
        self.tags = content["tags"]
        self.items = content["items"]
        self.scores = self.makeScores()

    def listItems(self, name):
        """The items that fit in one slot of a recipe. The name can be an item, a tag, or a list of both."""
        if isinstance(name, list):
            names = name
        elif name.startswith("#"):
            names = self.tags.get(name, [])
        else:
            return [name]
        return [item for inner in names for item in self.listItems(inner)]

    def scoreCheapest(self, name, scores):
        """The score of the easiest item that fits in the slot, or None if none of them has a score yet."""
        knownScores = [scores[item] for item in self.listItems(name) if item in scores]
        return min(knownScores) if knownScores else None

    def scoreCrafted(self, item, scores):
        """The score of the easiest way to make it, or None if that is not known yet."""
        possibleScores = []
        for ingredients in self.items[item]["recipes"]:
            ingredientScores = [self.scoreCheapest(ingredient, scores) for ingredient in ingredients]
            if None not in ingredientScores:
                possibleScores.append(max(ingredientScores))
        return min(possibleScores) if possibleScores else None

    def makeScores(self):
        rawItems = {}
        for item in self.items:
            score = findRawScore(item.removeprefix(minecraftPrefix))
            if score is not None:
                rawItems[item] = score

        # Things are made from things that are made from things, so this goes on until nothing changes any more.
        scores = dict(rawItems)
        hasChanged = True
        while hasChanged:
            hasChanged = False
            for item in self.items:
                if item in rawItems:
                    continue
                score = self.scoreCrafted(item, scores)
                if score is not None and score != scores.get(item):
                    scores[item] = score
                    hasChanged = True
        return scores

    def listUnscored(self):
        return [item for item in self.items if item not in self.scores]

    def findScore(self, name):
        """The name is as in a recipe, so it can also be a tag such as #minecraft:planks. None if it is unknown."""
        return self.scoreCheapest(name, self.scores)

    def findStats(self, name):
        return self.items.get(name, {}).get("stats", {})


def scoreRecipe(ingredientScores):
    """The rarest ingredient decides. The others add a little, and more if they are nearly as rare."""
    sortedScores = sorted(ingredientScores, reverse=True)
    rarest = sortedScores[0]
    if rarest == 0:
        return 0
    others = sum(sortedScores[1:]) / rarest
    # There can be 8 others.
    bonus = highestBonusForOthers * others / 8
    return min(100, round(rarest + bonus))


if __name__ == "__main__":
    # Shows the score of every item, so that you can look for one that feels wrong.
    minecraftItems = MinecraftItems()
    for item, score in sorted(minecraftItems.scores.items(), key=lambda entry: (entry[1], entry[0])):
        print(f"{score:3}  power {findPower(score)}  {item.removeprefix(minecraftPrefix)}")
    print("Without a score:", ", ".join(minecraftItems.listUnscored()) or "none")
