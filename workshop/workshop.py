"""The shared workshop. Every game with the mod talks to this, so everyone has the same inventions."""

import datetime
import logging
import os
import threading
import time
import uuid

from flask import Flask, jsonify, request

from choices import areValidChoices
from ingredients import IngredientBook
from library import Library
from rarity import MinecraftItems, combineScores, countImportantItems
from recipe import hasEnoughIngredients, isValidRecipe, listFilledSlots, makeRecipeFingerprint, makeRecipeKey
from relatives import RelativeFinder
from rolls import rollLuck, rollNumbers

logger = logging.getLogger("workshop")
highestRepairCount = 3
changesPerPage = 100
highestWaitingSeconds = 600


def hideRecipe(invention):
    """What games get to see. Players have to find out the recipes by themselves, so those stay here."""
    definition = dict(invention["definition"])
    # The inventor's notes often talk about the ingredients.
    definition.pop("designNotes", None)
    # Games get the compiled code, so they do not need the source.
    definition.pop("code", None)
    return {
        "id": invention["id"],
        "recipeFingerprint": makeRecipeFingerprint(invention["recipeKey"]),
        "revision": invention["revision"],
        "changeNumber": invention["changeNumber"],
        "isRemoved": invention["isRemoved"],
        "definition": definition,
    }


def createWorkshop(
    recipeBook, inventor, inventionsPerDay=200, inventionsPerDayForOneAddress=30, allowsCreativeChoices=True
):
    application = Flask(__name__)
    application.config["MAX_CONTENT_LENGTH"] = 16 * 1024

    minecraftItems = MinecraftItems()
    ingredientBook = IngredientBook(recipeBook, minecraftItems, inventor)
    relativeFinder = RelativeFinder(recipeBook, minecraftItems)
    lock = threading.Lock()
    # The recipe by its key, and an event that is set when it is done.
    recipesInProgress = {}
    repairsInProgress = set()
    failedRecipes = {}

    def tryToSpend():
        today = datetime.date.today().isoformat()
        limits = {
            "everyone": inventionsPerDay,
            f"address {request.remote_addr}": inventionsPerDayForOneAddress,
        }
        return recipeBook.tryToUse(today, limits)

    def rollForRecipe(scores, choices):
        """The dice and the formula decide everything that nobody chose."""
        luck = 1 if "rarity" in choices else rollLuck(scores)
        rarity = choices.get("rarity", round(combineScores(scores) * luck, 1))
        rolls = rollNumbers(rarity)
        rolls["luck"] = luck
        rolls["rarity"] = rarity
        for name in ["weirdness", "impact"]:
            if name in choices:
                rolls[name] = choices[name]
        return rolls

    def waitForRelatives(recipe, earlierRecipes):
        """Someone may be inventing a similar recipe at this moment. Then that one has to be ready first, or the two could
        never match. It only waits for recipes that started earlier, so two of them never wait for each other."""
        endTime = time.monotonic() + highestWaitingSeconds
        for earlierRecipe, isDone in earlierRecipes:
            if relativeFinder.isWorthWaitingFor(recipe, earlierRecipe):
                isDone.wait(max(0, endTime - time.monotonic()))

    def findRelative(recipe, ingredients, rolls, library):
        """If the recipe belongs with something that exists already, that decides the idea, the weirdness and the impact."""
        relatives = ingredientBook.describeRelatives(relativeFinder.findRelatives(recipe))
        relation = inventor.findRelation(recipe, ingredients, relatives, library) if relatives else None
        if relation is None:
            return None
        relative = ingredientBook.readRelative(relation["relatedItem"])
        idea = {"name": relation["name"], "whatItDoes": relation["whatItDoes"]}
        rolls["relation"] = relation["relation"]
        rolls["relatedItem"] = relation["relatedItem"]
        rolls["ideas"] = [idea]
        rolls["chosenIdea"] = idea
        if relative["rolls"] is not None:
            rolls["weirdness"] = relative["rolls"]["weirdness"]
            rolls["impact"] = relative["rolls"]["impact"]
        else:
            # Minecraft's own items have no numbers. Another material for one of them is the most obvious thing to make.
            rolls["weirdness"] = 1
            impact = inventor.judgeImpact(idea)
            rolls["impact"] = impact if impact == "material" else int(impact)
        return relative

    def inventInBackground(recipeKey, recipe, choices, earlierRecipes):
        library = None
        try:
            waitForRelatives(recipe, earlierRecipes)
            items = listFilledSlots(recipe)
            scores = ingredientBook.listScores(items)
            rolls = rollForRecipe(scores, choices)
            # Nobody can get more rare things out of a recipe than they put in.
            rolls["highestCount"] = countImportantItems(scores)
            ingredients = ingredientBook.describe(items)
            library = Library(recipeBook, minecraftItems, ingredientBook)
            # Someone who chose the weirdness or the impact wants to see that, and not a match.
            isFree = "weirdness" not in choices and "impact" not in choices
            relative = findRelative(recipe, ingredients, rolls, library) if isFree else None
            if relative is None:
                rolls["ideas"], rolls["chosenIdea"] = inventor.findIdea(recipe, ingredients, rolls)
            rareInventions = ingredientBook.listRareInventions(rolls["rarity"])
            definition = inventor.build(recipe, ingredients, rolls, rareInventions, relative, library)
            definition["craftedCount"] = min(definition["craftedCount"], rolls["highestCount"])
            itemScore = round(combineScores(scores, definition["craftedCount"]) * rolls["luck"], 1)
            rolls["itemRarity"] = choices.get("rarity", itemScore)
            inventionId = uuid.uuid4().hex[:12]
            recipeBook.addRolls(inventionId, rolls)
            recipeBook.add(recipeKey, inventionId, definition)
        except Exception:
            logger.exception("Could not invent %s", recipeKey)
            with lock:
                failedRecipes[recipeKey] = "The inventor could not finish this one. Try again."
        finally:
            if library is not None:
                library.close()
            with lock:
                recipesInProgress.pop(recipeKey)[1].set()

    def repairInBackground(invention, errorText):
        try:
            definition = inventor.repair(invention["definition"], errorText)
            definition["craftedCount"] = invention["definition"]["craftedCount"]
            recipeBook.replaceDefinition(invention["id"], definition)
        except Exception:
            logger.exception("Could not repair %s", invention["id"])
        finally:
            with lock:
                repairsInProgress.discard(invention["id"])

    @application.post("/inventions")
    def requestInvention():
        """Games call this again every few seconds until the status is no longer 'inventing'."""
        body = request.get_json(silent=True)
        recipe = body.get("recipe") if isinstance(body, dict) else None
        if not isValidRecipe(recipe):
            return jsonify(status="failed", message="That is not a valid recipe."), 400
        recipeKey = makeRecipeKey(recipe)
        choices = body.get("choices", {})
        if not areValidChoices(choices):
            return jsonify(status="failed", message="That cannot be chosen."), 400
        if not allowsCreativeChoices:
            choices = {}

        with lock:
            invention = recipeBook.findByRecipe(recipeKey)
            if invention is not None:
                return jsonify(status="ready", invention=hideRecipe(invention))
            # Inventions from one item that were made before this rule are found above, so they still work.
            if not hasEnoughIngredients(recipe):
                return jsonify(status="failed", message="At least two slots have to be filled."), 400
            if recipeKey in recipesInProgress:
                return jsonify(status="inventing")
            if recipeKey in failedRecipes:
                return jsonify(status="failed", message=failedRecipes.pop(recipeKey))
            if not tryToSpend():
                return jsonify(status="failed", message="The workshop is out of ideas for today."), 429
            earlierRecipes = list(recipesInProgress.values())
            recipesInProgress[recipeKey] = (recipe, threading.Event())

        details = (recipeKey, recipe, choices, earlierRecipes)
        threading.Thread(target=inventInBackground, args=details, daemon=True).start()
        return jsonify(status="inventing")

    @application.post("/axes")
    def showAxes():
        """For creative mode: how rare a recipe is, and what was used if it was invented already."""
        body = request.get_json(silent=True)
        recipe = body.get("recipe") if isinstance(body, dict) else None
        if not isValidRecipe(recipe):
            return jsonify(status="failed"), 400
        answer = {"rarity": ingredientBook.scoreWithoutGuessing(listFilledSlots(recipe)), "used": None}
        invention = recipeBook.findByRecipe(makeRecipeKey(recipe))
        rolls = recipeBook.findRolls(invention["id"]) if invention is not None else None
        if rolls is not None:
            # The first inventions with dice have no rarity.
            answer["used"] = {
                "weirdness": rolls["weirdness"], "impact": str(rolls["impact"]), "rarity": rolls.get("rarity"),
            }
        return jsonify(answer)

    @application.get("/inventions")
    def listInventions():
        changeNumber = request.args.get("after", default=0, type=int)
        changes = recipeBook.listChangesAfter(changeNumber, changesPerPage)
        return jsonify(bookId=recipeBook.bookId, inventions=[hideRecipe(invention) for invention in changes])

    @application.post("/inventions/<inventionId>/problems")
    def reportProblem(inventionId):
        body = request.get_json(silent=True)
        if not isinstance(body, dict):
            return jsonify(status="failed"), 400
        invention = recipeBook.findById(inventionId)
        if invention is None:
            return jsonify(status="failed"), 404

        with lock:
            isOldReport = body.get("revision") != invention["revision"]
            isBusy = inventionId in repairsInProgress
            if invention["isRemoved"] or isOldReport or isBusy or invention["repairCount"] >= highestRepairCount or not tryToSpend():
                return jsonify(status="ignored")
            repairsInProgress.add(inventionId)
            recipeBook.countRepair(inventionId)

        errorText = str(body.get("error", ""))[:2000]
        threading.Thread(target=repairInBackground, args=(invention, errorText), daemon=True).start()
        return jsonify(status="repairing")

    return application


def startWorkshop():
    from codeLab import makeCodeLab
    from inventor import Inventor
    from recipeBook import RecipeBook

    logging.basicConfig(level=logging.INFO)
    recipeBook = RecipeBook(os.environ.get("WORKSHOP_DATABASE", "inventions.db"))
    workshop = createWorkshop(
        recipeBook,
        Inventor(makeCodeLab()),
        inventionsPerDay=int(os.environ.get("INVENTIONS_PER_DAY", "200")),
        inventionsPerDayForOneAddress=int(os.environ.get("INVENTIONS_PER_DAY_FOR_ONE_ADDRESS", "30")),
        allowsCreativeChoices=os.environ.get("ALLOW_CREATIVE_CHOICES", "yes") != "no",
    )
    workshop.run(
        host=os.environ.get("WORKSHOP_HOST", "127.0.0.1"),
        port=int(os.environ.get("PORT", "8787")),
        threaded=True,
    )


if __name__ == "__main__":
    startWorkshop()
