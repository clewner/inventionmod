"""Finds Minecraft's own items that are about as rare as an invention, so that Claude can compare its numbers with them."""

minecraftPrefix = "minecraft:"
neighborCount = 2
kindsByEnding = {
    "_sword": "swords", "_spear": "spears", "_axe": "axes", "_pickaxe": "pickaxes", "_shovel": "shovels", "_hoe": "hoes",
}
kindsByWearSlot = {"head": "helmets", "chest": "chestplates", "legs": "leggings", "feet": "boots"}


def findKind(item, stats):
    """None for things without stats that an invention can have."""
    if "nutrition" in stats:
        return "food"
    if "armorPoints" in stats:
        # Armor for animals has its own wear slot, and does not count.
        return kindsByWearSlot.get(stats["wearSlot"])
    if "attackDamage" not in stats:
        return None
    # The longest ending is first, because a pickaxe is not an axe.
    for ending in sorted(kindsByEnding, key=len, reverse=True):
        if item.endswith(ending):
            return kindsByEnding[ending]
    return "other weapons"


def groupByKind(minecraftItems):
    """Lists the items of each kind from common to rare."""
    kinds = {}
    for item, facts in minecraftItems.items.items():
        kind = findKind(item, facts["stats"])
        if kind is not None:
            kinds.setdefault(kind, []).append((round(minecraftItems.scores[item]), item, facts["stats"]))
    for entries in kinds.values():
        entries.sort(key=lambda entry: (entry[0], entry[1]))
    return kinds


def describeItem(entry):
    score, item, stats = entry
    numbers = ", ".join(f"{name} {value:g}" for name, value in stats.items() if name != "wearSlot" and value != 0)
    return f"  - {item.removeprefix(minecraftPrefix)}, rarity {score}: {numbers}"


def describeSimilarItems(minecraftItems, score):
    """For each kind, the items that are just as rare or a little less, and those that are a little rarer."""
    lines = []
    for kind, entries in groupByKind(minecraftItems).items():
        lessRare = [entry for entry in entries if entry[0] <= score][-neighborCount:]
        rarer = [entry for entry in entries if entry[0] > score][:neighborCount]
        lines.append(f"- {kind}")
        lines += [describeItem(entry) for entry in lessRare + rarer]
        if not rarer:
            lines.append("  - nothing of this kind is rarer")
    return "\n".join(lines)
