"""Finds out what matters about the ingredients of a recipe: how rare they are, and how strong."""

from rarity import combineScores, scoreOneOf

inventionPrefix = "inventionmod:invention/"
# For an earlier invention that was removed, so that its recipe is not known any more.
scoreOfLostRecipe = 20
strengthNames = [
    "attackDamage", "attackSpeed", "miningSpeed", "wearSlot", "armorPoints", "armorToughness", "knockbackResistance",
    "durability",
]
# These values mean that the invention does not have that ability at all.
emptyValues = [None, 0, "none"]
# Above this, Minecraft has nothing to compare with.
highestMinecraftScore = 100
neighborCount = 3


def listFilledSlots(recipe):
    return [item for row in recipe for item in row if item != ""]


def readRecipeKey(recipeKey):
    """Lists the filled slots again. A / separates rows, but it can also be a part of a name."""
    items = []
    for text in recipeKey.split(","):
        for piece in text.split("/"):
            if ":" in piece:
                items.append(piece)
            elif piece != "" and items:
                items[-1] += "/" + piece
    return items


def readInventionStats(definition):
    stats = {}
    for name in strengthNames:
        value = definition.get(name)
        if value not in emptyValues:
            stats[name] = value
    # Things that do not hit or dig have these values, which are the same as bare hands.
    if definition["attackDamage"] <= 1:
        stats.pop("attackDamage", None)
        stats.pop("attackSpeed", None)
    if definition["miningSpeed"] <= 1:
        stats.pop("miningSpeed", None)
    if definition["food"] is not None:
        stats["nutrition"] = definition["food"]["nutrition"]
        stats["saturation"] = definition["food"]["saturation"]
    return stats


class IngredientBook:
    def __init__(self, recipeBook, minecraftItems, inventor):
        self.recipeBook = recipeBook
        self.minecraftItems = minecraftItems
        self.inventor = inventor

    def findInvention(self, item):
        if not item.startswith(inventionPrefix):
            return None
        return self.recipeBook.findById(item.removeprefix(inventionPrefix))

    def scoreInvention(self, invention):
        """An invention is as rare as the recipe that made it, and less rare if the recipe makes many."""
        if invention["isRemoved"]:
            return scoreOfLostRecipe
        rolls = self.recipeBook.findRolls(invention["id"])
        if rolls is not None and "luck" in rolls:
            recipeScore = rolls["rarity"]
        else:
            # Inventions from before there was luck never got a lasting score, or one that was worked out differently.
            recipeScore = self.scoreItems(readRecipeKey(invention["recipeKey"]))
        return scoreOneOf(recipeScore, invention["definition"]["craftedCount"])

    def guessScore(self, item):
        """Items from other mods are not in Minecraft's own list, so Claude guesses once, and that is kept."""
        score = self.recipeBook.findGuessedScore(item)
        if score is None:
            score = self.inventor.guessScore(item)
            self.recipeBook.addGuessedScore(item, score)
        return score

    def scoreItem(self, item):
        invention = self.findInvention(item)
        if invention is not None:
            return self.scoreInvention(invention)
        score = self.minecraftItems.findScore(item)
        return self.guessScore(item) if score is None else score

    def scoreItems(self, items):
        return combineScores([self.scoreItem(item) for item in items])

    def listRareInventions(self, score):
        """The earlier inventions that are about as rare, if the score is higher than anything in Minecraft."""
        if score <= highestMinecraftScore:
            return []
        lessRare = []
        rarer = []
        for invention in self.recipeBook.listAll():
            rolls = self.recipeBook.findRolls(invention["id"])
            if invention["isRemoved"] or rolls is None or rolls["impact"] == "material":
                continue
            # The numbers of inventions from before there was luck were chosen with other scores.
            rarity = rolls["rarity"] if "luck" in rolls else 0
            if rarity <= highestMinecraftScore:
                continue
            definition = invention["definition"]
            facts = {
                "rarity": rarity,
                "description": definition["description"],
                "stats": readInventionStats(definition),
            }
            if rarity <= score:
                lessRare.append(facts)
            else:
                rarer.append(facts)
        lessRare.sort(key=lambda facts: facts["rarity"])
        rarer.sort(key=lambda facts: facts["rarity"])
        return lessRare[-neighborCount:] + rarer[:neighborCount]

    def describe(self, items):
        """What Claude gets to know about each ingredient. The numbers are only for building."""
        descriptions = {}
        for item in items:
            invention = self.findInvention(item)
            if invention is None:
                descriptions[item] = {
                    "rarity": round(self.scoreItem(item)),
                    "stats": self.minecraftItems.findStats(item),
                }
                continue
            definition = invention["definition"]
            descriptions[item] = {
                "earlierInvention": definition["name"],
                "description": definition["description"],
                "rarity": round(self.scoreItem(item)),
                "stats": readInventionStats(definition),
            }
            rolls = self.recipeBook.findRolls(invention["id"])
            if rolls is not None:
                descriptions[item]["idea"] = rolls["chosenIdea"]["whatItDoes"]
                descriptions[item]["isJustAMaterial"] = rolls["impact"] == "material"
        return descriptions
