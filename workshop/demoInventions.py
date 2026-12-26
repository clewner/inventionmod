"""Finished inventions for trying the mod without an AI key. They were written by hand, not by the inventor."""

from pathlib import Path


def readFishingRodScript():
    """The rod uses the example script from the guide, so testing the rod also tests the guide."""
    guideText = Path(__file__).with_name("inventorGuide.md").read_text(encoding="utf-8")
    return guideText.split("```javascript\n")[-1].split("```")[0]


plainInvention = {
    "designNotes": "Made by hand for the demo.",
    "craftedCount": 1,
    "maxStackSize": 1,
    "durability": 0,
    "shimmers": False,
    "heldLikeTool": True,
    "attackDamage": 1,
    "attackSpeed": 4,
    "toolType": "none",
    "miningSpeed": 1,
    "wearSlot": "none",
    "armorPoints": 0,
    "food": None,
    "block": None,
    "entities": [],
    "overlays": [],
    "script": "",
    "code": "",
}

woodPalette = [
    {"symbol": "o", "color": "#4a3820"},
    {"symbol": "d", "color": "#7e6237"},
    {"symbol": "m", "color": "#9f844d"},
    {"symbol": "l", "color": "#b8945f"},
    {"symbol": "h", "color": "#cfae78"},
    {"symbol": "s", "color": "#684e1e"},
    {"symbol": "t", "color": "#896727"},
]

plankPaddle = {
    **plainInvention,
    "name": "Plank Paddle",
    "description": "Hit a creature to bat it far away.",
    "durability": 80,
    "attackDamage": 2,
    "attackSpeed": 1.6,
    "itemTexture": "paddle",
    "textures": [{
        "id": "paddle",
        "palette": woodPalette,
        "rows": [
            ".........ooooo..",
            "........ohhllmo.",
            ".......ohlldlmmo",
            "......ohlldlmmdo",
            "......olldlmmddo",
            "......oldlmmdmdo",
            "......olmmdmmdo.",
            ".......ommdmdo..",
            "......otoddoo...",
            ".....otsooo.....",
            "....otso........",
            "...otso.........",
            "..otso..........",
            ".otso...........",
            ".oso............",
            "..o.............",
        ],
    }],
    "script": """
function onHitEntity(event) {
  const look = event.player.lookDirection;
  event.target.push({x: look.x * 1.6, y: 0.7, z: look.z * 1.6});
  event.world.playSound("minecraft:entity.player.attack.knockback", event.target.position, 1, 0.8);
  event.world.showParticles("minecraft:cloud", event.target.position, 12, 0.3, 0.05);
}
""",
}

bobberRod = {
    **plainInvention,
    "name": "Bobber Rod",
    "description": "Cast into water, and pull it in when the bobber dips.",
    "durability": 64,
    "itemTexture": "rod",
    "textures": [
        {
            "id": "rod",
            "palette": woodPalette + [{"symbol": "w", "color": "#d8d8d8"}, {"symbol": "r", "color": "#c03a2b"}],
            "rows": [
                "..............o.",
                ".............oto",
                "............otow",
                "...........otsow",
                "..........otso.w",
                ".........otso..w",
                "........otso...w",
                ".......otso....w",
                "......otso.....w",
                ".....otso.....w.",
                "....otso.....rr.",
                "...ottoo.....ww.",
                "..otthho........",
                ".ottsoo.........",
                "otsso...........",
                ".oo.............",
            ],
        },
        {
            "id": "bobber",
            "palette": [
                {"symbol": "r", "color": "#c03a2b"},
                {"symbol": "k", "color": "#e25b48"},
                {"symbol": "d", "color": "#8a2319"},
                {"symbol": "w", "color": "#ededed"},
                {"symbol": "g", "color": "#b9b9b9"},
                {"symbol": "s", "color": "#5a4322"},
            ],
            "rows": [
                ".......ss.......",
                ".......ss.......",
                ".....dddddd.....",
                "...ddrrrrrrdd...",
                "..drkkrrrrrrrd..",
                "..drkkrrrrrrrd..",
                ".drkkrrrrrrrrrd.",
                ".drrrrrrrrrrrrd.",
                ".gwwwwwwwwwwwwg.",
                ".gwwwwwwwwwwwwg.",
                "..gwwwwwwwwwwg..",
                "..gwwwwwwwwwgg..",
                "...ggwwwwwwgg...",
                ".....gggggg.....",
                "................",
                "................",
            ],
        },
    ],
    "entities": [{
        "id": "bobber",
        "texture": "bobber",
        "width": 0.3,
        "height": 0.3,
        "gravity": 0.03,
        "drag": 0.05,
        "bounciness": 0,
        "floatsOnWater": True,
        "lifetimeSeconds": 120,
        "glowsInTheDark": False,
        "lineColor": "#1e1e1e",
    }],
    "script": readFishingRodScript(),
}

sproutCrate = {
    **plainInvention,
    "name": "Sprout Crate",
    "description": "Place it next to crops to help them grow. Right click it to see how much it helped.",
    "maxStackSize": 64,
    "heldLikeTool": False,
    "itemTexture": "side",
    "textures": [
        {
            "id": "side",
            "palette": woodPalette + [{"symbol": "g", "color": "#5f9c3a"}, {"symbol": "n", "color": "#3f7327"}],
            "rows": [
                "oooooooooooooooo",
                "ohhhhhhhhhhhhhho",
                "ohllllllllllllmo",
                "oooooooooooooooo",
                "olllmlllllmllldo",
                "olmlllgglllllldo",
                "olllggngllggmldo",
                "olmllgnglgnglldo",
                "oooooongnnoooooo",
                "olllllmgnllmlldo",
                "olmlllllnlllmldo",
                "olllmlllnlllllmo",
                "oooooooooooooooo",
                "ohllllllllllllmo",
                "ommmmmmmmmmmmmdo",
                "oooooooooooooooo",
            ],
        },
        {
            "id": "top",
            "palette": woodPalette + [
                {"symbol": "e", "color": "#5b3e28"},
                {"symbol": "f", "color": "#6e4c32"},
                {"symbol": "g", "color": "#5f9c3a"},
                {"symbol": "n", "color": "#3f7327"},
            ],
            "rows": [
                "oooooooooooooooo",
                "ohhhhhhhhhhhhhho",
                "ohoooooooooooomo",
                "ohoeefeegeeefomo",
                "ohofegeegneeeomo",
                "ohoeegneefeefomo",
                "ohoefneefeegeomo",
                "ohoeefeeeefgnomo",
                "ohogeeefeeenfomo",
                "ohognefeegeeeomo",
                "ohoenfeeegnefomo",
                "ohoeefeefeneeomo",
                "ohofeeeefeeefomo",
                "ohoooooooooooomo",
                "ommmmmmmmmmmmmdo",
                "oooooooooooooooo",
            ],
        },
        {
            "id": "bottom",
            "palette": woodPalette,
            "rows": [
                "oooooooooooooooo",
                "ollllmlllllllldo",
                "ommllllllmmllldo",
                "olllllmmllllmmdo",
                "oooooooooooooooo",
                "ollmmllllllllldo",
                "ollllllmmmllmldo",
                "ommllllllllllldo",
                "oooooooooooooooo",
                "ollllmmlllllmldo",
                "olmlllllllmmlldo",
                "ollllllmllllllmo",
                "oooooooooooooooo",
                "olllmmlllllmlldo",
                "ommllllllmllllmo",
                "oooooooooooooooo",
            ],
        },
    ],
    "block": {"topTexture": "top", "sideTexture": "side", "bottomTexture": "bottom"},
    "script": """
function onBlockTick(event) {
  const world = event.world;
  const crate = event.position;
  const plant = {
    x: crate.x + world.randomInteger(-2, 2),
    y: crate.y,
    z: crate.z + world.randomInteger(-2, 2)
  };
  if (world.growPlant(plant)) {
    const helped = event.blockData.get("helped");
    event.blockData.set("helped", (helped === null ? 0 : helped) + 1);
    world.showParticles("minecraft:happy_villager", {x: plant.x + 0.5, y: plant.y + 0.5, z: plant.z + 0.5}, 8, 0.3, 0);
  }
}

function onBlockUsed(event) {
  const helped = event.blockData.get("helped");
  event.player.showMessage(`This crate helped plants grow ${helped === null ? 0 : helped} times.`);
}
""",
}


def drawScopeQuarter():
    """The top left quarter of a round window with a thin cross in it."""
    rows = []
    for y in range(32):
        row = ""
        for x in range(32):
            distance = ((x - 31.5) ** 2 + (y - 31.5) ** 2) ** 0.5
            isCross = (x == 31 or y == 31) and distance > 6
            if distance > 30:
                row += "b"
            elif distance > 28:
                row += "s"
            elif isCross:
                row += "c"
            else:
                row += "."
        rows.append(row)
    return rows


lookoutScope = {
    **plainInvention,
    "name": "Lookout Scope",
    "description": "Right click to look far away, and again to stop. A hit makes the other one dizzy.",
    "itemTexture": "scope",
    "textures": [{**plankPaddle["textures"][0], "id": "scope"}],
    "overlays": [{
        "id": "view",
        "palette": [
            {"symbol": "b", "color": "#0b0a08", "opacity": 1},
            {"symbol": "s", "color": "#3a2c1a", "opacity": 0.8},
            {"symbol": "c", "color": "#0b0a08", "opacity": 0.6},
        ],
        "rows": drawScopeQuarter(),
        "isMirrored": True,
        "fillsScreen": False,
    }],
    "script": """
function onUse(event) {
  const player = event.player;
  if (player.isSneaking) {
    player.zoom(8, 600);
    player.tintScreen("#ff0000", 0.5, 600);
    event.world.noSuchFunction();
  }
  if (player.hasScreenEffect("zoom")) {
    player.stopScreenEffect("zoom");
    player.stopScreenEffect("overlay");
    player.stopScreenEffect("meter");
    return;
  }
  player.zoom(5, 600);
  player.showOverlay("view", 600);
  player.showMeter(0.75, "#e0a030", "3 / 4", 600);
}

function onHitEntity(event) {
  event.player.shakeCamera(1, 2);
  if (event.target.isPlayer) {
    event.target.zoom(10, 600);
    event.target.tintScreen("#30ff30", 0.5, 600);
  }
}
""",
}


def readDemoCode(name):
    return Path(__file__).with_name("demoCode").joinpath(name + ".java").read_text(encoding="utf-8")


blastTotem = {
    **plankPaddle,
    "name": "Blast Totem",
    "description": "Hold it: arrows explode, falls do not hurt, and hits count double.",
    "script": "",
    "code": readDemoCode("blastTotem"),
}

loopStone = {
    **plankPaddle,
    "name": "Loop Stone",
    "description": "Right click it to see how the game deals with code that never ends.",
    "script": "",
    "code": readDemoCode("loopStone"),
}


def pickInvention(recipe):
    ingredients = [item for row in recipe for item in row]
    if "minecraft:string" in ingredients:
        return bobberRod
    if "minecraft:dirt" in ingredients:
        return sproutCrate
    if "minecraft:clock" in ingredients:
        return blastTotem
    if "minecraft:gravel" in ingredients:
        return loopStone
    if "minecraft:glass" in ingredients:
        return lookoutScope
    return plankPaddle
