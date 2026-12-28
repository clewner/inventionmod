"""All the numbers that decide how strange, how important and how rare inventions get.

You can change everything here. Start the workshop again afterwards. Inventions that exist already do not change."""

# How likely each level is, in percent. Claude sees the level and its text, but not the chances.
weirdnessLevels = {
    1: (15, "plainer than most Minecraft items, the most obvious thing you could make"),
    2: (40, "what you'd guess, like most of Minecraft's items"),
    3: (24, "as odd as Minecraft's odd items"),
    4: (12, "odder than anything in Minecraft"),
    5: (6, "hard to explain to a friend"),
    6: (3, "something nobody else would think of"),
}
impactLevels = {
    "material": (15, "just a material: an ingredient for making other things, with little or no use of its own"),
    1: (10, "fun to have but changes nothing"),
    2: (40, "has some use cases"),
    3: (22, "more broadly useful"),
    4: (10, "changes how you play the game"),
    5: (3, "as big a deal as anything in the game"),
}
# If the dice say material but Claude thinks that the recipe does not make sense as one, the impact becomes 1.
# These chances of impact are for a recipe with rarity 0. The rarer the recipe, the more likely a high impact gets, but it
# stays mostly random. A smaller number here makes rarity matter more. The chance of a material always stays the same.
rarityForDoubleGrowth = 200
# A recipe is as rare as its rarest item, plus a little for each other item that is nearly as rare:
# - A close item has more than 90% of the rarest score. It adds 1/75 of the rarest score.
# - A middle item has 60% to 90% of the rarest score. It adds 1/150 of the rarest score.
# - Anything lower adds nothing.
# If the recipe makes several things, they share what was added.
closeItemPercent = 90
closeItemDivisor = 75
middleItemPercent = 60
middleItemDivisor = 150
# An invention gets a lasting random change of its score, up to this many percent up or down. That only happens if another
# ingredient has more than 75% of the rarest score.
highestLuckPercent = 5
luckItemPercent = 75

# Which recipes Claude gets to see to decide if a new invention belongs with something that exists already. The similarity
# goes from 0 for nothing in common to 1 for the same recipe. If nothing is similar enough, the invention is a new idea.
lowestSimilarity = 0.45
closestInventionCount = 5
closestMinecraftCount = 3
# A new idea that is too much like one of this many latest inventions is replaced by another one.
rememberedIdeaCount = 60
# If someone is inventing a recipe at the moment that is at least this similar, the new one waits until that is done.
similarityToWaitFor = 0.59

# How hard it is to get one in normal survival, the easiest way, from 0 to 100. Only things that you mine, farm, find,
# trade or get from a mob are listed here. The workshop works out whatever is made from other things.
# A score here always wins, so you can also list something that has a recipe. A * stands for any letters, and a full
# name wins over a name with a *. The names are without "minecraft:". Buckets of water, milk and lava have the score of
# what is inside, because crafting gives the bucket back.
rawScores = {
    # Lying around from the first minute.
    1: ["water_bucket", "dirt", "*_leaves", "*short_grass", "*tall_grass", "*fern", "*_dry_grass", "dead_bush", "bush",
        "wheat_seeds", "sand", "*gravel", "farmland", "dirt_path", "rooted_dirt", "stick", "snowball", "mud", "podzol",
        "cobblestone", "clay_ball", "cobbled_deepslate", "*_sapling", "firefly_bush", "leaf_litter"],
    2: ["*_log", "stripped_*", "red_sand", "flint", "cactus", "cactus_flower", "sugar_cane", "seagrass", "kelp",
        "vine", "tuff", "bamboo", "lily_pad", "*_tulip", "dandelion", "poppy", "allium", "azure_bluet", "oxeye_daisy",
        "cornflower", "lily_of_the_valley", "blue_orchid", "sunflower", "lilac", "rose_bush", "peony", "pink_petals",
        "wildflowers", "*_eyeblossom", "hanging_roots", "red_shrub", "*pale_hanging_moss", "*wool", "calcite",
        "granite", "diorite", "andesite", "grass_block", "mangrove_roots", "mangrove_propagule"],
    4: ["milk_bucket", "feather", "egg", "*_egg", "rotten_flesh", "beef", "porkchop", "mutton", "chicken", "rabbit",
        "cod", "salmon", "apple", "wheat", "carrot", "potato", "poisonous_potato", "beetroot", "beetroot_seeds",
        "sweet_berries", "glow_berries", "pumpkin", "carved_pumpkin", "melon_slice", "melon", "*mushroom",
        "*mushroom_block", "mushroom_stem", "leather", "rabbit_hide", "ink_sac", "bone", "string", "spider_eye",
        "*ice", "icicle", "pointed_dripstone", "glow_lichen", "white_concrete", "*_concrete", "terracotta",
        "*infested_*", "cinnabar", "sulfur*"],
    8: ["lava_bucket", "coal", "coal_ore", "deepslate_coal_ore", "gunpowder", "cobweb", "moss_block",
        "pale_moss_block", "*dripleaf", "azalea", "flowering_azalea", "spore_blossom", "tropical_fish", "pufferfish",
        "cocoa_beans", "ice_ball", "honeycomb", "sea_pickle", "*coral", "*coral_fan", "*coral_block", "mycelium",
        "bee_nest", "ice_crystal", "written_book", "firework_star", "*suspicious_*", "resin_clump", "creaking_heart",
        "honey_bottle"],
    # Iron tools and the first dangerous places.
    15: ["copper_ore", "deepslate_copper_ore", "raw_copper", "copper_ingot", "*exposed_*", "*weathered_*",
         "*oxidized_*", "copper_golem_statue", "glow_ink_sac", "armadillo_scute", "goat_horn", "rabbit_foot",
         "phantom_membrane", "netherrack", "basalt", "blackstone", "soul_sand", "soul_soil", "*_nylium", "*_fungus",
         "crimson_*", "warped_*", "nether_sprouts", "weeping_vines", "twisting_vines", "petrified_oak_slab"],
    20: ["iron_ore", "deepslate_iron_ore", "raw_iron", "iron_ingot", "gold_ore", "deepslate_gold_ore",
         "nether_gold_ore", "raw_gold", "gold_ingot", "gold_nugget", "lapis_ore", "deepslate_lapis_ore",
         "lapis_lazuli", "redstone_ore", "deepslate_redstone_ore", "redstone", "amethyst_shard", "amethyst_cluster",
         "*_amethyst_bud", "*_bucket", "slime_ball", "turtle_scute", "chainmail_*", "copper_horse_armor",
         "copper_nautilus_armor", "bell", "*_pottery_sherd", "filled_map", "gilded_blackstone", "shroomlight",
         "magma_cream", "player_head"],
    25: ["nether_quartz_ore", "quartz", "glowstone_dust", "prismarine_shard", "prismarine_crystals", "nether_wart",
         "potion", "splash_potion", "emerald", "emerald_ore", "deepslate_emerald_ore", "iron_horse_armor",
         "golden_horse_armor", "iron_nautilus_armor", "golden_nautilus_armor", "*_map", "experience_bottle",
         "chipped_anvil", "damaged_anvil", "enchanted_book", "saddle", "name_tag", "trial_key"],
    30: ["axolotl_bucket", "ender_pearl", "blaze_rod", "obsidian", "crying_obsidian", "*_froglight", "frogspawn",
         "torchflower*", "pitcher_*", "breeze_rod", "ominous_bottle", "sculk", "sculk_vein", "sculk_sensor",
         "*music_disc_*", "disc_fragment_5", "*_banner_pattern", "turtle_egg", "sniffer_egg", "end_stone",
         "tipped_arrow"],
    # Hard to reach, but there is a lot of it.
    35: ["chorus_*"],
    # Diamonds, and rare or dangerous finds.
    42: ["ghast_tear", "nautilus_shell", "*wet_sponge", "diamond_horse_armor", "diamond_nautilus_armor",
         "sculk_shrieker", "sculk_catalyst", "ominous_trial_key", "*_armor_trim_smithing_template", "skeleton_skull",
         "zombie_head", "creeper_head", "piglin_head", "chiseled_soulshale", "music_disc_pigstep"],
    50: ["diamond", "diamond_ore", "deepslate_diamond_ore"],
    58: ["wither_skeleton_skull", "echo_shard", "heart_of_the_sea", "totem_of_undying", "trident",
         "netherite_upgrade_smithing_template", "lingering_potion", "dragon_breath"],
    # The end of the game.
    72: ["ancient_debris", "netherite_scrap", "shulker_shell", "heavy_core", "enchanted_golden_apple", "wither_rose",
         "dragon_head"],
    80: ["elytra"],
    95: ["nether_star"],
    # Only one in a world, or only in creative mode.
    100: ["dragon_egg", "air", "barrier", "bedrock", "*command_block*", "debug_stick", "end_portal_frame", "jigsaw",
          "light", "knowledge_book", "spawner", "trial_spawner", "vault", "structure_*", "test_*", "*_spawn_egg",
          "budding_amethyst", "reinforced_deepslate"],
}
