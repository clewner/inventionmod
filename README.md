# Invention Mod

Put items that make nothing in the grid of an inventing table, pay for it, press **Invent!**, and an AI decides what they make. It writes the
item's idea, art and behaviour. Everyone whose game uses the same workshop then gets the same thing from that recipe.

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

To try the mod without AI and without cost, start the demo. It only knows three inventions: recipes with string make a
fishing rod, recipes with dirt make a crate, and everything else makes a paddle. Rotten flesh always fails.

    .venv/bin/python demoWorkshop.py

For real inventions, start the real workshop instead. Every invention costs money on your Claude Console account.

    ant auth login   # or set ANTHROPIC_API_KEY, ant CLI: https://platform.claude.com/docs/en/cli-sdks-libraries/cli/quickstart
    .venv/bin/python workshop.py

Creatures get 3D bodies, with legs that walk and heads that look around. Inventions from before 3D bodies existed
keep their flat pictures. To give those a body too, stop the workshop, run this in the same folder, and start it again:

    .venv/bin/python giveBodies.py

It asks Claude once or more for each older invention that has things moving in the world, so it costs money. It tells
you how many there are, and waits for your yes, before it starts.

## The inventing table

Inventing only works at an inventing table. Everything that was invented can be made at a normal crafting table, for free:

    gold ingot   book             gold ingot
    diamond      crafting table   diamond
    obsidian     obsidian         obsidian

Each invention costs 1 diamond, which goes into the slot next to the button, and 5 levels. The player gets both back
if the invention fails, or if the recipe turns out to exist already. In creative mode it is free. To change the price,
edit `inventingItem`, `inventingItemCount` and `inventingLevels` in `config/inventionmod.json` and start the world again.

## Secrets

Only the player who invents something is told about it. Other players find out when they see it, and have to work out
the recipe themselves. A player's game only hears about an invention once the player comes across it, and never gets
the recipe. The workshop sends fingerprints of recipes to the computers that run a world. A fingerprint cannot be read,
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
| `INVENTIONS_PER_DAY` | Most inventions and repairs a day, for everyone together | `200` |
| `INVENTIONS_PER_DAY_FOR_ONE_ADDRESS` | The same, for one internet address | `30` |

Behind a proxy, every player seems to have the same address, so raise the last one or set up Flask's `ProxyFix`.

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
