package ru.saratori.legends;

import org.bukkit.Material;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.bukkit.Material.*;

enum Legend {
    BANHAMMER(MACE, "Булава бана", "Убийство: жертва теряет 2 жизни, вы получаете 1", 8, 0.6,
            "NHN/SCS/DBD", Map.of('N', NETHERITE_BLOCK, 'H', HEAVY_CORE, 'S', WITHER_SKELETON_SKULL, 'C', NETHER_STAR, 'B', BREEZE_ROD, 'D', DIAMOND_BLOCK)),
    SCYTHE(NETHERITE_HOE, "Коса смерти", "ПКМ: вампиризм 30% на 10 с (перезарядка 45 с)", 8, 1.2,
            "SSG/NCT/EBN", Map.of('S', WITHER_SKELETON_SKULL, 'G', GHAST_TEAR, 'N', NETHERITE_INGOT, 'C', NETHER_STAR, 'T', TOTEM_OF_UNDYING, 'E', ECHO_SHARD, 'B', BONE_BLOCK)),
    SCULK_SWORD(NETHERITE_SWORD, "Скалковый меч", "+1 урона за 10 уровней (до +5)", 7, 1.6,
            "KEK/CNC/ERE", Map.of('K', SCULK_CATALYST, 'E', ECHO_SHARD, 'C', SCULK_SHRIEKER, 'N', NETHER_STAR, 'R', NETHERITE_BLOCK)),
    RIFLE(SPYGLASS, "Винтовка", "Чем дальше цель, тем больше урон", 0, 0,
            "IDI/NSC/N R", Map.of('I', IRON_BLOCK, 'D', DIAMOND_BLOCK, 'N', NETHERITE_INGOT, 'S', SPYGLASS, 'C', CROSSBOW, 'R', BREEZE_ROD)),
    BATTLE_AXE(NETHERITE_AXE, "Боевой топор", "Крит оглушает на 1,5 с (перезарядка 25 с)", 10, 1.0,
            "NAN/NBN/OBO", Map.of('N', NETHERITE_INGOT, 'A', ANVIL, 'B', BREEZE_ROD, 'O', CRYING_OBSIDIAN)),
    SACRIFICE_BLADE(NETHERITE_SWORD, "Клинок жертвоприношения", "Мобы: +3 на 15 с. Игроки: +1 навсегда (до +4)", 7, 1.6,
            "GWG/GNG/SBS", Map.of('G', GHAST_TEAR, 'W', WITHER_ROSE, 'N', NETHERITE_SWORD, 'S', SOUL_LANTERN, 'B', NETHER_STAR)),
    SPEED_TRIDENT(TRIDENT, "Трезубец скорости", "ЛКМ: рывок. ПКМ: тяга без воды", 9, 1.1,
            "PHP/NTN/PCP", Map.of('P', PRISMARINE_CRYSTALS, 'H', HEART_OF_THE_SEA, 'N', NETHERITE_INGOT, 'T', TRIDENT, 'C', CONDUIT)),
    HASTE_CROWN(NETHERITE_HELMET, "Корона спешки", "Спешка II, защита IV", 0, 0,
            "GCG/EHE/GNG", Map.of('G', GOLD_BLOCK, 'C', BEACON, 'E', EMERALD_BLOCK, 'H', NETHERITE_HELMET, 'N', NETHERITE_INGOT)),
    ANCIENT_PLATE(NETHERITE_CHESTPLATE, "Древний нагрудник", "+4 сердца, восстановление здоровья, защита IV", 0, 0,
            "GSG/ACA/DND", Map.of('G', ENCHANTED_GOLDEN_APPLE, 'S', NETHER_STAR, 'A', ANCIENT_DEBRIS, 'C', NETHERITE_CHESTPLATE, 'D', DIAMOND_BLOCK, 'N', NETHERITE_BLOCK)),
    TRICK_LEGS(NETHERITE_LEGGINGS, "Штаны с подвохом", "Присядьте в прыжке: второй прыжок. Защита IV", 0, 0,
            "WNW/BLB/SNS", Map.of('W', WIND_CHARGE, 'N', NETHERITE_INGOT, 'B', BREEZE_ROD, 'L', NETHERITE_LEGGINGS, 'S', SLIME_BLOCK)),
    HERMES_BOOTS(NETHERITE_BOOTS, "Сапоги Гермеса", "Нет урона от падения, все чары", 0, 0,
            "FEF/NBN/R R", Map.of('F', FEATHER, 'E', ELYTRA, 'N', NETHERITE_INGOT, 'B', NETHERITE_BOOTS, 'R', RABBIT_FOOT)),
    MJOLNIR(MACE, "Мьёльнир", "Гром и молния", 7, 0.9,
            "NLN/TSH/ B ", Map.of('N', NETHERITE_BLOCK, 'L', LIGHTNING_ROD, 'T', TOTEM_OF_UNDYING, 'S', NETHER_STAR, 'H', HEAVY_CORE, 'B', BREEZE_ROD)),
    GRAPPLE(BREEZE_ROD, "Крюк-кошка", "Притягивает вас или врага", 0, 0,
            "TIT/ CB/C  ", Map.of('T', TRIPWIRE_HOOK, 'I', IRON_BLOCK, 'C', IRON_CHAIN, 'B', BREEZE_ROD)),
    MIRROR_SHIELD(SHIELD, "Щит-зеркало", "Отражает стрелы и часть урона", 0, 0,
            "AGA/ASA/ N ", Map.of('A', AMETHYST_BLOCK, 'G', GLASS, 'S', SHIELD, 'N', NETHERITE_INGOT)),
    HUNTER_COMPASS(COMPASS, "Компас охотника", "Ищет владельцев легендарок", 0, 0,
            "ENE/NCN/ENE", Map.of('E', ENDER_EYE, 'N', NETHERITE_INGOT, 'C', COMPASS)),
    HOURGLASS(CLOCK, "Песочные часы", "Возвращают на 5 секунд назад", 0, 0,
            "GGG/SCS/GGG", Map.of('G', GOLD_BLOCK, 'S', NETHER_STAR, 'C', CLOCK)),
    SHADOW_BOW(BOW, "Теневой лук", "Меняет вас местами с целью", 0, 0,
            "EPS/EBS/EPS", Map.of('E', ENDER_PEARL, 'P', CRYING_OBSIDIAN, 'S', STRING, 'B', BOW)),
    IMPOSTOR_MASK(PAPER, "Маска самозванца", "Чужой облик на минуту", 0, 0,
            "PWP/WHW/PEP", Map.of('P', PHANTOM_MEMBRANE, 'W', WITHER_ROSE, 'H', ZOMBIE_HEAD, 'E', ECHO_SHARD)),
    BETRAY_KNIFE(NETHERITE_SWORD, "Нож предательства", "Каждый удар в комбо +1 урона", 4, 2.4,
            " F /SNS/ T ", Map.of('F', FERMENTED_SPIDER_EYE, 'S', SPIDER_EYE, 'N', NETHERITE_SWORD, 'T', TOTEM_OF_UNDYING));

    final Material material;
    final String title;
    final String description;
    final double damage;
    final double speed;
    final String[] shape;
    final Map<Character, Material> ingredients;

    Legend(Material material, String title, String description, double damage, double speed,
           String shape, Map<Character, Material> ingredients) {
        this.material = material;
        this.title = title;
        this.description = description;
        this.damage = damage;
        this.speed = speed;
        this.shape = shape.split("/");
        this.ingredients = ingredients;
    }

    /** Карточка предмета: клавиши, перезарядка и условия. */
    List<String> card() {
        return switch (this) {
            case BANHAMMER -> List.of("Убийство: жертва теряет 2 жизни,", "убийца получает 1");
            case SCYTHE -> List.of("ПКМ: вампиризм на 10 с", "Лечит 30% нанесённого урона", "Перезарядка: 45 с");
            case SCULK_SWORD -> List.of("Пассивно: +1 урона за 10 уровней (до +5)", "ПКМ: усиление и взрыв на 8 с", "Цена: 1 уровень. Перезарядка: 45 с");
            case RIFLE -> List.of("Держать и отпустить ПКМ: выстрел с прицелом", "ЛКМ: выстрел без прицела", "Перезарядка: 3 с, тратит 1 стрелу", "Урон: 12-30, в голову x1.5", "Пробивает щиты и половину брони");
            case BATTLE_AXE -> List.of("Крит: оглушение на 1,5 с", "Шанс: 100% при крите", "Перезарядка: 25 с", "ПКМ: удар о землю, 6 урона. Перезарядка: 30 с");
            case SACRIFICE_BLADE -> List.of("Убийство моба: +3 урона на 15 с", "Убийство игрока: +1 урона навсегда, без предела");
            case SPEED_TRIDENT -> List.of("ЛКМ: рывок. Перезарядка: 6 с", "ПКМ: тяга без воды. Перезарядка: 8 с");
            case GRAPPLE -> List.of("ПКМ: притянуться к блоку или притянуть врага", "Перезарядка: 8 с", "Пассивно: вдвое меньше урона от падения");
            case MIRROR_SHIELD -> List.of("ПКМ: 3 с отражает стрелы и половину урона", "Перезарядка: 40 с");
            case HUNTER_COMPASS -> List.of("ПКМ: ближайший владелец легендарки", "Цель получает предупреждение. Перезарядка: 30 с");
            case HOURGLASS -> List.of("ПКМ: назад на 5 с вместе со здоровьем", "Перезарядка: 90 с");
            case SHADOW_BOW -> List.of("Попадание меняет вас местами с целью, урон 4", "Перезарядка 15 с только после попадания", "Пассивно: скорость I в руке");
            case IMPOSTOR_MASK -> List.of("ПКМ: облик случайного игрока на 60 с", "Спадает при уроне. Перезарядка: 120 с");
            case HASTE_CROWN -> List.of("Надета: спешка II", "Защита IV");
            case ANCIENT_PLATE -> List.of("Надет: +4 сердца и лечение", "Защита IV");
            case TRICK_LEGS -> List.of("Shift в прыжке: второй прыжок", "Защита IV");
            case HERMES_BOOTS -> List.of("Надеты: скорость III, нет урона от падения", "Почти все чары на ботинки");
            case MJOLNIR -> List.of("ПКМ: бросок с молнией, 11 урона. Перезарядка: 12 с", "В дождь: каждый удар вызывает молнию");
            case BETRAY_KNIFE -> List.of("Каждый удар в комбо: +1 урона", "Сброс: промах или пауза дольше 1 с", "ПКМ: невидимость на 4 с. Перезарядка: 30 с");
        };
    }

    String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
