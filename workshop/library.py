"""Lets Claude search all inventions and Minecraft's own items and recipes with SQL.

It is a copy in memory, made for one invention. Nothing that Claude writes in a search can change or reach the real
recipe book."""

import json
import sqlite3
import time

from ingredients import inventionPrefix, readInventionStats
from recipe import listFilledSlots, readRecipeKey
from strength import findKind

highestRowCount = 40
highestTextLength = 12000
highestSeconds = 3
stepsBetweenChecks = 10000
allowedFunctions = [
    "abs", "avg", "coalesce", "count", "glob", "group_concat", "ifnull", "instr", "length", "like", "lower", "max", "min",
    "round", "substr", "sum", "upper",
]
statNames = [
    "attackDamage", "attackSpeed", "miningSpeed", "wearSlot", "armorPoints", "armorToughness", "knockbackResistance",
    "durability", "nutrition", "saturation",
]

searchTool = {
    "name": "searchLibrary",
    "description": (
        "Searches all earlier inventions and all of Minecraft's items and recipes with one SQLite SELECT. It gives at "
        f"most {highestRowCount} rows, so ask for few columns and use LIMIT. These are the tables:\n"
        "- items(item, origin, name, description, idea, kind, rarity, weirdness, impact, "
        f"{', '.join(statNames)}). origin is 'minecraft' or 'invention'. Only inventions have a description, idea, "
        "weirdness and impact. impact is a text: 'material' or '1' to '5'. kind is a text such as 'swords', 'axes', "
        "'helmets', 'chestplates', 'food' or 'other weapons', or NULL. A stat that an item does not have is NULL.\n"
        "- recipes(recipeId, item, madeCount, layout). layout is the grid as JSON, or NULL if it is not made by crafting.\n"
        "- ingredients(recipeId, ingredient, amount). An ingredient can be an item or a tag that starts with #.\n"
        "- tagItems(tag, item) lists the items of each tag."
    ),
    "input_schema": {
        "type": "object",
        "properties": {
            "query": {
                "type": "string",
                "description": (
                    "Such as: SELECT name, rarity, attackDamage FROM items WHERE kind = 'swords' AND rarity BETWEEN 40 "
                    "AND 60 ORDER BY rarity LIMIT 10"
                ),
            },
        },
        "required": ["query"],
        "additionalProperties": False,
    },
}


def allowReading(action, firstName, secondName, databaseName, triggerName):
    """SQLite asks this about everything that a search wants to do."""
    if action in [sqlite3.SQLITE_SELECT, sqlite3.SQLITE_READ]:
        return sqlite3.SQLITE_OK
    if action == sqlite3.SQLITE_FUNCTION and secondName.lower() in allowedFunctions:
        return sqlite3.SQLITE_OK
    return sqlite3.SQLITE_DENY


class Library:
    def __init__(self, recipeBook, minecraftItems, ingredientBook):
        self.connection = sqlite3.connect(":memory:", check_same_thread=False)
        self.makeTables()
        self.addMinecraft(minecraftItems)
        self.addInventions(recipeBook, ingredientBook)
        self.connection.commit()
        self.connection.set_authorizer(allowReading)

    def makeTables(self):
        self.connection.executescript(f"""
            CREATE TABLE items (
                item TEXT PRIMARY KEY, origin, name, description, idea, kind, rarity, weirdness, impact, {', '.join(statNames)}
            );
            CREATE TABLE recipes (recipeId INTEGER PRIMARY KEY, item, madeCount, layout);
            CREATE TABLE ingredients (recipeId, ingredient, amount);
            CREATE TABLE tagItems (tag, item);
            CREATE INDEX recipesByItem ON recipes (item);
            CREATE INDEX ingredientsByRecipe ON ingredients (recipeId);
            CREATE INDEX ingredientsByName ON ingredients (ingredient);
        """)

    def addItem(self, facts):
        names = ", ".join(facts)
        places = ", ".join("?" for name in facts)
        self.connection.execute(f"INSERT INTO items ({names}) VALUES ({places})", list(facts.values()))

    def addRecipe(self, item, madeCount, rows, ingredients):
        layout = None if rows is None else json.dumps(rows)
        cursor = self.connection.execute(
            "INSERT INTO recipes (item, madeCount, layout) VALUES (?, ?, ?)", (item, madeCount, layout)
        )
        # A slot that takes one of several items is written as a list.
        names = [name if isinstance(name, str) else json.dumps(name) for name in ingredients]
        for name in sorted(set(names)):
            self.connection.execute("INSERT INTO ingredients VALUES (?, ?, ?)", (cursor.lastrowid, name, names.count(name)))

    def addMinecraft(self, minecraftItems):
        for item, facts in minecraftItems.items.items():
            self.addItem({
                "item": item,
                "origin": "minecraft",
                "name": item.removeprefix("minecraft:").replace("_", " "),
                "kind": findKind(item, facts["stats"]),
                "rarity": round(minecraftItems.scores.get(item, 0), 1),
                **facts["stats"],
            })
            for recipe in facts["recipes"]:
                self.addRecipe(item, recipe["count"], recipe.get("rows"), recipe["ingredients"])
        for tag in minecraftItems.tags:
            for item in set(minecraftItems.listItems(tag)):
                self.connection.execute("INSERT INTO tagItems VALUES (?, ?)", (tag, item))

    def addInventions(self, recipeBook, ingredientBook):
        for invention in recipeBook.listAll():
            definition = invention["definition"]
            stats = readInventionStats(definition)
            rolls = recipeBook.findRolls(invention["id"])
            facts = {
                "item": inventionPrefix + invention["id"],
                "origin": "invention",
                "name": definition["name"],
                "description": definition["description"],
                "kind": findKind("", stats),
                "rarity": round(ingredientBook.scoreInvention(invention), 1),
                **stats,
            }
            # The first inventions have no dice.
            if rolls is not None:
                facts["idea"] = rolls["chosenIdea"]["whatItDoes"]
                facts["weirdness"] = rolls["weirdness"]
                facts["impact"] = str(rolls["impact"])
            self.addItem(facts)
            rows = readRecipeKey(invention["recipeKey"])
            self.addRecipe(facts["item"], definition["craftedCount"], rows, listFilledSlots(rows))

    def hasItem(self, item):
        return self.connection.execute("SELECT count(*) FROM items WHERE item = ?", (item,)).fetchone()[0] == 1

    def search(self, query):
        """Returns the rows as text, or the problem with the query."""
        endTime = time.monotonic() + highestSeconds
        self.connection.set_progress_handler(lambda: time.monotonic() > endTime, stepsBetweenChecks)
        try:
            cursor = self.connection.execute(query)
            if cursor.description is None:
                return "Only a SELECT gives an answer."
            columnNames = [column[0] for column in cursor.description]
            rows = cursor.fetchmany(highestRowCount + 1)
        except (sqlite3.Error, sqlite3.Warning, ValueError) as problem:
            return f"The search failed: {problem}"
        finally:
            self.connection.set_progress_handler(None, 0)

        lines = [json.dumps(columnNames)] + [json.dumps(row, default=str) for row in rows[:highestRowCount]]
        if len(rows) > highestRowCount:
            lines.append(f"There are more than {highestRowCount} rows. The rest is left out.")
        text = "\n".join(lines)
        if len(text) > highestTextLength:
            return text[:highestTextLength] + "\nThe rest is left out because it is too long."
        return text

    def close(self):
        self.connection.close()
