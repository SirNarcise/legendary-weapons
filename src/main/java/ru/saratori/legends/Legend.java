package ru.saratori.legends;

import org.bukkit.Material;

import java.util.Map;

import static org.bukkit.Material.*;

enum Legend {
    BANHAMMER(MACE, "Banhammer", "Убийство им отнимает сразу 2 жизни",
            r("NHN", "SCS", "NBN"), Map.of('N', NETHERITE_BLOCK, 'H', HEAVY_CORE, 'S', WITHER_SKELETON_SKULL, 'C', NETHER_STAR, 'B', BREEZE_ROD)),
    SCYTHE(NETHERITE_HOE, "Коса смерти", "ПКМ: вампиризм на 10 секунд (перезарядка 60 с)",
            r("SSG", "NCT", "EBN"), Map.of('S', WITHER_SKELETON_SKULL, 'G', GHAST_TEAR, 'N', NETHERITE_INGOT, 'C', NETHER_STAR, 'T', TOTEM_OF_UNDYING, 'E', ECHO_SHARD, 'B', BONE_BLOCK)),
    THUNDER_AXE(NETHERITE_AXE, "Топор грома", "Удар с шансом 20% вызывает молнию",
            r("LNL", "CBN", "LBL"), Map.of('L', LIGHTNING_ROD, 'N', NETHERITE_INGOT, 'C', CREEPER_HEAD, 'B', BREEZE_ROD)),
    FROST_BLADE(DIAMOND_SWORD, "Ледяной клинок", "Замедляет врага на 3 секунды",
            r("BNB", "BHB", "DRD"), Map.of('B', BLUE_ICE, 'N', NETHERITE_INGOT, 'H', HEART_OF_THE_SEA, 'D', DIAMOND_BLOCK, 'R', BREEZE_ROD)),
    POSEIDON(TRIDENT, "Трезубец Посейдона", "Бросок вызывает молнию в месте попадания",
            r("PHP", "NTN", "PCP"), Map.of('P', PRISMARINE_CRYSTALS, 'H', HEART_OF_THE_SEA, 'N', NETHERITE_INGOT, 'T', TRIDENT, 'C', CONDUIT)),
    HUNTER_BOW(BOW, "Лук охотника", "Стрелы отравляют и подсвечивают цель",
            r("ESF", "EBS", "ESF"), Map.of('E', ENDER_EYE, 'S', SPECTRAL_ARROW, 'F', FERMENTED_SPIDER_EYE, 'B', BOW)),
    WIND_STAFF(BLAZE_ROD, "Посох ветра", "ПКМ: рывок вперёд (перезарядка 15 с)",
            r("WBW", "PRP", "WBW"), Map.of('W', WIND_CHARGE, 'B', BREEZE_ROD, 'P', PHANTOM_MEMBRANE, 'R', NETHERITE_INGOT)),
    ANCIENT_HEART(ECHO_SHARD, "Сердце древних", "ПКМ: регенерация и поглощение (перезарядка 90 с)",
            r("EGE", "THT", "EGE"), Map.of('E', ECHO_SHARD, 'G', ENCHANTED_GOLDEN_APPLE, 'T', TOTEM_OF_UNDYING, 'H', HEART_OF_THE_SEA)),
    CROWN(NETHERITE_HELMET, "Корона ночи", "Ночное зрение",
            r("GCG", "EHE", "GNG"), Map.of('G', GOLD_BLOCK, 'C', GOLDEN_CARROT, 'E', ENDER_EYE, 'H', NETHERITE_HELMET, 'N', NETHER_STAR)),
    TITAN_PLATE(NETHERITE_CHESTPLATE, "Нагрудник титана", "+10 сердец здоровья",
            r("GSG", "NCN", "DND"), Map.of('G', ENCHANTED_GOLDEN_APPLE, 'S', NETHER_STAR, 'N', NETHERITE_BLOCK, 'C', NETHERITE_CHESTPLATE, 'D', DIAMOND_BLOCK)),
    SWIFT_LEGS(NETHERITE_LEGGINGS, "Поножи вихря", "Скорость II",
            r("SNS", "BLB", "SNS"), Map.of('S', SUGAR, 'N', NETHERITE_INGOT, 'B', BREEZE_ROD, 'L', NETHERITE_LEGGINGS)),
    HERMES_BOOTS(NETHERITE_BOOTS, "Сапоги Гермеса", "Высокий прыжок и нет урона от падения",
            r("FEF", "NBN", "R R"), Map.of('F', FEATHER, 'E', ELYTRA, 'N', NETHERITE_INGOT, 'B', NETHERITE_BOOTS, 'R', RABBIT_FOOT));

    final Material material;
    final String title;
    final String description;
    final String[] shape;
    final Map<Character, Material> ingredients;

    Legend(Material material, String title, String description, String[] shape, Map<Character, Material> ingredients) {
        this.material = material;
        this.title = title;
        this.description = description;
        this.shape = shape;
        this.ingredients = ingredients;
    }

    String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    private static String[] r(String a, String b, String c) {
        return new String[]{a, b, c};
    }
}
