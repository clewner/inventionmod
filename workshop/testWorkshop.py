import copy
import json
import tempfile
import time
import unittest
import unittest.mock
from pathlib import Path
from types import SimpleNamespace

from artRenderer import drawOverlay, drawTexture, sheetAsBase64
from balance import impactLevels, weirdnessLevels
from bodyRenderer import drawBodies
from demoInventions import (
    blastTotem,
    bobberRod,
    gadgetPack,
    lookoutScope,
    loopStone,
    plankPaddle,
    saddleCart,
    sproutCrate,
    switchboard,
)
from giveBodies import giveBodies
from improveInvention import findByName, improveInvention
from ingredients import IngredientBook
from inventionFormat import findProblems
from inventor import Inventor, InventingFailed, applyArtReview, applyNewBodies, hideNumbers, highestAttemptCount
from library import Library
from listInventions import describeInvention
from rarity import MinecraftItems, canHaveLuck, combineScores, countImportantItems
from recipe import isValidRecipe, makeRecipeFingerprint, makeRecipeKey, readRecipeKey
from recipeBook import RecipeBook
from relatives import RelativeFinder
from rolls import findImpactChances, readChances
from startFresh import setAside
from strength import describeSimilarItems
from workshop import createWorkshop

paddle = {
    "designNotes": "A paddle.",
    "name": "Plank Paddle",
    "description": "Hit things to bounce them away.",
    "craftedCount": 1,
    "maxStackSize": 1,
    "durability": 60,
    "shimmers": False,
    "heldLikeTool": True,
    "attackDamage": 2,
    "attackSpeed": 1.6,
    "toolType": "none",
    "miningSpeed": 1,
    "wearSlot": "none",
    "armorPoints": 0,
    "armorToughness": 0,
    "knockbackResistance": 0,
    "food": None,
    "itemTexture": "paddle",
    "textures": [{"id": "paddle", "palette": [{"symbol": "a", "color": "#b8945f"}], "rows": ["a" * 8 + "." * 8] * 16}],
    "block": None,
    "entities": [],
    "overlays": [],
    "script": "",
}

planksAndStick = [["#minecraft:planks", "", "minecraft:stick"], ["#minecraft:planks", "#minecraft:planks", ""]]


class FakeInventor:
    def __init__(self):
        self.inventCount = 0
        self.guessCount = 0
        self.shouldFail = False
        self.relation = None
        self.isGoodMaterial = True
        self.relatives = []
        self.relative = None

    def findRelation(self, recipe, ingredients, relatives, library):
        self.relatives = relatives
        return self.relation

    def makesSenseAsMaterial(self, recipe, ingredients):
        return self.isGoodMaterial

    def judgeImpact(self, idea):
        return "2"

    def findIdea(self, recipe, ingredients, rolls, earlierIdeas):
        self.ingredients = ingredients
        idea = {"name": "Paddle", "whatItDoes": "It paddles."}
        return [idea], idea

    def guessScore(self, item):
        self.guessCount += 1
        return 55

    def build(self, recipe, ingredients, rolls, rareInventions, relative=None, library=None):
        self.relative = relative
        self.rareInventions = rareInventions
        self.inventCount += 1
        time.sleep(0.1)
        if self.shouldFail:
            raise RuntimeError("no idea")
        return copy.deepcopy(paddle)

    def repair(self, invention, errorText):
        repaired = copy.deepcopy(invention)
        repaired["script"] = "// repaired"
        return repaired


class WorkshopTest(unittest.TestCase):
    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        self.inventor = FakeInventor()
        self.recipeBook = RecipeBook(str(Path(self.folder.name) / "test.db"))
        self.client = createWorkshop(self.recipeBook, self.inventor, 5, 4).test_client()

    def tearDown(self):
        self.recipeBook.connection.close()
        self.folder.cleanup()

    def requestUntilDone(self, recipe):
        for attempt in range(100):
            answer = self.client.post("/inventions", json={"recipe": recipe}).get_json()
            if answer["status"] != "inventing":
                return answer
            time.sleep(0.02)
        self.fail("The invention never finished.")

    def testSameRecipeIsInventedOnlyOnce(self):
        first = self.requestUntilDone(planksAndStick)
        mirrored = [list(reversed(row)) for row in planksAndStick]
        second = self.requestUntilDone(mirrored)
        self.assertEqual("ready", first["status"])
        self.assertEqual(first["invention"]["id"], second["invention"]["id"])
        self.assertEqual(1, self.inventor.inventCount)

    def testFailureIsReportedAndCanBeTriedAgain(self):
        self.inventor.shouldFail = True
        self.assertEqual("failed", self.requestUntilDone(planksAndStick)["status"])
        self.inventor.shouldFail = False
        self.assertEqual("ready", self.requestUntilDone(planksAndStick)["status"])

    def testOtherGamesSeeNewAndRepairedInventions(self):
        invention = self.requestUntilDone(planksAndStick)["invention"]
        changes = self.client.get("/inventions?after=0").get_json()["inventions"]
        self.assertEqual([invention["id"]], [change["id"] for change in changes])

        address = f"/inventions/{invention['id']}/problems"
        self.assertEqual("repairing", self.client.post(address, json={"revision": 1, "error": "x"}).get_json()["status"])
        time.sleep(0.1)
        self.assertEqual("ignored", self.client.post(address, json={"revision": 1, "error": "x"}).get_json()["status"])
        changes = self.client.get(f"/inventions?after={invention['changeNumber']}").get_json()["inventions"]
        self.assertEqual(2, changes[0]["revision"])

    def testInventorIsToldAboutInventedIngredients(self):
        invention = self.requestUntilDone(planksAndStick)["invention"]
        ingredient = f"inventionmod:invention/{invention['id']}"
        self.requestUntilDone([[ingredient, ingredient]])
        self.assertEqual(paddle["name"], self.inventor.ingredients[ingredient]["earlierInvention"])
        self.assertEqual({"attackDamage": 2, "attackSpeed": 1.6, "durability": 60}, self.inventor.ingredients[ingredient]["stats"])

    def testDiceAreKeptInTheWorkshop(self):
        invention = self.requestUntilDone([["minecraft:diamond", "minecraft:dirt"]])["invention"]
        rolls = self.recipeBook.findRolls(invention["id"])
        # Dirt is not rare enough for luck.
        self.assertEqual(1, rolls["luck"])
        self.assertEqual(50, rolls["rarity"])
        second = self.requestUntilDone([["minecraft:diamond", "minecraft:diamond"]])["invention"]
        secondRolls = self.recipeBook.findRolls(second["id"])
        self.assertTrue(0.95 <= secondRolls["luck"] <= 1.05)
        self.assertAlmostEqual((50 + 50 / 75) * secondRolls["luck"], secondRolls["rarity"], 1)
        self.assertIn("picked: Paddle", describeInvention(self.recipeBook.findById(invention["id"]), rolls))
        self.assertNotIn("weirdness", str(self.client.get("/inventions?after=0").get_json()))

        # An invention keeps its score as an ingredient. One from before there was luck is as rare as its recipe.
        self.recipeBook.add("minecraft:diamond,minecraft:dirt,minecraft:dirt", "oldone", copy.deepcopy(paddle))
        for inventionId, rarity in [(invention["id"], rolls["rarity"]), ("oldone", 50)]:
            newer = self.requestUntilDone([[f"inventionmod:invention/{inventionId}", "minecraft:sand"]])["invention"]
            newerRolls = self.recipeBook.findRolls(newer["id"])
            self.assertAlmostEqual(rarity * newerRolls["luck"], newerRolls["rarity"], 1)

    def testInventionsCanBeRarerThanMinecraft(self):
        eggs = [["minecraft:dragon_egg"] * 3] * 3
        makeRolls = lambda rarity: {"weirdness": 2, "impact": 3}
        noLuck = lambda scores: 1
        with unittest.mock.patch("workshop.rollNumbers", makeRolls), unittest.mock.patch("workshop.rollLuck", noLuck):
            first = self.requestUntilDone(eggs)["invention"]
        self.assertEqual(110.7, self.recipeBook.findRolls(first["id"])["rarity"])
        self.assertEqual([], self.inventor.rareInventions)

        # A stick more changes nothing, and the earlier invention shows which numbers fit.
        ingredient = f"inventionmod:invention/{first['id']}"
        with unittest.mock.patch("workshop.rollNumbers", makeRolls):
            second = self.requestUntilDone([[ingredient, "minecraft:stick"]])["invention"]
        self.assertEqual(110.7, self.recipeBook.findRolls(second["id"])["rarity"])
        self.assertEqual([110.7], [facts["rarity"] for facts in self.inventor.rareInventions])

    def testLuckIsNotShared(self):
        severalPaddles = {**paddle, "craftedCount": 4, "maxStackSize": 64, "durability": 0}
        self.inventor.build = lambda *details: copy.deepcopy(severalPaddles)
        with unittest.mock.patch("workshop.rollLuck", lambda scores: 1.05):
            invention = self.requestUntilDone([["minecraft:diamond"] * 3] * 3)["invention"]
        rolls = self.recipeBook.findRolls(invention["id"])
        self.assertEqual(round((50 + 8 * 50 / 75) * 1.05, 1), rolls["rarity"])
        self.assertEqual(round((50 + 2 * 50 / 75) * 1.05, 1), rolls["itemRarity"])

    def testNobodyGetsMoreOutThanTheyPutIn(self):
        severalPaddles = {**paddle, "craftedCount": 8, "maxStackSize": 64, "durability": 0}
        self.inventor.build = lambda *details: copy.deepcopy(severalPaddles)
        for recipe, count in [([["minecraft:nether_star", "minecraft:stick"]], 1), ([["minecraft:diamond"] * 3], 3)]:
            invention = self.requestUntilDone(recipe)["invention"]
            self.assertEqual(count, invention["definition"]["craftedCount"])

    def testCreativePlayersCanChoose(self):
        recipe = [["minecraft:dirt", "minecraft:stick"]]
        choices = {"weirdness": 6, "impact": "material", "rarity": 120}
        for wrong in [{"weirdness": 7}, {"impact": [1]}, {"rarity": -1}, {"rarity": "high"}, 3]:
            answer = self.client.post("/inventions", json={"recipe": recipe, "choices": wrong})
            self.assertEqual(400, answer.status_code)

        before = self.client.post("/axes", json={"recipe": recipe}).get_json()
        self.assertEqual({"rarity": 1, "used": None}, before)
        self.client.post("/inventions", json={"recipe": recipe, "choices": choices})
        invention = self.requestUntilDone(recipe)["invention"]
        after = self.client.post("/axes", json={"recipe": recipe}).get_json()
        self.assertEqual({"rarity": 1, "used": {**choices, "relatedItem": None}}, after)
        self.assertEqual(120, self.recipeBook.findRolls(invention["id"])["itemRarity"])

    def testRelatedInventionKeepsWeirdnessAndImpact(self):
        ironPaddle = [["minecraft:iron_ingot", "minecraft:iron_ingot"], ["", "minecraft:stick"]]
        diamondPaddle = [["minecraft:diamond", "minecraft:diamond"], ["", "minecraft:stick"]]
        first = self.requestUntilDone(ironPaddle)["invention"]
        firstRolls = self.recipeBook.findRolls(first["id"])
        firstItem = "inventionmod:invention/" + first["id"]

        self.inventor.relation = {
            "relation": "sameInOtherMaterial", "relatedItem": firstItem, "name": "Diamond Paddle", "whatItDoes": "Paddles.",
        }
        second = self.requestUntilDone(diamondPaddle)["invention"]
        secondRolls = self.recipeBook.findRolls(second["id"])
        self.assertEqual(firstItem, self.inventor.relatives[0]["item"])
        self.assertEqual("Plank Paddle", self.inventor.relative["definition"]["name"])
        self.assertEqual(firstRolls["weirdness"], secondRolls["weirdness"])
        self.assertEqual(firstRolls["impact"], secondRolls["impact"])
        self.assertGreater(secondRolls["rarity"], firstRolls["rarity"])
        self.assertEqual("Diamond Paddle", secondRolls["chosenIdea"]["name"])

        # Who chooses the weirdness does not want a match.
        goldPaddle = [["minecraft:gold_ingot", "minecraft:gold_ingot"], ["", "minecraft:stick"]]
        self.client.post("/inventions", json={"recipe": goldPaddle, "choices": {"weirdness": 6}})
        third = self.requestUntilDone(goldPaddle)["invention"]
        self.assertIsNone(self.inventor.relative)
        self.assertNotIn("relation", self.recipeBook.findRolls(third["id"]))

    def testNewMaterialForAMinecraftItem(self):
        self.inventor.relation = {
            "relation": "sameInOtherMaterial", "relatedItem": "minecraft:diamond_sword", "name": "Emerald Sword",
            "whatItDoes": "A sword.",
        }
        invention = self.requestUntilDone([["minecraft:emerald"], ["minecraft:emerald"], ["minecraft:stick"]])["invention"]
        rolls = self.recipeBook.findRolls(invention["id"])
        self.assertEqual((1, 2), (rolls["weirdness"], rolls["impact"]))
        self.assertEqual(7, self.inventor.relative["stats"]["attackDamage"])

    def testSimilarRecipesAreInventedOneAfterTheOther(self):
        ironPaddle = [["minecraft:iron_ingot", "minecraft:iron_ingot"], ["", "minecraft:stick"]]
        diamondPaddle = [["minecraft:diamond", "minecraft:diamond"], ["", "minecraft:stick"]]
        self.client.post("/inventions", json={"recipe": ironPaddle})
        self.client.post("/inventions", json={"recipe": diamondPaddle})
        self.requestUntilDone(diamondPaddle)
        self.assertEqual("Plank Paddle", self.inventor.relatives[0]["name"])

    def testOnlyRecipesThatFitBecomeMaterials(self):
        self.inventor.isGoodMaterial = False
        spyglass = [["minecraft:spyglass", "minecraft:iron_ingot"]]
        with unittest.mock.patch("workshop.rollNumbers", side_effect=lambda rarity: {"weirdness": 2, "impact": "material"}):
            rolled = self.requestUntilDone(spyglass)["invention"]
            self.inventor.isGoodMaterial = True
            fitting = self.requestUntilDone([["minecraft:clay_ball", "minecraft:feather"]])["invention"]
        self.assertEqual(1, self.recipeBook.findRolls(rolled["id"])["impact"])
        self.assertEqual("material", self.recipeBook.findRolls(fitting["id"])["impact"])

        # Who chooses a material on purpose gets one.
        self.inventor.isGoodMaterial = False
        clock = [["minecraft:clock", "minecraft:cake"]]
        self.client.post("/inventions", json={"recipe": clock, "choices": {"impact": "material"}})
        chosen = self.requestUntilDone(clock)["invention"]
        self.assertEqual("material", self.recipeBook.findRolls(chosen["id"])["impact"])

    def testUsedAxesOfSeveralInventions(self):
        invention = self.requestUntilDone(planksAndStick)["invention"]
        axes = self.client.post("/axes/used", json={"ids": [invention["id"], "unknown"]}).get_json()["axes"]
        rolls = self.recipeBook.findRolls(invention["id"])
        self.assertEqual([invention["id"]], list(axes))
        self.assertEqual((rolls["weirdness"], rolls["rarity"]), (axes[invention["id"]]["weirdness"], axes[invention["id"]]["rarity"]))
        self.assertIsNone(axes[invention["id"]]["relatedItem"])
        self.assertEqual(400, self.client.post("/axes/used", json={"ids": "all"}).status_code)

    def testDailyLimitSaysHowToRaiseIt(self):
        for item in ["minecraft:cake", "minecraft:clock", "minecraft:feather", "minecraft:bell"]:
            self.requestUntilDone([[item, "minecraft:compass"]])
        answer = self.requestUntilDone([["minecraft:egg", "minecraft:compass"]])
        self.assertEqual("failed", answer["status"])
        self.assertIn("daily limit of 4 inventions", answer["message"])
        self.assertIn("INVENTIONS_PER_DAY_FOR_ONE_ADDRESS", answer["message"])

    def testStartingFreshKeepsABackup(self):
        self.requestUntilDone(planksAndStick)
        databaseFile = Path(self.folder.name) / "test.db"
        oldBookId = self.recipeBook.bookId
        self.recipeBook.connection.close()
        backupFile = setAside(databaseFile)
        self.recipeBook = RecipeBook(str(databaseFile))
        self.assertEqual([], self.recipeBook.listAll())
        # Games notice the new book by this, and forget the old inventions.
        self.assertNotEqual(oldBookId, self.recipeBook.bookId)
        oldBook = RecipeBook(str(backupFile))
        self.assertEqual(1, len(oldBook.listAll()))
        oldBook.connection.close()

    def testForgottenInventionsAreNotGuessed(self):
        invention = self.requestUntilDone([["inventionmod:invention/abc123", "minecraft:stick"]])["invention"]
        self.assertEqual(20, self.recipeBook.findRolls(invention["id"])["rarity"])
        self.assertEqual(0, self.inventor.guessCount)

    def testUnknownItemHasNoScoreYet(self):
        answer = self.client.post("/axes", json={"recipe": [["othermod:ruby", "minecraft:stick"]]}).get_json()
        self.assertIsNone(answer["rarity"])
        self.assertEqual(0, self.inventor.guessCount)

    def testUnknownItemsAreGuessedOnce(self):
        first = self.requestUntilDone([["othermod:ruby", "minecraft:stick"]])["invention"]
        self.requestUntilDone([["othermod:ruby", "othermod:ruby"]])
        self.assertEqual(1, self.inventor.guessCount)
        rolls = self.recipeBook.findRolls(first["id"])
        self.assertAlmostEqual(55 * rolls["luck"], rolls["rarity"], 1)

    def testRecipesStaySecret(self):
        answer = self.requestUntilDone(planksAndStick)
        changes = self.client.get("/inventions?after=0").get_json()
        for sent in [str(answer), str(changes)]:
            self.assertNotIn("minecraft:", sent)
            self.assertNotIn("designNotes", sent)
        # This exact text is also what the game makes, see RecipeShapeTest.java.
        self.assertEqual(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", makeRecipeFingerprint("abc")
        )

    def testBookKeepsItsIdentity(self):
        firstAnswer = self.client.get("/inventions").get_json()
        sameBook = RecipeBook(str(Path(self.folder.name) / "test.db"))
        self.assertEqual(firstAnswer["bookId"], sameBook.bookId)
        sameBook.connection.close()

    def testCodeStaysInTheWorkshop(self):
        withCode = {**paddle, "code": "public class Code {}", "compiledCode": {"inventionmod/invented/Code": "AAAA"}}
        self.inventor.build = lambda *details: copy.deepcopy(withCode)
        definition = self.requestUntilDone(planksAndStick)["invention"]["definition"]
        self.assertNotIn("code", definition)
        self.assertIn("compiledCode", definition)

    def testRemovedInvention(self):
        invention = self.requestUntilDone(planksAndStick)["invention"]
        self.recipeBook.remove(invention["id"])
        changes = self.client.get("/inventions").get_json()["inventions"]
        self.assertEqual([(invention["id"], True)], [(change["id"], change["isRemoved"]) for change in changes])
        self.assertEqual([], self.recipeBook.listAll())

        again = self.requestUntilDone(planksAndStick)["invention"]
        self.assertNotEqual(invention["id"], again["id"])

    def testDailyLimit(self):
        for number in range(4):
            self.assertEqual("ready", self.requestUntilDone([[f"minecraft:item{number}", "minecraft:stick"]])["status"])
        answer = self.client.post("/inventions", json={"recipe": [["minecraft:one_too_many", "minecraft:stick"]]})
        self.assertEqual(429, answer.status_code)

    def testOneItemIsNotEnough(self):
        oneItem = [["minecraft:feather"]]
        answer = self.client.post("/inventions", json={"recipe": oneItem})
        self.assertEqual(400, answer.status_code)
        self.assertEqual(0, self.inventor.inventCount)
        self.assertEqual("ready", self.requestUntilDone([["minecraft:feather", "minecraft:feather"]])["status"])

        # An invention from before this rule still works.
        self.recipeBook.add(makeRecipeKey(oneItem), "oldinvention", copy.deepcopy(paddle))
        self.assertEqual("oldinvention", self.requestUntilDone(oneItem)["invention"]["id"])

    def testBadRequests(self):
        for body in [None, [], {}, {"recipe": [[""]]}, {"recipe": [["not an id"]]}, {"recipe": [["a:b"], ["a:b", "a:b"]]}]:
            self.assertEqual(400, self.client.post("/inventions", json=body).status_code)


class RecipeTest(unittest.TestCase):
    def testPositionInTheGridDoesNotMatter(self):
        topLeft = [["a:b", "", ""], ["", "", ""], ["", "", ""]]
        bottomRight = [["", "", ""], ["", "", ""], ["", "", "a:b"]]
        self.assertEqual(makeRecipeKey(topLeft), makeRecipeKey(bottomRight))

    def testShapeMatters(self):
        self.assertNotEqual(makeRecipeKey([["a:b", "a:b"]]), makeRecipeKey([["a:b"], ["a:b"]]))

    def testValidRecipe(self):
        self.assertTrue(isValidRecipe(planksAndStick))


class FakeCodeLab:
    def searchCode(self, pattern, folder):
        return f"found {pattern}"

    def compile(self, code):
        if "wrong" in code:
            return ["This is wrong."], {}
        return [], {"inventionmod/invented/Code": "AAAA"}


class CodeInventorTest(unittest.TestCase):
    def setUp(self):
        self.questions = []
        self.answers = []
        # No connection to Claude is needed here, because the answers are already known.
        self.inventor = Inventor.__new__(Inventor)
        self.inventor.codeLab = FakeCodeLab()
        self.inventor.guideText = "The guide."
        self.inventor.sendMessages = self.answerQuestion

    def answerQuestion(self, messages, schema, systemText, tools):
        self.questions.append(copy.deepcopy(messages[-1]))
        return self.answers.pop(0)

    def makeTextAnswer(self, answer):
        block = SimpleNamespace(type="text", text=json.dumps(answer))
        return SimpleNamespace(stop_reason="end_turn", content=[block])

    def makeToolAnswer(self, name, details):
        block = SimpleNamespace(type="tool_use", id="tool1", name=name, input=details)
        return SimpleNamespace(stop_reason="tool_use", content=[block])

    def testRelationHasToExist(self):
        library = SimpleNamespace(hasItem=lambda item: item == "minecraft:diamond_sword", search=lambda query: "rows")
        answer = {"relation": "sameInOtherMaterial", "relatedItem": "minecraft:diamond_sword", "name": "A", "whatItDoes": "B"}
        answers = [
            self.makeToolAnswer("searchLibrary", {"query": "SELECT 1"}),
            self.makeTextAnswer(answer),
            self.makeTextAnswer({**answer, "relatedItem": "minecraft:laser_sword"}),
            self.makeTextAnswer({**answer, "relation": "notRelated"}),
        ]
        self.inventor.sendMessages = lambda *details: answers.pop(0)
        relations = [self.inventor.findRelation(planksAndStick, {}, [], library) for attempt in range(3)]
        self.assertEqual([answer, None, None], relations)

    def testLookupsAndCompiling(self):
        self.answers = [
            self.makeToolAnswer("searchCode", {"pattern": "onHitBlock", "folder": ""}),
            self.makeTextAnswer({**paddle, "code": "something wrong"}),
            self.makeTextAnswer({**paddle, "code": "something right"}),
        ]
        invention = self.inventor.askUntilUsable([{"role": "user", "content": "Invent this."}])
        self.assertEqual("found onHitBlock", self.questions[1]["content"][0]["content"])
        self.assertIn("This is wrong.", self.questions[2]["content"])
        self.assertEqual({"inventionmod/invented/Code": "AAAA"}, invention["compiledCode"])

    def testCodeThatNeverWorksIsNotUsed(self):
        self.answers = [self.makeTextAnswer({**paddle, "code": "wrong"}) for attempt in range(highestAttemptCount)]
        with self.assertRaises(InventingFailed):
            self.inventor.askUntilUsable([{"role": "user", "content": "Invent this."}])


    def testIdeasThatMatterTooMuchAreReplaced(self):
        firstIdeas = [{"name": f"First {number}", "whatItDoes": "Something."} for number in range(5)]
        newIdeas = [{"name": f"New {number}", "whatItDoes": "Something else."} for number in range(2)]
        self.answers = [
            self.makeTextAnswer({"ideas": firstIdeas}),
            self.makeTextAnswer({"impacts": ["2", "3", "1", "material", "2"]}),
            self.makeTextAnswer({"ideas": newIdeas}),
            self.makeTextAnswer({"impacts": ["2", "1"]}),
        ]
        rolls = {"rarity": 20, "weirdness": 3, "impact": 2}
        ideas, chosenIdea = self.inventor.findIdea(planksAndStick, {}, rolls, [])
        self.assertEqual(["First 0", "First 2", "First 4", "New 0", "New 1"], [idea["name"] for idea in ideas])
        self.assertIn(chosenIdea, ideas)
        self.assertIn("First 1, First 3", self.questions[2]["content"])
        # The judge must not know what was wanted.
        self.assertNotIn("weirdness", str(self.questions[1]).lower())

    def testRepeatedIdeasAreReplaced(self):
        firstIdeas = [{"name": f"First {number}", "whatItDoes": "Something."} for number in range(5)]
        self.answers = [
            self.makeTextAnswer({"ideas": firstIdeas}),
            self.makeTextAnswer({"impacts": ["2"] * 5}),
            self.makeTextAnswer({"isRepeat": [False, True, False, False, False]}),
            self.makeTextAnswer({"ideas": [{"name": "New", "whatItDoes": "Something else."}]}),
            self.makeTextAnswer({"impacts": ["2"]}),
            self.makeTextAnswer({"isRepeat": [False]}),
        ]
        rolls = {"rarity": 20, "weirdness": 3, "impact": 2}
        earlierIdeas = [{"name": "Old Hammer", "whatItDoes": "Digs."}]
        ideas, chosenIdea = self.inventor.findIdea(planksAndStick, {}, rolls, earlierIdeas)
        self.assertEqual(["First 0", "First 2", "First 3", "First 4", "New"], [idea["name"] for idea in ideas])
        # The earlier ideas are only for the judge. Claude would think in the same direction if it saw them.
        self.assertNotIn("Old Hammer", str(self.questions[0]) + str(self.questions[3]))
        self.assertIn("Old Hammer", str(self.questions[2]))
        self.assertIn("First 1", self.questions[3]["content"])

    def testNumbersAreOnlyForBuilding(self):
        ingredients = {"minecraft:diamond": {"rarity": 50, "stats": {}}, "inventionmod:invention/abc": {
            "rarity": 51, "stats": {"attackDamage": 6}, "earlierInvention": "Glow Stick",
        }}
        self.assertEqual({"inventionmod:invention/abc": {"earlierInvention": "Glow Stick"}}, hideNumbers(ingredients))


class RarityTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.minecraftItems = MinecraftItems()

    def testEveryItemHasAScore(self):
        self.assertEqual([], self.minecraftItems.listUnscored())

    def testAmountsCountALittle(self):
        findScore = self.minecraftItems.findScore
        self.assertAlmostEqual(20 + 8 * 20 / 75, findScore("minecraft:iron_block"))
        self.assertAlmostEqual(20, findScore("minecraft:iron_nugget"))
        self.assertLess(findScore("minecraft:diamond_sword"), findScore("minecraft:diamond_chestplate"))
        self.assertLess(findScore("minecraft:diamond_chestplate"), findScore("minecraft:netherite_chestplate"))
        self.assertLess(findScore("#minecraft:planks"), 5)
        self.assertIsNone(findScore("othermod:ruby"))
        # More than 90% of the rarest score adds 1/75 of it, 60% to 90% adds 1/150, and anything lower adds nothing.
        self.assertAlmostEqual(75 + 1, combineScores([75, 68]))
        self.assertAlmostEqual(75 + 0.5, combineScores([67.5, 75]))
        self.assertAlmostEqual(75 + 0.5, combineScores([75, 45]))
        self.assertEqual(75, combineScores([75] + [44] * 8))
        # Minecraft's own items stop at 100, but inventions do not.
        self.assertEqual(100, max(self.minecraftItems.scores.values()))
        self.assertAlmostEqual(100 + 8 * 100 / 75, combineScores([100] * 9))

    def testWhichIngredientsCount(self):
        self.assertEqual(3, countImportantItems([100, 60, 95, 59]))
        self.assertTrue(canHaveLuck([100, 76]))
        self.assertFalse(canHaveLuck([100, 75, 1]))

    def testScoresThatWereWrong(self):
        self.assertLess(self.minecraftItems.findScore("minecraft:cake"), 5)
        self.assertAlmostEqual(72 + 3 * 72 / 75, self.minecraftItems.findScore("minecraft:netherite_ingot"))

    def testSeveralThingsShareTheExtraScore(self):
        self.assertAlmostEqual(75 + 8, combineScores([75] * 9))
        self.assertAlmostEqual(75 + 2, combineScores([75] * 9, 4))
        self.assertAlmostEqual(75, combineScores([75, 1], 8))

    def testSimilarItemsAreJustBelowAndAbove(self):
        text = describeSimilarItems(self.minecraftItems, 40)
        swords = text[text.index("- swords"):].split("\n- ")[0]
        self.assertIn("iron_sword", swords)
        self.assertIn("diamond_sword", swords)
        self.assertNotIn("stone_sword", swords)
        self.assertNotIn("horse", text)
        self.assertIn("nothing of this kind is rarer", describeSimilarItems(self.minecraftItems, 95))

    def testNetheriteArmorIsFullyKnown(self):
        stats = self.minecraftItems.findStats("minecraft:netherite_chestplate")
        self.assertEqual((8, 3, 0.1), (stats["armorPoints"], stats["armorToughness"], stats["knockbackResistance"]))

    def testChancesAddUp(self):
        for levels in [weirdnessLevels, impactLevels]:
            self.assertEqual(100, sum(chance for chance, meaning in levels.values()))

    def testRarityMakesHighImpactMoreLikely(self):
        common = findImpactChances(0)
        rare = findImpactChances(100)
        for level, chance in readChances(impactLevels).items():
            self.assertAlmostEqual(chance, common[level])
        self.assertAlmostEqual(100, sum(rare.values()))
        self.assertEqual(common["material"], rare["material"])
        self.assertLess(rare[1], common[1])
        self.assertGreater(rare[5], common[5])
        # Even the rarest recipe can still make something small.
        self.assertGreater(findImpactChances(150)[1], 3)

    def testRecipeKeyCanBeReadAgain(self):
        recipe = [["minecraft:stick", "", "inventionmod:invention/abc"], ["", "othermod:a/b", "#minecraft:logs"]]
        mirrored = [list(reversed(row)) for row in recipe]
        self.assertIn(readRecipeKey(makeRecipeKey(recipe)), [recipe, mirrored])


class LibraryTest(unittest.TestCase):
    def setUp(self):
        self.recipeBook = RecipeBook(":memory:")
        self.minecraftItems = MinecraftItems()
        self.finder = RelativeFinder(self.recipeBook, self.minecraftItems)

    def tearDown(self):
        self.recipeBook.connection.close()

    def add(self, inventionId, recipe, **changes):
        definition = copy.deepcopy(paddle)
        definition.update(changes)
        self.recipeBook.add(makeRecipeKey(recipe), inventionId, definition)
        idea = {"name": definition["name"], "whatItDoes": "Something."}
        self.recipeBook.addRolls(inventionId, {"weirdness": 3, "impact": 2, "chosenIdea": idea, "itemRarity": 42})

    def listRelatives(self, recipe):
        return [item for item, rows in self.finder.findRelatives(recipe)]

    def testFindsOtherMaterialsAndPieces(self):
        self.add("paddle", [["minecraft:iron_ingot", "minecraft:iron_ingot"], ["", "minecraft:stick"]])
        extras = [["", "minecraft:blaze_rod", ""], ["", "minecraft:gold_ingot", ""]]
        self.add("chest", [["minecraft:magma_cream", "minecraft:iron_chestplate", "minecraft:magma_cream"]] + extras)

        mirroredPaddle = [["minecraft:diamond", "minecraft:diamond"], ["minecraft:stick", ""]]
        self.assertEqual("inventionmod:invention/paddle", self.listRelatives(mirroredPaddle)[0])
        leggings = [["minecraft:magma_cream", "minecraft:iron_leggings", "minecraft:magma_cream"]] + extras
        self.assertEqual(["inventionmod:invention/chest"], self.listRelatives(leggings))
        emeraldSword = [["minecraft:emerald"], ["minecraft:emerald"], ["minecraft:stick"]]
        self.assertTrue(any(item.endswith("_sword") for item in self.listRelatives(emeraldSword)))

    def testNothingSimilar(self):
        self.add("paddle", [["minecraft:iron_ingot", "minecraft:iron_ingot"], ["", "minecraft:stick"]])
        self.assertEqual([], self.listRelatives([["minecraft:feather", "minecraft:clock"]]))

    def testAnInventionInTheRecipeIsAlwaysFound(self):
        self.add("cannon", [["minecraft:dispenser", "minecraft:gunpowder"]])
        recipe = [["minecraft:netherite_ingot"] * 3, ["", "inventionmod:invention/cannon", ""]]
        self.assertIn("inventionmod:invention/cannon", self.listRelatives(recipe))

    def testSearchOnlyReads(self):
        self.add("paddle", [["minecraft:iron_ingot", "minecraft:stick"]])
        ingredientBook = IngredientBook(self.recipeBook, self.minecraftItems, None)
        library = Library(self.recipeBook, self.minecraftItems, ingredientBook)
        answer = library.search("SELECT name, rarity, impact FROM items WHERE origin = 'invention'")
        self.assertIn('["Plank Paddle", 42, "2"]', answer)
        for query in [
            "DELETE FROM items", "DROP TABLE items", "ATTACH DATABASE 'other.db' AS other", "PRAGMA table_list",
            "SELECT load_extension('other')", "SELECT 1; SELECT 2", "SELECT nothing FROM items",
        ]:
            self.assertIn("failed", library.search(query))
        self.assertIn("More than 40", library.search("SELECT item FROM items").replace("There are more", "More"))
        self.assertTrue(library.hasItem("minecraft:diamond_sword"))
        library.close()


class FormatTest(unittest.TestCase):
    def testUsableInvention(self):
        self.assertEqual([], findProblems(paddle))

    def testDemoInventionsAreUsable(self):
        for invention in [
            plankPaddle, bobberRod, sproutCrate, blastTotem, loopStone, saddleCart, gadgetPack, switchboard,
        ]:
            self.assertEqual([], findProblems(invention))

    def testProblemsAreFound(self):
        broken = copy.deepcopy(paddle)
        broken["textures"][0]["rows"][3] = "aab"
        broken["itemTexture"] = "missing"
        broken["maxStackSize"] = 64
        self.assertEqual(4, len(findProblems(broken)))

    def testDriveIsChecked(self):
        broken = copy.deepcopy(saddleCart)
        broken["entities"][0]["drive"]["topSpeed"] = 400
        broken["entities"][0]["drive"]["seats"] = []
        self.assertEqual(2, len(findProblems(broken)))

    def testVehicleThatStaysMustBePickedUp(self):
        broken = copy.deepcopy(saddleCart)
        broken["script"] = broken["script"].replace("onEntityHurt", "onSomethingElse")
        self.assertEqual(1, len(findProblems(broken)))

    def testStorageIsChecked(self):
        broken = copy.deepcopy(gadgetPack)
        broken["storageSlots"] = 55
        broken["maxStackSize"] = 16
        self.assertEqual(2, len(findProblems(broken)))

    def testOlderInventionHasNoStorageOrDrive(self):
        older = copy.deepcopy(bobberRod)
        older.pop("storageSlots")
        self.assertNotIn("drive", older["entities"][0])
        self.assertEqual([], findProblems(older))

    def testArtIsDrawn(self):
        picture = drawTexture(paddle["textures"][0])
        self.assertEqual((184, 148, 95, 255), picture.getpixel((0, 0)))
        self.assertEqual(0, picture.getpixel((15, 0))[3])
        self.assertGreater(len(sheetAsBase64(paddle["textures"])), 100)


def makePart(partId, parent, x, y, z, width, height, depth):
    return {
        "id": partId,
        "parent": parent,
        "from": {"x": x, "y": y, "z": z},
        "size": {"x": width, "y": height, "z": depth},
        "pivot": {"x": 0, "y": y, "z": 0},
        "tilt": {"x": 0, "y": 0, "z": 0},
        "texture": "paddle",
        "faceTextures": [{"side": "front", "texture": "face"}],
        "motion": "none",
    }


def makeCreature():
    """An older invention with one flat creature, and the answer that gives it a body."""
    invention = copy.deepcopy(paddle)
    entity = copy.deepcopy(bobberRod["entities"][0])
    entity["id"] = "pet"
    entity["texture"] = "paddle"
    entity.pop("model", None)
    invention["entities"] = [entity]
    face = {"id": "face", "palette": [{"symbol": "r", "color": "#ff0000"}], "rows": ["r" * 16] * 16}
    parts = [makePart("body", None, -4, 0, -4, 8, 8, 8), makePart("nose", "body", -1, 3, 4, 2, 2, 2)]
    answer = {
        "designNotes": "",
        "bodies": [{"entityId": "pet", "width": 0.5, "height": 0.5, "model": {"parts": parts}}],
        "textures": [face],
    }
    return invention, answer


class OverlayTest(unittest.TestCase):
    def testOverlayIsChecked(self):
        self.assertEqual([], findProblems(lookoutScope))
        broken = copy.deepcopy(lookoutScope)
        broken["overlays"][0]["palette"][0]["opacity"] = 2
        broken["overlays"][0]["rows"].pop()
        self.assertEqual(2, len(findProblems(broken)))

    def testOlderInventionHasNoOverlays(self):
        older = copy.deepcopy(paddle)
        older.pop("overlays")
        self.assertEqual([], findProblems(older))
        review = {"looksGood": False, "textures": [], "overlays": [], "models": []}
        self.assertEqual([], applyArtReview(older, review)["overlays"])

    def testOverlayIsMirroredAndLeavesTheMiddleClear(self):
        screen = drawOverlay(lookoutScope["overlays"][0])
        corner = (11, 10, 8, 255)
        for position in [(0, 0), (639, 0), (0, 359), (639, 359)]:
            self.assertEqual(corner, screen.getpixel(position))
        self.assertEqual((150, 190, 255, 255), screen.getpixel((300, 160)))

    def testImprovingKeepsTheRecipe(self):
        class ImprovingInventor:
            def improve(self, definition, wish):
                return {**definition, "description": wish}

        with tempfile.TemporaryDirectory() as folder:
            recipeBook = RecipeBook(str(Path(folder) / "test.db"))
            recipeBook.add("a:b", "scope1", lookoutScope)
            found = findByName(recipeBook, "lookout scope ")
            improveInvention(recipeBook, ImprovingInventor(), found[0], "Zoom more.")
            stored = recipeBook.findByRecipe("a:b")
            recipeBook.connection.close()
        self.assertEqual("Zoom more.", stored["definition"]["description"])
        self.assertEqual(2, stored["revision"])


class BodyTest(unittest.TestCase):
    def testOldInventionGetsABody(self):
        invention, answer = makeCreature()

        class BodyInventor:
            def giveBodies(self, definition):
                return applyNewBodies(definition, answer)

        with tempfile.TemporaryDirectory() as folder:
            recipeBook = RecipeBook(str(Path(folder) / "test.db"))
            recipeBook.add("a:b", "pet1", invention)
            giveBodies(recipeBook, BodyInventor())
            giveBodies(recipeBook, BodyInventor())
            stored = recipeBook.findById("pet1")
            recipeBook.connection.close()
        self.assertEqual([], findProblems(invention))
        self.assertEqual([], findProblems(stored["definition"]))
        self.assertEqual(2, len(stored["definition"]["entities"][0]["model"]["parts"]))
        # The second time there is nothing left to do.
        self.assertEqual(2, stored["revision"])

    def testBodyProblemsAreFound(self):
        invention, answer = makeCreature()
        answer["bodies"][0]["model"]["parts"][0]["parent"] = "nose"
        self.assertEqual(2, len(findProblems(applyNewBodies(invention, answer))))
        answer["bodies"][0]["model"]["parts"][0]["parent"] = "missing"
        answer["bodies"][0]["height"] = 3
        self.assertEqual(3, len(findProblems(applyNewBodies(invention, answer))))

    def testReviewCanChangeABody(self):
        invention, answer = makeCreature()
        creature = applyNewBodies(invention, answer)
        newModel = {"parts": [makePart("body", None, -4, 0, -4, 8, 10, 8)]}
        review = {"looksGood": False, "textures": [], "overlays": [], "models": [{"entityId": "pet", "model": newModel}]}
        self.assertEqual(newModel, applyArtReview(creature, review)["entities"][0]["model"])

    def testBodyIsDrawnWithItsFaceInFront(self):
        invention, answer = makeCreature()
        sheet = drawBodies(applyNewBodies(invention, answer))
        colors = [sheet.crop((left, 0, left + 420, 420)).getcolors(200000) for left in (0, 840)]
        redCounts = [sum(count for count, color in view if color[0] > 200 and color[1] == 0) for view in colors]
        self.assertGreater(redCounts[0], 1000)
        self.assertEqual(0, redCounts[1])


if __name__ == "__main__":
    unittest.main()
