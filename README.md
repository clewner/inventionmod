# Invention Mod

Put at least two items that make nothing in the grid of an inventing table, pay for it, press **Invent!**, and an AI
decides what they make. It writes the item's idea, art and behaviour. Everyone whose game uses the same workshop then
gets the same thing from that recipe.

There are two parts:

- `mod/` is the Minecraft mod (Fabric, Minecraft 26.4.1).
- `workshop/` is a small Python program. It asks the AI and keeps the shared recipe book. One workshop serves every player.

## Install the mod

1. Install Fabric Loader for Minecraft 26.4.1 from https://fabricmc.net/use/installer/
2. Put `download/inventionmod-0.1.0.jar` from this repository and Fabric API (https://modrinth.com/mod/fabric-api, the version for 26.4.1) in your
   `mods` folder. On a Mac that is `~/Library/Application Support/minecraft/mods`.
3. For multiplayer, the server needs both files too.

## Start the workshop

You need Python 3.10 or newer.

    cd workshop
    python3 -m venv .venv
    .venv/bin/pip install -r requirements.txt

To try the mod without AI and without cost, start the demo. It only knows nine inventions: recipes with string make a
fishing rod, with dirt a crate, with glass a scope, with a saddle a cart to drive, with a copper ingot a backpack with
a window, with a lever a switchboard, with a clock a totem that runs its own code, with gravel a stone whose code never
ends, and everything else makes a paddle. Rotten flesh always fails.

    .venv/bin/python demoWorkshop.py

For real inventions, start the real workshop instead. Every invention costs money on your Claude Console account.

    ant auth login   # or set ANTHROPIC_API_KEY, ant CLI: https://platform.claude.com/docs/en/cli-sdks-libraries/cli/quickstart
    .venv/bin/python workshop.py

The first start takes a minute or two. The workshop downloads Minecraft's server from Mojang (about 250 MB on disk, in
`workshop/minecraftCode`) so that the AI can read how the game works. It needs the Java that comes with Minecraft
26.4.1, so start the game once before. If that does not work, the workshop says so, and inventions only use scripts.

Creatures get 3D bodies, with legs that walk and heads that look around. Inventions from before 3D bodies existed
keep their flat pictures. To give those a body too, stop the workshop, run this in the same folder, and start it again:

    .venv/bin/python giveBodies.py

It asks Claude once or more for each older invention that has things moving in the world, so it costs money. It tells
you how many there are, and waits for your yes, before it starts.

## How an invention is decided

1. **Family.** The workshop looks for the most similar recipes, among the earlier inventions and Minecraft's own. If there
   are any, Claude decides if a player would expect the new one to match one of them: the same thing in another material,
   another piece of the same set, or an upgrade of an invention that is an ingredient. Then it keeps the weirdness, the
   impact and the design of that one, and steps 2 and 3 are skipped. If nothing belongs together, it is a new idea, and
   Claude is not told about the others.
2. **Dice.** They set **weirdness**, how surprising the idea is, and **impact**, how much it matters. Some inventions are
   just a **material**, for making other things. Every recipe can get every roll, but
   rarer ones get a high impact a bit more often. If the dice say material, Claude first checks that the recipe makes
   sense as one. If it does not, the impact becomes 1.
3. **Ideas.** Claude thinks of five different ideas that fit. Another question checks how much each one matters, and
   ideas that go too far are replaced. So are ideas that repeat one of the latest 60 inventions. Claude does not see those
   while it thinks, because they would lead it to the same places. One of the five is picked at random.
4. **Rarity.** The workshop scores the recipe by how hard its ingredients are to get. The rarest one sets the score,
   and others that are nearly as rare add a little. If the recipe makes several things, they share what was added. If
   two ingredients are about as rare, the score also changes by up to 5% at random, and stays that way. Minecraft's own
   items go from 0 to 100, and inventions can go higher. This only decides how big the numbers are, such as damage and
   armor.
5. **Building.** Claude builds that idea. It gets the exact stats of the ingredients, and of Minecraft's own items that
   are a little less rare and a little rarer than the recipe, and places its numbers between those. Above 100, it goes
   on from there and looks at earlier inventions that are about as rare. There is no limit except those of the game itself.

In steps 1 and 5, Claude can search all inventions and all of Minecraft's items and recipes with SQL. That is a copy in
memory that can only be read. If someone is inventing a very similar recipe at the same moment, the second one waits
until the first is done, so that they can match. Choosing the weirdness or the impact in creative mode skips step 1.

All of these numbers are in `workshop/balance.py`: the chances, the rarity scores, and how similar
recipes have to be. Change them as you
like and start the workshop again. Only raw things have a score there, because the workshop works out crafted things from
their recipes. These two show what comes out of it:

    .venv/bin/python rarity.py             # the score of every item
    .venv/bin/python listInventions.py     # the dice of every invention, and the ideas that were not picked

The second one shows secret recipes too. Claude guesses the score of an item from another mod once, and the workshop keeps
it. Inventions from before this stay as they are.

## Inventions with their own code

Most inventions are a short script. When that is not enough, the AI writes real Java code for the server, which can
change anything the server decides: how arrows, creatures, damage, blocks, weather or time behave. For this, the AI
searches Minecraft's own code and compiles its code before the invention is finished. Such an invention takes longer and
costs more, because every lookup is another question to Claude.

The code only runs in the game that runs the world. Other players' games never get it. For what has to happen inside a
player's own game, the mod has the built-in tools below, which the AI can switch on.

These things protect you:

- The code is refused if it mentions files, the internet, other programs, threads or the inside of Java.
- Before an invention runs code in a world for the first time, the world is saved in Minecraft's `backups` folder. At
  most one backup is made in 30 minutes, and the last 3 are kept (`backupCount` in `config/inventionmod.json`).
- Code that does not end is stopped after 2 seconds, and code that keeps failing is switched off.
- If the game crashed, the code of all inventions stays off in that world until you switch it on again.
- Only a workshop on the same computer may send code. For a workshop somewhere else, put its address in
  `trustedWorkshopAddress` too, and only do that if you trust whoever runs it.

**This is not a real sandbox.** In singleplayer and in worlds that you open to friends, the code runs inside your own
game, on your computer. The rules stop accidents and simple tricks, but a clever trick around them could reach your files.
If you want real protection, run a separate Minecraft server under its own user account or on another computer.

Whoever opened the world, and the operators of a server, can use these commands, also without cheats:

| Command | What it does |
|---|---|
| `/inventions list` | Shows all inventions, and which ones run code |
| `/inventions backup` | Saves the world now |
| `/inventions remove <name>` | Takes an invention out of your worlds. Its items stop working |
| `/inventions restore <name>` | Brings it back |
| `/inventions code off` | Stops the code of all inventions |
| `/inventions code off <name>` | Stops the code of one invention |
| `/inventions code on` | Starts it again. A name works here too |

To put a backup back, close the world, unpack the file, and move the folder inside it to Minecraft's `saves` folder.

To remove an invention for everyone who uses the workshop, so that its recipe can become something new, stop the
workshop and run this in the same folder. It cannot be undone:

    .venv/bin/python removeInvention.py "Copper Scope"

## Start fresh

To forget all inventions, so that every recipe can be invented again, stop the workshop and run this in the same folder:

    .venv/bin/python startFresh.py

It waits for your yes, and keeps the old inventions in a file called `inventions-before-` and the time. Then start the
workshop again. Every world that uses the workshop forgets the old inventions a few seconds after it is opened, and the
Book of Inventions no longer lists them. To get them back, stop the workshop and rename that file to `inventions.db`.
Do that before you invent anything new, or put the new `inventions.db` somewhere else first.

What is left of the old inventions in a world:

- **Items** stay in chests and inventories, but do nothing and have no picture. You can throw them away.
- **Blocks** stay where they are, but do nothing, and drop nothing when you break them.
- **Creatures and vehicles** disappear when their part of the world is loaded, with everything in them.

Things stored inside an old invention may be lost, so take them out first.

## Driving, windows and keys

- **Driving.** Players can sit on an invention and steer it on the ground, on water or in the air, with up to 6 seats.
  It moves with W, A, S and D like a boat. In the air, jump goes up and sprint goes down. Sneak gets off, and hitting it
  usually gives the item back.
- **Windows.** An invention can open its own window with texts, buttons, meters, pictures and fields to type in. It can
  also hold real items, like a backpack, a machine or a trunk.
- **Three extra keys.** They are R, V and B, and you can change them in the controls settings under "Inventions". The
  description of an invention says which one it uses.
- **Pictures in the world.** Glowing beams, which everyone near sees, and outlines of creatures through walls, which only
  the player with the item sees.

Everyone who plays needs this version of the mod for these.

## Effects on the screen

Inventions can zoom the view, put a picture over the screen (such as the inside of a scope), tint it, change its
colors (such as night vision), shake the camera and show a small meter or a few lines of text. These end by themselves
when the item is put away, the player dies or the script fails. On other
players' screens, only a weak tint and a small shake are possible, for a moment and at most once in 5 seconds.

Inventions from before this keep working as they did. To let the AI change one of them, stop the workshop, run this in
the same folder with the name of the invention and your wish, and start the workshop again:

    .venv/bin/python improveInvention.py "Copper Scope" "Use the real zoom and a scope overlay instead of slowness."

It costs about as much as a new invention, and waits for your yes. Without a name and a wish, it lists all names.

## The inventing table

Inventing only works at an inventing table. Everything that was invented can be made at a normal crafting table, for free:

    gold ingot   book             gold ingot
    diamond      crafting table   diamond
    obsidian     obsidian         obsidian

Each invention costs 1 diamond, which goes into the slot next to the button, and 5 levels. The player gets both back
if the invention fails, or if the recipe turns out to exist already. In creative mode it is free. To change the price,
edit `inventingItem`, `inventingItemCount` and `inventingLevels` in `config/inventionmod.json` and start the world again.

## Choosing the numbers in creative mode

In creative mode, a panel next to the inventing table shows the weirdness, the impact and the rarity. Each one can be
set, or left on automatic. The grey number is the rarity that the formula gives. After inventing, the panel and the chat
say what the invention was made with. On a small screen, Minecraft's green recipe book takes the place of the
panel. The button "Axes" then closes the book and brings the panel back.

What you choose stays that way for everyone who uses the workshop, in survival too. Dirt and a stick with rarity 500 are
a very strong item that anyone can make, and it counts as 500 when it is used in another recipe.

In survival, the inventing table does not show these numbers, and the server ignores a changed game that asks for them or sends them. But
anyone who runs their own world can use creative mode there. To switch choosing off for everyone, start the workshop
with `ALLOW_CREATIVE_CHOICES=no`.

## The Book of Inventions

Craft a book and a crafting table together. Hold it and use it to see everything that you invented, with the picture,
the description, the recipe, the weirdness, the impact, the rarity and what it matches, in survival too. If it matches
an invention of someone else, the book does not say which one. It always lists the inventions of the player who opens it, so nobody learns your recipes
by taking your book. It knows what you invented since this version of the mod, in all worlds on the same computer or server.

The list is in `config/inventionmod-invented-recipes.json` on the computer that runs the world. Whoever has that computer
can read everyone's recipes there.

## Secrets

Only the player who invents something is told about it. Other players find out when they see it, and have to work out
the recipe themselves. A player's game only hears about an invention once the player comes across it, and never gets
the recipe. When a player just sees it, their game only gets what it needs to draw it. The name, description and stats
follow once the player has the item, or can see it in an open chest. The workshop sends fingerprints of recipes to the computers that run a world. A fingerprint cannot be read,
but someone who can program could try many recipes against it. The names and scripts are readable there, in
`config/inventionmod-inventions.json`.

## Share with everyone

The mod looks for the workshop on your own computer. To share, run the workshop on a computer that is always on, and
put its address in `config/inventionmod.json` (`workshopAddress`). Change the default in `ModSettings.java` before you
give the mod to others, so that they do not have to. Put the workshop behind HTTPS.

These environment variables change the workshop:

| Name | Meaning | Default |
|---|---|---|
| `WORKSHOP_DATABASE` | File with all inventions. Keep a backup of it. | `inventions.db` |
| `WORKSHOP_HOST` | Use `0.0.0.0` to let other computers in | `127.0.0.1` |
| `PORT` | | `8787` |
| `WORKSHOP_CODE_FOLDER` | Where Minecraft's code is kept for the AI. It can be deleted, and comes back | `minecraftCode` |
| `ALLOW_CREATIVE_CHOICES` | `no` ignores what players choose in creative mode | `yes` |
| `INVENTIONS_PER_DAY` | Most inventions and repairs a day, for everyone together | `200` |
| `INVENTIONS_PER_DAY_FOR_ONE_ADDRESS` | The same, for one internet address | `30` |

When a limit is reached, the game says which one. It starts again at midnight. To raise it, stop the workshop and start
it with a higher number, such as:

    INVENTIONS_PER_DAY_FOR_ONE_ADDRESS=100 .venv/bin/python workshop.py

Behind a proxy, every player seems to have the same address, so raise the last one or set up Flask's `ProxyFix`.

When the mod moves to a new version of Minecraft, `makeMinecraftItems.py` reads the stats and recipes of all items again.

## Build and test

Building needs Java 25. The game tests need `demoWorkshop.py` to be running, freshly started.

    cd mod
    ./gradlew assemble            # makes build/libs/inventionmod-0.1.0.jar
    ./gradlew test                # the script engine
    ./gradlew runClientGameTest   # plays through inventing and paying in the real game
    ./gradlew runGameTest         # a server receives the paddle that the client invented

    cd ../workshop
    .venv/bin/python -m unittest testWorkshop

## Limits

- Invented armor protects, but does not show on the player's body.
