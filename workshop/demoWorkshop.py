"""A workshop without AI, for trying the mod. String makes a rod, dirt makes a crate, anything else a paddle."""

import copy
import tempfile
import time
from pathlib import Path

from demoInventions import pickInvention
from recipeBook import RecipeBook
from workshop import createWorkshop


class DemoInventor:
    def invent(self, recipe, inventedIngredients):
        time.sleep(2)
        return copy.deepcopy(pickInvention(recipe))

    def repair(self, invention, errorText):
        print("The game reported a problem:", errorText, flush=True)
        return invention


if __name__ == "__main__":
    with tempfile.TemporaryDirectory() as folder:
        recipeBook = RecipeBook(str(Path(folder) / "demo.db"))
        createWorkshop(recipeBook, DemoInventor()).run(host="127.0.0.1", port=8787, threaded=True)
