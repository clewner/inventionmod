"""Compares inventions with Minecraft's own gear, so that they are as strong as their ingredients deserve."""

from balance import strongestNumbers

armorNames = {"head": "headArmor", "chest": "chestArmor", "legs": "legsArmor", "feet": "feetArmor"}


def listLimits(power):
    return {name: numbers[power - 1] for name, numbers in strongestNumbers.items()}


def findStrengthProblems(invention, power):
    limits = listLimits(power)
    numbers = {
        "attackDamage": invention["attackDamage"],
        "miningSpeed": invention["miningSpeed"],
        "durability": invention["durability"],
        "armorToughness": invention["armorToughness"],
        "knockbackResistance": invention["knockbackResistance"],
    }
    # A bare hand hits fast, so only things that hit harder than a hand count.
    if invention["attackDamage"] > 1:
        numbers["damagePerSecond"] = round(invention["attackDamage"] * invention["attackSpeed"], 2)
    if invention["wearSlot"] in armorNames:
        numbers[armorNames[invention["wearSlot"]]] = invention["armorPoints"]
    return [
        f"{name} is {value}, but at power {power} it can be at most {limits[name]}."
        for name, value in numbers.items() if value > limits[name]
    ]


def describeGear(minecraftItems):
    """One line for each normal weapon, tool and piece of armor."""
    lines = []
    for item, facts in minecraftItems.items.items():
        stats = facts["stats"]
        isForAnimals = stats.get("wearSlot") == "body"
        if isForAnimals or ("attackDamage" not in stats and "armorPoints" not in stats):
            continue
        numbers = ", ".join(f"{name} {value:g}" for name, value in stats.items() if name != "wearSlot" and value != 0)
        lines.append(f"- {item.removeprefix('minecraft:')}: {numbers}")
    return "\n".join(lines)
