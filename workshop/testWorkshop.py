import copy
import tempfile
import time
import unittest
from pathlib import Path

from artRenderer import drawTexture, sheetAsBase64
from demoInventions import bobberRod, plankPaddle, sproutCrate
from inventionFormat import findProblems
from recipe import isValidRecipe, makeRecipeKey
from recipeBook import RecipeBook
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
    "food": None,
    "itemTexture": "paddle",
    "textures": [{"id": "paddle", "palette": [{"symbol": "a", "color": "#b8945f"}], "rows": ["a" * 8 + "." * 8] * 16}],
    "block": None,
    "entities": [],
    "script": "",
}

planksAndStick = [["#minecraft:planks", "", "minecraft:stick"], ["#minecraft:planks", "#minecraft:planks", ""]]


class FakeInventor:
    def __init__(self):
        self.inventCount = 0
        self.shouldFail = False

    def invent(self, recipe, inventedIngredients):
        self.inventedIngredients = inventedIngredients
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
        self.assertIn(paddle["name"], self.inventor.inventedIngredients[ingredient])

    def testBookKeepsItsIdentity(self):
        firstAnswer = self.client.get("/inventions").get_json()
        sameBook = RecipeBook(str(Path(self.folder.name) / "test.db"))
        self.assertEqual(firstAnswer["bookId"], sameBook.bookId)
        sameBook.connection.close()

    def testDailyLimit(self):
        for number in range(4):
            self.assertEqual("ready", self.requestUntilDone([[f"minecraft:item{number}"]])["status"])
        answer = self.client.post("/inventions", json={"recipe": [["minecraft:one_too_many"]]})
        self.assertEqual(429, answer.status_code)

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


class FormatTest(unittest.TestCase):
    def testUsableInvention(self):
        self.assertEqual([], findProblems(paddle))

    def testDemoInventionsAreUsable(self):
        for invention in [plankPaddle, bobberRod, sproutCrate]:
            self.assertEqual([], findProblems(invention))

    def testProblemsAreFound(self):
        broken = copy.deepcopy(paddle)
        broken["textures"][0]["rows"][3] = "aab"
        broken["itemTexture"] = "missing"
        broken["maxStackSize"] = 64
        self.assertEqual(4, len(findProblems(broken)))

    def testArtIsDrawn(self):
        picture = drawTexture(paddle["textures"][0])
        self.assertEqual((184, 148, 95, 255), picture.getpixel((0, 0)))
        self.assertEqual(0, picture.getpixel((15, 0))[3])
        self.assertGreater(len(sheetAsBase64(paddle["textures"])), 100)


if __name__ == "__main__":
    unittest.main()
