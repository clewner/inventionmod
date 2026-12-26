"""Describes what an invention looks like, and checks that one is usable."""

import re

textureSize = 16

wearSlots = ["none", "head", "chest", "legs", "feet"]
toolTypes = ["none", "pickaxe", "axe", "shovel", "hoe", "sword"]


def makeObject(properties):
    return {
        "type": "object",
        "properties": properties,
        "required": list(properties.keys()),
        "additionalProperties": False,
    }


def makeOptional(schema):
    return {"anyOf": [schema, {"type": "null"}]}


text = {"type": "string"}
number = {"type": "number"}
integer = {"type": "integer"}
boolean = {"type": "boolean"}

paletteEntrySchema = makeObject({"symbol": text, "color": text})

textureSchema = makeObject({
    "id": text,
    "palette": {"type": "array", "items": paletteEntrySchema},
    "rows": {"type": "array", "items": text},
})

texturesSchema = {"type": "array", "items": textureSchema}

foodSchema = makeObject({
    "nutrition": integer,
    "saturation": number,
    "alwaysEdible": boolean,
    "eatSeconds": number,
})

blockSchema = makeObject({
    "topTexture": text,
    "sideTexture": text,
    "bottomTexture": text,
})

entitySchema = makeObject({
    "id": text,
    "texture": text,
    "width": number,
    "height": number,
    "gravity": number,
    "drag": number,
    "bounciness": number,
    "floatsOnWater": boolean,
    "lifetimeSeconds": number,
    "glowsInTheDark": boolean,
    "lineColor": makeOptional(text),
})

inventionSchema = makeObject({
    "designNotes": text,
    "name": text,
    "description": text,
    "craftedCount": integer,
    "maxStackSize": integer,
    "durability": integer,
    "shimmers": boolean,
    "heldLikeTool": boolean,
    "attackDamage": number,
    "attackSpeed": number,
    "toolType": {"type": "string", "enum": toolTypes},
    "miningSpeed": number,
    "wearSlot": {"type": "string", "enum": wearSlots},
    "armorPoints": number,
    "food": makeOptional(foodSchema),
    "itemTexture": text,
    "textures": texturesSchema,
    "block": makeOptional(blockSchema),
    "entities": {"type": "array", "items": entitySchema},
    "script": text,
})

artReviewSchema = makeObject({
    "looksGood": boolean,
    "textures": texturesSchema,
})


def findTextureProblems(textures):
    problems = []
    seenTextures = set()

    for texture in textures:
        textureId = texture["id"]
        if not re.fullmatch(r"[a-z0-9_]{1,32}", textureId):
            problems.append(f"Texture id '{textureId}' must be lowercase letters, digits and underscores.")
        if textureId in seenTextures:
            problems.append(f"Texture id '{textureId}' is used twice.")
        seenTextures.add(textureId)

        symbols = {"."}
        for entry in texture["palette"]:
            symbols.add(entry["symbol"])
            if len(entry["symbol"]) != 1:
                problems.append(f"Texture '{textureId}': palette symbol '{entry['symbol']}' must be one character.")
            if not re.fullmatch(r"#[0-9a-fA-F]{6}", entry["color"]):
                problems.append(f"Texture '{textureId}': color '{entry['color']}' must look like #a1b2c3.")

        rows = texture["rows"]
        if len(rows) != textureSize:
            problems.append(f"Texture '{textureId}' has {len(rows)} rows, but needs exactly {textureSize}.")
        for rowNumber, row in enumerate(rows):
            if len(row) != textureSize:
                problems.append(
                    f"Texture '{textureId}' row {rowNumber} has {len(row)} characters, but needs exactly {textureSize}."
                )
            for symbol in sorted(set(row) - symbols):
                problems.append(f"Texture '{textureId}' row {rowNumber} uses '{symbol}', which is not in its palette.")

    return problems


def findRangeProblem(label, value, lowest, highest):
    if lowest <= value <= highest:
        return []
    return [f"{label} is {value}, but must be between {lowest} and {highest}."]


def findProblems(invention):
    """Returns a list of plain sentences. An empty list means the invention is usable."""
    problems = findTextureProblems(invention["textures"])
    textureIds = {texture["id"] for texture in invention["textures"]}

    if len(invention["textures"]) > 12:
        problems.append("Use at most 12 textures.")
    if len(invention["entities"]) > 6:
        problems.append("Use at most 6 entities.")
    if len(invention["script"]) > 40000:
        problems.append("The script must be shorter than 40000 characters.")

    problems += findRangeProblem("The length of name", len(invention["name"].strip()), 1, 40)
    problems += findRangeProblem("The length of description", len(invention["description"]), 1, 160)
    problems += findRangeProblem("craftedCount", invention["craftedCount"], 1, 64)
    problems += findRangeProblem("maxStackSize", invention["maxStackSize"], 1, 64)
    problems += findRangeProblem("durability", invention["durability"], 0, 5000)
    problems += findRangeProblem("attackDamage", invention["attackDamage"], 0, 20)
    problems += findRangeProblem("attackSpeed", invention["attackSpeed"], 0.3, 4)
    problems += findRangeProblem("miningSpeed", invention["miningSpeed"], 1, 15)
    problems += findRangeProblem("armorPoints", invention["armorPoints"], 0, 10)

    if invention["durability"] > 0 and invention["maxStackSize"] != 1:
        problems.append("An item with durability must have maxStackSize 1.")
    if invention["craftedCount"] > invention["maxStackSize"]:
        problems.append("craftedCount cannot be larger than maxStackSize.")

    usedTextures = [("itemTexture", invention["itemTexture"])]
    if invention["block"] is not None:
        for side in ["topTexture", "sideTexture", "bottomTexture"]:
            usedTextures.append((f"block.{side}", invention["block"][side]))

    if invention["food"] is not None:
        problems += findRangeProblem("food.nutrition", invention["food"]["nutrition"], 0, 20)
        problems += findRangeProblem("food.saturation", invention["food"]["saturation"], 0, 20)
        problems += findRangeProblem("food.eatSeconds", invention["food"]["eatSeconds"], 0.1, 10)

    entityIds = set()
    for entity in invention["entities"]:
        entityId = entity["id"]
        if not re.fullmatch(r"[a-z0-9_]{1,32}", entityId):
            problems.append(f"Entity id '{entityId}' must be lowercase letters, digits and underscores.")
        if entityId in entityIds:
            problems.append(f"Entity id '{entityId}' is used twice.")
        entityIds.add(entityId)
        usedTextures.append((f"The texture of entity '{entityId}'", entity["texture"]))
        problems += findRangeProblem(f"Entity '{entityId}' width", entity["width"], 0.1, 4)
        problems += findRangeProblem(f"Entity '{entityId}' height", entity["height"], 0.1, 4)
        problems += findRangeProblem(f"Entity '{entityId}' gravity", entity["gravity"], -0.2, 0.2)
        problems += findRangeProblem(f"Entity '{entityId}' drag", entity["drag"], 0, 1)
        problems += findRangeProblem(f"Entity '{entityId}' bounciness", entity["bounciness"], 0, 1)
        problems += findRangeProblem(f"Entity '{entityId}' lifetimeSeconds", entity["lifetimeSeconds"], 0.1, 600)
        if entity["lineColor"] is not None and not re.fullmatch(r"#[0-9a-fA-F]{6}", entity["lineColor"]):
            problems.append(f"Entity '{entityId}' lineColor must look like #a1b2c3.")

    for label, textureId in usedTextures:
        if textureId not in textureIds:
            problems.append(f"{label} is '{textureId}', but there is no texture with that id.")

    return problems
