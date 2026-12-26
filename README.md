# Invention Mod

Put items in a crafting grid that make nothing, press **Invent!**, and an AI decides what they make. It writes the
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
fishing rod, recipes with dirt make a crate, and everything else makes a paddle.

    .venv/bin/python demoWorkshop.py

For real inventions, start the real workshop instead. Every invention costs money on your Claude Console account.

    ant auth login   # or set ANTHROPIC_API_KEY, ant CLI: https://platform.claude.com/docs/en/cli-sdks-libraries/cli/quickstart
    .venv/bin/python workshop.py

Creatures get 3D bodies, with legs that walk and heads that look around. Inventions from before 3D bodies existed
keep their flat pictures. To give those a body too, stop the workshop, run this in the same folder, and start it again:

    .venv/bin/python giveBodies.py

It asks Claude once or more for each older invention that has things moving in the world, so it costs money. It tells
you how many there are, and waits for your yes, before it starts.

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
    ./gradlew runClientGameTest   # plays through three inventions in the real game
    ./gradlew runGameTest         # a server receives the paddle that the client invented

    cd ../workshop
    .venv/bin/python -m unittest testWorkshop

## Limits

- Invented armor protects, but does not show on the player's body.
- All inventions are sent to each player who joins, so a very large recipe book makes joining slower.
