"""Writes minecraftItems.json: the stats and recipes of all of Minecraft's items, straight from Minecraft itself.

You only need this when the mod moves to a new version of Minecraft. The code lab must have run once before, because
this uses the server it downloaded."""

import json
import os
import subprocess
import tempfile
import zipfile
from pathlib import Path

from codeLab import findJava, minecraftVersion

codeFolder = Path(os.environ.get("WORKSHOP_CODE_FOLDER", "minecraftCode")).resolve()
itemsFile = Path(__file__).with_name("minecraftItems.json")
recipeStart = "data/minecraft/recipe/"
tagStart = "data/minecraft/tags/item/"
# These recipes only change the color or pattern of an item, or copy it.
ignoredRecipeTypes = ["crafting_dye", "smithing_trim", "crafting_special"]


def makeReports(folder):
    """Minecraft can write down everything it knows about its items."""
    java = findJava() / "bin" / "java"
    command = [
        str(java), "-DbundlerMainClass=net.minecraft.data.Main", "-jar", str(codeFolder / "server.jar"), "--reports",
    ]
    subprocess.run(command, cwd=folder, check=True, capture_output=True)
    return Path(folder) / "generated" / "reports" / "minecraft" / "components" / "item"


def readStats(components):
    """Only what says how strong an item is, with the same names and units that inventions use."""
    stats = {}
    attributeNames = {
        "minecraft:attack_damage": "attackDamage",
        "minecraft:attack_speed": "attackSpeed",
        "minecraft:armor": "armorPoints",
        "minecraft:armor_toughness": "armorToughness",
        "minecraft:knockback_resistance": "knockbackResistance",
    }
    # What a player has with bare hands.
    startValues = {"attackDamage": 1, "attackSpeed": 4}
    for modifier in components.get("minecraft:attribute_modifiers", []):
        name = attributeNames.get(modifier["type"])
        if name is not None:
            stats[name] = round(startValues.get(name, 0) + modifier["amount"], 2)

    if "minecraft:max_damage" in components:
        stats["durability"] = components["minecraft:max_damage"]
    if "minecraft:equippable" in components and "armorPoints" in stats:
        stats["wearSlot"] = components["minecraft:equippable"]["slot"]
    for rule in components.get("minecraft:tool", {}).get("rules", []):
        blocks = str(rule["blocks"])
        if blocks.startswith("#minecraft:mineable/") and "speed" in rule:
            stats["miningSpeed"] = rule["speed"]
    if "minecraft:food" in components:
        stats["nutrition"] = components["minecraft:food"].get("nutrition", 0)
        stats["saturation"] = round(components["minecraft:food"].get("saturation", 0), 1)
    return stats


def readIngredients(recipe):
    """One entry for each slot. An entry is an item, a tag that starts with #, or a list of items."""
    if recipe["type"] == "minecraft:crafting_shaped":
        return [recipe["key"][symbol] for row in recipe["pattern"] for symbol in row if symbol != " "]
    ingredients = list(recipe.get("ingredients", []))
    for name in ["ingredient", "input", "material", "source", "base", "addition", "template"]:
        if name in recipe:
            ingredients.append(recipe[name])
    return ingredients


def readRows(recipe):
    """The crafting grid, with "" for an empty slot. A recipe without a shape is one long row, and None is not crafting."""
    if recipe["type"] == "minecraft:crafting_shaped":
        return [[recipe["key"].get(symbol, "") for symbol in row] for row in recipe["pattern"]]
    if recipe["type"] == "minecraft:crafting_shapeless":
        return [recipe["ingredients"]]
    return None


def readServerFiles():
    recipes = {}
    tags = {}
    serverFile = codeFolder / "libraries" / f"server-{minecraftVersion}.jar"
    with zipfile.ZipFile(serverFile) as server:
        for fileName in sorted(server.namelist()):
            if fileName.startswith(tagStart) and fileName.endswith(".json"):
                tagName = fileName.removeprefix(tagStart).removesuffix(".json")
                tags["#minecraft:" + tagName] = json.loads(server.read(fileName))["values"]
            if fileName.startswith(recipeStart) and fileName.endswith(".json"):
                recipe = json.loads(server.read(fileName))
                recipeType = recipe["type"].removeprefix("minecraft:")
                isIgnored = any(recipeType.startswith(ignored) for ignored in ignoredRecipeTypes)
                if isIgnored or "result" not in recipe:
                    continue
                result = recipe["result"]
                resultItem = result if isinstance(result, str) else result.get("id")
                # Without an id, the recipe copies an item that is already there.
                count = 1 if isinstance(result, str) else result.get("count", 1)
                ingredients = readIngredients(recipe)
                if resultItem is not None and ingredients:
                    facts = {"count": count, "ingredients": ingredients}
                    rows = readRows(recipe)
                    if rows is not None:
                        facts["rows"] = rows
                    recipes.setdefault(resultItem, []).append(facts)
    return recipes, tags


def main():
    recipes, tags = readServerFiles()
    items = {}
    with tempfile.TemporaryDirectory() as folder:
        for file in sorted(makeReports(folder).glob("*.json")):
            components = json.loads(file.read_text(encoding="utf-8"))["components"]
            item = "minecraft:" + file.stem
            items[item] = {"stats": readStats(components), "recipes": recipes.get(item, [])}

    # One line for each item, so that the changes of a new version are easy to see.
    itemLines = ",\n".join(f"{json.dumps(item)}: {json.dumps(facts)}" for item, facts in items.items())
    tagLines = ",\n".join(f"{json.dumps(tag)}: {json.dumps(values)}" for tag, values in tags.items())
    itemsFile.write_text(f'{{"tags": {{\n{tagLines}\n}},\n"items": {{\n{itemLines}\n}}}}\n', encoding="utf-8")
    print(f"Wrote {len(items)} items and {len(tags)} tags.")


if __name__ == "__main__":
    main()
