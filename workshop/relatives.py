"""Finds the recipes that are most like a new one, among the earlier inventions and Minecraft's own recipes.

This only finds what could belong together. Claude decides if it really does."""

from balance import closestInventionCount, closestMinecraftCount, lowestSimilarity, similarityToWaitFor
from ingredients import inventionPrefix, readInventionStats
from recipe import listFilledSlots, makeRecipeKey, readRecipeKey
from strength import findKind, kindsByWearSlot

# How much two different ingredients are alike if they are the same kind of thing, such as iron and diamond.
similarityOfSameKind = 0.6
materialTagEndings = ["_tool_materials", "_crafting_materials"]
materialTags = ["#minecraft:trim_materials", "#minecraft:beacon_payment_items"]
materialTagStart = "#minecraft:repairs_"
kindTags = {
    "#minecraft:enchantable/armor": "armor",
    "#minecraft:enchantable/weapon": "weapon or tool",
    "#minecraft:enchantable/mining": "weapon or tool",
    "#minecraft:logs": "log",
    "#minecraft:wool": "wool",
    "#minecraft:dyes": "dye",
    "#minecraft:flowers": "flower",
    "#minecraft:coals": "coal",
    "#minecraft:skulls": "head",
    "#minecraft:meat": "food",
    "#minecraft:fishes": "food",
    "#minecraft:sand": "loose ground",
    "#minecraft:dirt": "loose ground",
    "#minecraft:boats": "boat",
    "#minecraft:doors": "door",
}


def isMaterialTag(tag):
    hasEnding = any(tag.endswith(ending) for ending in materialTagEndings)
    return tag in materialTags or hasEnding or tag.startswith(materialTagStart)


def makeKinds(minecraftItems):
    """Which kinds of thing each of Minecraft's items is."""
    kinds = {}
    for tag in minecraftItems.tags:
        kind = "material" if isMaterialTag(tag) else kindTags.get(tag)
        if kind is not None:
            for item in minecraftItems.listItems(tag):
                kinds.setdefault(item, set()).add(kind)
    return kinds


def findKindOfInvention(definition, impact):
    if impact == "material":
        return "material"
    kind = findKind("", readInventionStats(definition))
    if kind in kindsByWearSlot.values():
        return "armor"
    if kind == "other weapons" or definition["miningSpeed"] > 1:
        return "weapon or tool"
    return kind


def countLikeness(recipe, other, comparison):
    """Adds up how much the ingredients are alike, wherever they are in the grid."""
    ingredients = [str(item) for item in listFilledSlots(recipe)]
    otherIngredients = [str(item) for item in listFilledSlots(other)]
    total = 0
    # Exact matches are taken first, so that they do not go to something that is only the same kind.
    for wantedLikeness in [1, similarityOfSameKind]:
        for name in list(ingredients):
            for otherName in otherIngredients:
                if comparison[(name, otherName)] >= wantedLikeness:
                    total += wantedLikeness
                    ingredients.remove(name)
                    otherIngredients.remove(otherName)
                    break
    return total


def countLikenessInPlace(recipe, other, comparison):
    """Adds up how much the ingredients are alike that are in the same place of the grid."""
    total = 0
    for row, otherRow in zip(recipe, other):
        for item, otherItem in zip(row, otherRow):
            if item != "" and otherItem != "":
                total += comparison[(str(item), str(otherItem))]
    return total


def compareRecipes(recipe, other, comparison):
    """From 0 for nothing in common to 1 for the same. Half of it is what is in the recipe, and half is where."""
    mirrored = [list(reversed(row)) for row in recipe]
    likeness = countLikeness(recipe, other, comparison)
    likenessInPlace = max(
        countLikenessInPlace(recipe, other, comparison), countLikenessInPlace(mirrored, other, comparison)
    )
    slotCount = max(len(listFilledSlots(recipe)), len(listFilledSlots(other)))
    return (likeness + likenessInPlace) / 2 / slotCount


def lastWord(item):
    """An oak door and an iron door both end in door, so one of them is enough to show."""
    return item.split("_")[-1]


class RelativeFinder:
    def __init__(self, recipeBook, minecraftItems):
        self.recipeBook = recipeBook
        self.minecraftItems = minecraftItems
        self.kinds = makeKinds(minecraftItems)
        self.minecraftRecipes = self.listMinecraftRecipes()

    def listMinecraftRecipes(self):
        recipes = []
        for item, facts in self.minecraftItems.items.items():
            for recipe in facts["recipes"]:
                if "rows" in recipe:
                    recipes.append((item, recipe["rows"]))
        return recipes

    def findKinds(self, item):
        if not item.startswith(inventionPrefix):
            return self.kinds.get(item, set())
        invention = self.recipeBook.findById(item.removeprefix(inventionPrefix))
        if invention is None or invention["isRemoved"]:
            return set()
        rolls = self.recipeBook.findRolls(invention["id"]) or {}
        kind = findKindOfInvention(invention["definition"], rolls.get("impact"))
        return set() if kind is None else {kind}

    def compareIngredients(self, first, second):
        """From 0 for nothing in common to 1 for the same. Each is an item, a tag, or a list of both."""
        if first == second:
            return 1
        firstItems = set(self.minecraftItems.listItems(first))
        secondItems = set(self.minecraftItems.listItems(second))
        if firstItems & secondItems:
            return 1
        firstKinds = set().union(*[self.findKinds(item) for item in firstItems])
        secondKinds = set().union(*[self.findKinds(item) for item in secondItems])
        return similarityOfSameKind if firstKinds & secondKinds else 0

    def makeComparison(self, recipe, others):
        """How much each ingredient of the recipe is like each ingredient of the others. Working that out takes a while,
        so every pair is only compared once."""
        ingredients = {str(item): item for item in listFilledSlots(recipe)}
        otherIngredients = {str(item): item for other in others for item in listFilledSlots(other)}
        return {
            (name, otherName): self.compareIngredients(item, other)
            for name, item in ingredients.items()
            for otherName, other in otherIngredients.items()
        }

    def findClosest(self, recipe, entries, highestCount):
        """Each entry is an item and its recipe. Returns the entries that are close enough, the closest ones first."""
        comparison = self.makeComparison(recipe, [rows for item, rows in entries])
        scoredEntries = []
        for item, rows in entries:
            similarity = compareRecipes(recipe, rows, comparison)
            if similarity >= lowestSimilarity:
                scoredEntries.append((similarity, item, rows))
        scoredEntries.sort(key=lambda entry: -entry[0])

        closest = []
        for similarity, item, rows in scoredEntries:
            isOneOfThoseAlready = any(lastWord(item) == lastWord(other) for other, otherRows in closest)
            if not isOneOfThoseAlready and len(closest) < highestCount:
                closest.append((item, rows))
        return closest

    def isWorthWaitingFor(self, recipe, other):
        cleanRecipe = readRecipeKey(makeRecipeKey(recipe))
        cleanOther = readRecipeKey(makeRecipeKey(other))
        comparison = self.makeComparison(cleanRecipe, [cleanOther])
        return compareRecipes(cleanRecipe, cleanOther, comparison) >= similarityToWaitFor

    def findRelatives(self, recipe):
        """Earlier inventions with a similar recipe, inventions that are an ingredient, and similar Minecraft recipes."""
        cleanRecipe = readRecipeKey(makeRecipeKey(recipe))
        ingredients = listFilledSlots(cleanRecipe)
        inventions = [
            (inventionPrefix + invention["id"], readRecipeKey(invention["recipeKey"]))
            for invention in self.recipeBook.listAll()
        ]
        closest = self.findClosest(cleanRecipe, inventions, closestInventionCount)
        for item, rows in inventions:
            if item in ingredients and (item, rows) not in closest:
                closest.append((item, rows))
        return closest + self.findClosest(cleanRecipe, self.minecraftRecipes, closestMinecraftCount)
