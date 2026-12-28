"""Describes what an invention looks like, and checks that one is usable."""

import re

from balance import impactLevels

textureSize = 16
overlaySize = 32

wearSlots = ["none", "head", "chest", "legs", "feet"]
toolTypes = ["none", "pickaxe", "axe", "shovel", "hoe", "sword"]
bodySides = ["front", "back", "left", "right", "top", "bottom"]
bodyMotions = ["none", "look", "swingA", "swingB", "flapLeft", "flapRight", "wag", "roll", "spin"]
driveKinds = ["ground", "water", "air"]
pixelsPerBlock = 16
highestTextureCount = 32
highestPartCount = 32
highestOverlayCount = 4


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

overlayPaletteEntrySchema = makeObject({"symbol": text, "color": text, "opacity": number})

# A picture for the whole screen, such as the view through a scope.
overlaySchema = makeObject({
    "id": text,
    "palette": {"type": "array", "items": overlayPaletteEntrySchema},
    "rows": {"type": "array", "items": text},
    "isMirrored": boolean,
    "fillsScreen": boolean,
})

overlaysSchema = {"type": "array", "items": overlaySchema}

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

numbersSchema = makeObject({"x": number, "y": number, "z": number})

faceTextureSchema = makeObject({
    "side": {"type": "string", "enum": bodySides},
    "texture": text,
})

bodyPartSchema = makeObject({
    "id": text,
    "parent": makeOptional(text),
    "from": numbersSchema,
    "size": numbersSchema,
    "pivot": numbersSchema,
    "tilt": numbersSchema,
    "texture": text,
    "faceTextures": {"type": "array", "items": faceTextureSchema},
    "motion": {"type": "string", "enum": bodyMotions},
})

bodyModelSchema = makeObject({"parts": {"type": "array", "items": bodyPartSchema}})

driveSchema = makeObject({
    "kind": {"type": "string", "enum": driveKinds},
    "topSpeed": number,
    "secondsToTopSpeed": number,
    "turnSpeed": number,
    "steersWithView": boolean,
    "stepHeight": number,
    "jumpHeight": number,
    "seats": {"type": "array", "items": numbersSchema},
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
    "model": makeOptional(bodyModelSchema),
    "drive": makeOptional(driveSchema),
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
    "armorToughness": number,
    "knockbackResistance": number,
    "food": makeOptional(foodSchema),
    "itemTexture": text,
    "textures": texturesSchema,
    "block": makeOptional(blockSchema),
    "entities": {"type": "array", "items": entitySchema},
    "overlays": overlaysSchema,
    "storageSlots": integer,
    "script": text,
    "code": text,
})

ideaSchema = makeObject({"name": text, "whatItDoes": text})
ideasSchema = makeObject({"ideas": {"type": "array", "items": ideaSchema}})
relationNames = ["sameInOtherMaterial", "otherPieceOfSet", "upgrade", "notRelated"]
relationSchema = makeObject({
    "relation": {"type": "string", "enum": relationNames},
    "relatedItem": text,
    "name": text,
    "whatItDoes": text,
})
impactNames = [str(level) for level in impactLevels]
impactsSchema = makeObject({"impacts": {"type": "array", "items": {"type": "string", "enum": impactNames}}})
repeatsSchema = makeObject({"isRepeat": {"type": "array", "items": boolean}})
materialSchema = makeObject({"makesSense": boolean})
scoreSchema = makeObject({"score": integer})

artReviewSchema = makeObject({
    "looksGood": boolean,
    "textures": texturesSchema,
    "overlays": overlaysSchema,
    "models": {"type": "array", "items": makeObject({"entityId": text, "model": bodyModelSchema})},
})

# The answer when Claude gives a 3D body to an invention from before bodies existed.
newBodiesSchema = makeObject({
    "designNotes": text,
    "bodies": {"type": "array", "items": makeObject({
        "entityId": text,
        "width": number,
        "height": number,
        "model": bodyModelSchema,
    })},
    "textures": texturesSchema,
})


def findPictureProblems(pictures, kind, size):
    """Checks textures or overlays. The kind is the word for them in the sentences."""
    problems = []
    seenPictures = set()

    for picture in pictures:
        pictureId = picture["id"]
        if not re.fullmatch(r"[a-z0-9_]{1,32}", pictureId):
            problems.append(f"{kind} id '{pictureId}' must be lowercase letters, digits and underscores.")
        if pictureId in seenPictures:
            problems.append(f"{kind} id '{pictureId}' is used twice.")
        seenPictures.add(pictureId)

        symbols = {"."}
        for entry in picture["palette"]:
            symbols.add(entry["symbol"])
            if len(entry["symbol"]) != 1:
                problems.append(f"{kind} '{pictureId}': palette symbol '{entry['symbol']}' must be one character.")
            if not re.fullmatch(r"#[0-9a-fA-F]{6}", entry["color"]):
                problems.append(f"{kind} '{pictureId}': color '{entry['color']}' must look like #a1b2c3.")
            # Only the colors of overlays have an opacity.
            problems += findRangeProblem(f"{kind} '{pictureId}': opacity", entry.get("opacity", 1), 0, 1)

        rows = picture["rows"]
        if len(rows) != size:
            problems.append(f"{kind} '{pictureId}' has {len(rows)} rows, but needs exactly {size}.")
        for rowNumber, row in enumerate(rows):
            if len(row) != size:
                problems.append(
                    f"{kind} '{pictureId}' row {rowNumber} has {len(row)} characters, but needs exactly {size}."
                )
            for symbol in sorted(set(row) - symbols):
                problems.append(f"{kind} '{pictureId}' row {rowNumber} uses '{symbol}', which is not in its palette.")

    return problems


def findRangeProblem(label, value, lowest, highest):
    if lowest <= value <= highest:
        return []
    return [f"{label} is {value}, but must be between {lowest} and {highest}."]


def findBodyProblems(entity, usedTextures):
    entityId = entity["id"]
    parts = entity["model"]["parts"]
    parents = {part["id"]: part["parent"] for part in parts}
    problems = findRangeProblem(f"The number of parts of entity '{entityId}'", len(parts), 1, highestPartCount)
    if len(parents) != len(parts):
        problems.append(f"Entity '{entityId}' uses the same part id twice.")

    for part in parts:
        label = f"Entity '{entityId}' part '{part['id']}'"
        for axis in ["x", "y", "z"]:
            problems += findRangeProblem(f"{label} size.{axis}", part["size"][axis], 1, 48)
            problems += findRangeProblem(f"{label} from.{axis}", part["from"][axis], -64, 80)
            problems += findRangeProblem(f"{label} pivot.{axis}", part["pivot"][axis], -64, 80)
            problems += findRangeProblem(f"{label} tilt.{axis}", part["tilt"][axis], -360, 360)
            if part["size"][axis] != int(part["size"][axis]):
                problems.append(f"{label} size.{axis} must be a whole number.")

        # Following the parents must end at a part without one.
        seenParts = {part["id"]}
        parent = part["parent"]
        while parent is not None:
            if parent not in parents:
                problems.append(f"{label} hangs on '{parent}', but there is no part with that id.")
                break
            if parent in seenParts:
                problems.append(f"{label} hangs on itself.")
                break
            seenParts.add(parent)
            parent = parents[parent]

        usedTextures.append((f"{label} texture", part["texture"]))
        for faceTexture in part["faceTextures"]:
            usedTextures.append((f"{label} {faceTexture['side']} texture", faceTexture["texture"]))

    if parts:
        lowest = min(part["from"]["y"] for part in parts)
        highest = max(part["from"]["y"] + part["size"]["y"] for part in parts)
        bodyHeight = (highest - lowest) / pixelsPerBlock
        if not entity["height"] / 2 <= bodyHeight <= entity["height"] * 2:
            problems.append(
                f"The body of entity '{entityId}' is {bodyHeight:.2f} blocks high, but its height is {entity['height']}. "
                "They must match, because height is the part that can be touched."
            )
        if not -4 <= lowest <= 8:
            problems.append(f"The body of entity '{entityId}' starts at y {lowest}, but the ground is at y 0.")
    return problems


def findDriveProblems(entity):
    drive = entity["drive"]
    label = f"Entity '{entity['id']}' drive"
    problems = findRangeProblem(f"{label} topSpeed", drive["topSpeed"], 1, 40)
    problems += findRangeProblem(f"{label} secondsToTopSpeed", drive["secondsToTopSpeed"], 0.1, 10)
    problems += findRangeProblem(f"{label} turnSpeed", drive["turnSpeed"], 20, 360)
    problems += findRangeProblem(f"{label} stepHeight", drive["stepHeight"], 0, 2)
    problems += findRangeProblem(f"{label} jumpHeight", drive["jumpHeight"], 0, 10)
    problems += findRangeProblem(f"The number of seats of entity '{entity['id']}'", len(drive["seats"]), 1, 6)
    for seat in drive["seats"]:
        for axis in ["x", "y", "z"]:
            problems += findRangeProblem(f"{label} seat {axis}", seat[axis], -64, 80)
    return problems


def hasFunction(invention, name):
    return re.search(rf"\b{name}\s*\(", invention["script"] + invention.get("code", "")) is not None


def findLifetimeProblems(invention, entity):
    """An entity that stays forever needs a way to get rid of it."""
    entityId = entity["id"]
    if entity["lifetimeSeconds"] != 0:
        return findRangeProblem(f"Entity '{entityId}' lifetimeSeconds", entity["lifetimeSeconds"], 0.1, 600)
    if hasFunction(invention, "onEntityHurt"):
        return []
    return [
        f"Entity '{entityId}' has lifetimeSeconds 0, so it stays forever. "
        "Then onEntityHurt must exist, so that a player can hit it to pick it up."
    ]


def findProblems(invention):
    """Returns a list of plain sentences. An empty list means the invention is usable."""
    problems = findPictureProblems(invention["textures"], "Texture", textureSize)
    # Inventions from before screen effects have no overlays.
    overlays = invention.get("overlays", [])
    problems += findPictureProblems(overlays, "Overlay", overlaySize)
    textureIds = {texture["id"] for texture in invention["textures"]}

    if len(invention["textures"]) > highestTextureCount:
        problems.append(f"Use at most {highestTextureCount} textures.")
    if len(overlays) > highestOverlayCount:
        problems.append(f"Use at most {highestOverlayCount} overlays.")
    if len(invention["entities"]) > 6:
        problems.append("Use at most 6 entities.")
    if len(invention["script"]) > 40000:
        problems.append("The script must be shorter than 40000 characters.")

    # Inventions from before inventions had their own code do not have this field.
    if len(invention.get("code", "")) > 60000:
        problems.append("The code must be shorter than 60000 characters.")

    problems += findRangeProblem("The length of name", len(invention["name"].strip()), 1, 40)
    problems += findRangeProblem("The length of description", len(invention["description"]), 1, 160)
    problems += findRangeProblem("craftedCount", invention["craftedCount"], 1, 64)
    problems += findRangeProblem("maxStackSize", invention["maxStackSize"], 1, 64)
    # These are the limits of the game itself. How strong an invention should be is up to its rarity.
    problems += findRangeProblem("durability", invention["durability"], 0, 1000000)
    problems += findRangeProblem("attackDamage", invention["attackDamage"], 0, 2048)
    problems += findRangeProblem("attackSpeed", invention["attackSpeed"], 0.1, 20)
    problems += findRangeProblem("miningSpeed", invention["miningSpeed"], 1, 1000000)
    problems += findRangeProblem("armorPoints", invention["armorPoints"], 0, 30)
    # Inventions from before these existed do not have them.
    problems += findRangeProblem("armorToughness", invention.get("armorToughness", 0), 0, 20)
    problems += findRangeProblem("knockbackResistance", invention.get("knockbackResistance", 0), 0, 1)

    # Inventions from before windows have no storage.
    storageSlots = invention.get("storageSlots", 0)
    problems += findRangeProblem("storageSlots", storageSlots, 0, 54)
    isStoredInItem = invention["block"] is None and not invention["entities"]
    if storageSlots > 0 and isStoredInItem and invention["maxStackSize"] != 1:
        problems.append("An item with storage must have maxStackSize 1.")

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
        problems += findLifetimeProblems(invention, entity)
        # Inventions from before driving do not have this field.
        if entity.get("drive") is not None:
            problems += findDriveProblems(entity)
        # Inventions from before 3D bodies do not have this field.
        if entity.get("model") is not None:
            problems += findBodyProblems(entity, usedTextures)
        if entity["lineColor"] is not None and not re.fullmatch(r"#[0-9a-fA-F]{6}", entity["lineColor"]):
            problems.append(f"Entity '{entityId}' lineColor must look like #a1b2c3.")

    for label, textureId in usedTextures:
        if textureId not in textureIds:
            problems.append(f"{label} is '{textureId}', but there is no texture with that id.")

    return problems
