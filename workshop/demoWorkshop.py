"""A workshop without AI, for trying the mod. String makes a rod, dirt makes a crate,
glass makes a scope, a saddle a cart to drive, a copper ingot a pack with a window and extra keys, anything else a paddle.
A clock makes a totem, gravel a stone and a lever a switchboard that run their own code, if this computer can compile it.

Rotten flesh never works, to show what happens then."""

import copy
import tempfile
import time
from pathlib import Path

from codeLab import makeCodeLab
from demoInventions import pickInvention
from recipeBook import RecipeBook
from workshop import createWorkshop


class DemoInventor:
    def __init__(self, codeLab):
        self.codeLab = codeLab

    def findRelation(self, recipe, ingredients, relatives, library):
        """Only a recipe with an emerald matches an earlier one, so that both cases can be tried."""
        hasEmerald = any("minecraft:emerald" in row for row in recipe)
        if not hasEmerald or relatives[0]["origin"] == "Minecraft":
            return None
        return {
            "relation": "sameInOtherMaterial", "relatedItem": relatives[0]["item"], "name": "Demo",
            "whatItDoes": "The demo always makes the same things.",
        }

    def makesSenseAsMaterial(self, recipe, ingredients):
        return True

    def findIdea(self, recipe, ingredients, rolls, earlierIdeas):
        print("The dice say:", rolls, flush=True)
        idea = {"name": "Demo", "whatItDoes": "The demo always makes the same things."}
        return [idea], idea

    def guessScore(self, item):
        return 20

    def build(self, recipe, ingredients, rolls, rareInventions, relative=None, library=None):
        time.sleep(2)
        if any("minecraft:rotten_flesh" in row for row in recipe):
            raise RuntimeError("Nobody wants this.")
        invention = copy.deepcopy(pickInvention(recipe))
        if invention["code"]:
            if self.codeLab is None:
                raise RuntimeError("This computer cannot compile code.")
            problems, invention["compiledCode"] = self.codeLab.compile(invention["code"])
            if problems:
                raise RuntimeError("\n".join(problems))
        return invention

    def repair(self, invention, errorText):
        print("The game reported a problem:", errorText, flush=True)
        return invention


if __name__ == "__main__":
    with tempfile.TemporaryDirectory() as folder:
        recipeBook = RecipeBook(str(Path(folder) / "demo.db"))
        createWorkshop(recipeBook, DemoInventor(makeCodeLab())).run(host="127.0.0.1", port=8787, threaded=True)
