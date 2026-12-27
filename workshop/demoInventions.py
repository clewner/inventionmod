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
    "armorToughness": 0,
    "knockbackResistance": 0,
    "food": None,
    "block": None,
    "entities": [],
    "overlays": [],
    "storageSlots": 0,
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


def makeBox(partId, corner, size, texture, motion="none"):
    """A box of a body that turns around its own middle."""
    return {
        "id": partId,
        "parent": None,
        "from": dict(zip("xyz", corner)),
        "size": dict(zip("xyz", size)),
        "pivot": {axis: corner[index] + size[index] / 2 for index, axis in enumerate("xyz")},
        "tilt": {"x": 0, "y": 0, "z": 0},
        "texture": texture,
        "faceTextures": [],
        "motion": motion,
    }


def makePlainTexture(textureId, darkColor, lightColor):
    return {
        "id": textureId,
        "palette": [{"symbol": "d", "color": darkColor}, {"symbol": "l", "color": lightColor}],
        "rows": ["dlllllldllllllld", "llldllllllldllll"] * 8,
    }


cartBody = {"parts": [
    makeBox("floor", (-8, 4, -14), (16, 4, 28), "paint"),
    makeBox("hood", (-7, 8, 5), (14, 5, 8), "paint"),
    makeBox("seat", (-6, 8, -9), (12, 3, 9), "leather"),
    makeBox("back", (-6, 11, -11), (12, 10, 2), "leather"),
    makeBox("left_front_wheel", (8, 0, 6), (3, 7, 7), "rubber", "roll"),
    makeBox("right_front_wheel", (-11, 0, 6), (3, 7, 7), "rubber", "roll"),
    makeBox("left_back_wheel", (8, 0, -13), (3, 7, 7), "rubber", "roll"),
    makeBox("right_back_wheel", (-11, 0, -13), (3, 7, 7), "rubber", "roll"),
]}

saddleCart = {
    **plankPaddle,
    "name": "Saddle Cart",
    "description": "Place it and get on. {key1} is the horn. Sneak and click to open the trunk. Coal makes it faster.",
    "durability": 0,
    "textures": plankPaddle["textures"] + [
        makePlainTexture("paint", "#a02c28", "#c23a34"),
        makePlainTexture("leather", "#7a4a26", "#935c33"),
        makePlainTexture("rubber", "#26262a", "#34343a"),
    ],
    "storageSlots": 9,
    "entities": [{
        "id": "cart",
        "texture": "paint",
        "width": 1.4,
        "height": 1.2,
        "gravity": 0.06,
        "drag": 0.05,
        "bounciness": 0,
        "floatsOnWater": False,
        "lifetimeSeconds": 0,
        "glowsInTheDark": False,
        "lineColor": None,
        "model": cartBody,
        "drive": {
            "kind": "ground",
            "topSpeed": 12,
            "secondsToTopSpeed": 1,
            "turnSpeed": 120,
            "steersWithView": False,
            "stepHeight": 1,
            "jumpHeight": 0,
            "seats": [{"x": 0, "y": 11, "z": -3}, {"x": 0, "y": 13, "z": 8}],
        },
    }],
    "script": """
function onUseOnBlock(event) {
  const spot = event.position;
  event.world.spawn("cart", {x: spot.x + 0.5, y: spot.y + 1, z: spot.z + 0.5}, {x: 0, y: 0, z: 0});
  event.item.consume(1);
  return true;
}

function onEntityUsed(event) {
  if (!event.target.isSneaking) {
    return false;
  }
  showTrunk(event);
  return true;
}

function showTrunk(event) {
  event.target.openWindow({
    title: "Trunk",
    showsStorage: true,
    elements: [
      {type: "text", text: `Coal: ${event.storage.count("minecraft:coal")}`},
      {type: "button", id: "burn", text: "Burn a coal"}
    ]
  });
}

function onButton(event) {
  if (event.button === "burn" && event.storage.take("minecraft:coal", 1) === 1) {
    event.entity.setDrivePower(2);
    event.entity.data.set("boostTicksLeft", 200);
  }
  showTrunk(event);
}

function onKey(event) {
  if (event.key === 1 && event.isPressed) {
    event.world.playSound("minecraft:block.note_block.bass", event.entity.position, 2, 1);
    event.target.showMessage("Honk! Press {key1} again.");
    event.entity.data.set("honks", (event.entity.data.get("honks") || 0) + 1);
  }
}

function onEntityTick(event) {
  const cart = event.entity;
  const boostTicksLeft = cart.data.get("boostTicksLeft");
  if (boostTicksLeft > 0) {
    cart.data.set("boostTicksLeft", boostTicksLeft - 1);
    if (boostTicksLeft === 1) {
      cart.setDrivePower(1);
    }
  }
  const driver = cart.driver;
  if (driver !== null && event.world.time % 5 === 0) {
    const speed = Math.round(cart.speed);
    driver.showPanel(["Saddle Cart", `${speed} blocks per second`], "#ffb040", 1);
    cart.data.set("lastSpeed", cart.speed);
  }
}

function onEntityHitEntity(event) {
  event.entity.data.set("bumps", (event.entity.data.get("bumps") || 0) + 1);
}

function onEntityHurt(event) {
  event.target.giveInvention(1);
  event.entity.remove();
  return true;
}
""",
}

gadgetPack = {
    **plankPaddle,
    "name": "Gadget Pack",
    "description": "Right click opens it. {key2} is the night eye, {key3} the radar and the laser.",
    "durability": 0,
    "storageSlots": 18,
    "script": """
function onUse(event) {
  showPack(event, "Ready");
}

function showPack(event, status) {
  event.player.openWindow({
    title: "Gadget Pack",
    showsStorage: true,
    elements: [
      {type: "row", elements: [
        {type: "picture", texture: "paddle"},
        {type: "item", item: "minecraft:compass", count: 3},
        {type: "text", text: status, color: "#205080"}
      ]},
      {type: "meter", filled: 0.6, color: "#d06020", text: "Battery"},
      {type: "input", id: "name", text: "Your name"},
      {type: "row", elements: [
        {type: "button", id: "greet", text: "Greet"},
        {type: "button", id: "never", text: "Never", isDisabled: true}
      ]}
    ]
  });
}

function onButton(event) {
  event.item.data.set("lastButton", event.button);
  showPack(event, `Hello ${event.inputs.name}, ${event.storage.count("minecraft:apple")} apples`);
}

function onKey(event) {
  const player = event.player;
  if (event.key === 2 && event.isPressed) {
    if (player.hasScreenEffect("filter")) {
      player.stopScreenEffect("filter");
    } else {
      player.showFilter("green", 600);
    }
  }
  if (event.key === 3 && event.isPressed) {
    const eyes = player.eyePosition;
    const look = player.lookDirection;
    event.world.creaturesNear(player.position, 32).forEach(creature => {
      if (creature.id !== player.id) {
        player.showOutline(creature, "#ff4040", 20);
      }
    });
    event.world.showBeam({x: eyes.x + 0.3, y: eyes.y - 0.4, z: eyes.z},
        {x: eyes.x + look.x * 30, y: eyes.y + look.y * 30, z: eyes.z + look.z * 30}, "#ff3030", 0.15, 10);
  }
}
""",
}

switchboard = {
    **plankPaddle,
    "name": "Switchboard",
    "description": "Right click to open it.",
    "durability": 0,
    "storageSlots": 54,
    "script": "",
    "code": readDemoCode("switchboard"),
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
    if "minecraft:saddle" in ingredients:
        return saddleCart
    if "minecraft:copper_ingot" in ingredients:
        return gadgetPack
    if "minecraft:lever" in ingredients:
        return switchboard
    if "minecraft:glass" in ingredients:
        return lookoutScope
    return plankPaddle
