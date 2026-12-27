"""Works out how rare things are. Minecraft's own items go from 0 to 100, and inventions can go higher.

The scores of raw things are in balance.py."""

import fnmatch
import json
from pathlib import Path

from balance import closeItemDivisor, closeItemPercent, luckItemPercent, middleItemDivisor, middleItemPercent, rawScores

itemsFile = Path(__file__).with_name("minecraftItems.json")
minecraftPrefix = "minecraft:"
# Smaller steps than this are only rounding.
smallestChange = 0.01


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


def combineScores(ingredientScores, madeCount=1):
    """How rare each thing is that a recipe makes: as rare as the rarest ingredient, plus a little for others that are
    nearly as rare. If the recipe makes several things, they share that extra score."""
    scores = sorted(ingredientScores)
    rarestScore = scores.pop()
    extraScore = 0
    for score in scores:
        if score > rarestScore * closeItemPercent / 100:
            extraScore += rarestScore / closeItemDivisor
        elif score >= rarestScore * middleItemPercent / 100:
            extraScore += rarestScore / middleItemDivisor
    return rarestScore + extraScore / madeCount


def countImportantItems(ingredientScores):
    """How many ingredients count: the rarest one, and those that add something to its score."""
    lowestScore = max(ingredientScores) * middleItemPercent / 100
    return len([score for score in ingredientScores if score >= lowestScore])


def canHaveLuck(ingredientScores):
    """Only if another ingredient is nearly as rare as the rarest one. So adding a stick is not a new chance."""
    scores = sorted(ingredientScores)
    rarestScore = scores.pop()
    return len(scores) > 0 and scores[-1] > rarestScore * luckItemPercent / 100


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
        for recipe in self.items[item]["recipes"]:
            ingredientScores = [self.scoreCheapest(ingredient, scores) for ingredient in recipe["ingredients"]]
            if None not in ingredientScores:
                possibleScores.append(combineScores(ingredientScores, recipe["count"]))
        return min(100, *possibleScores) if possibleScores else None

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
                isNew = item not in scores
                if score is not None and (isNew or score < scores[item] - smallestChange):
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


if __name__ == "__main__":
    # Shows the score of every item, so that you can look for one that feels wrong.
    minecraftItems = MinecraftItems()
    for item, score in sorted(minecraftItems.scores.items(), key=lambda entry: (entry[1], entry[0])):
        print(f"{score:5.1f}  {item.removeprefix(minecraftPrefix)}")
    print("Without a score:", ", ".join(minecraftItems.listUnscored()) or "none")
