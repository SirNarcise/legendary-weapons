package ru.saratori.legends;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/** Строка над хотбаром для легендарного предмета в руке. */
class Hud {

    private final LegendsPlugin plugin;
    private final Powers powers;
    private final Rifle rifle;

    Hud(LegendsPlugin plugin, Powers powers, Rifle rifle) {
        this.plugin = plugin;
        this.powers = powers;
        this.rifle = rifle;
    }

    void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            ItemStack item = player.getInventory().getItemInMainHand();
            Legend legend = plugin.legendOf(item);
            if (legend == null) continue;
            Component status = status(player, legend, item);
            if (status == null) continue;
            player.sendActionBar(Component.text(legend.title + "  |  ", NamedTextColor.GOLD).append(status));
        }
    }

    private Component status(Player player, Legend legend, ItemStack item) {
        UUID id = player.getUniqueId();
        return switch (legend) {
            case BANHAMMER -> info("Убийство: -2 жизни врагу, +2 вам");
            case SCYTHE -> powers.vampireLeft(id) > 0
                    ? info("Вампиризм активен: " + powers.vampireLeft(id) + " с")
                    : ability("ПКМ вампиризм", powers.cooldownLeft(id, "vampire"));
            case SCULK_SWORD -> info("Бонус +" + Math.min(plugin.getConfig().getInt("sculk-bonus-cap", 5), player.getLevel() / 10) + "  |  ")
                    .append(player.getLevel() < 1
                            ? Component.text("ПКМ: нужен 1 уровень", NamedTextColor.RED)
                            : ability("ПКМ усиление", powers.cooldownLeft(id, "sculk")));
            case RIFLE -> rifle.secondsLeft(id) > 0
                    ? Component.text("Перезарядка: " + rifle.secondsLeft(id) + " с", NamedTextColor.RED)
                    : Component.text("Готова к выстрелу", NamedTextColor.GREEN);
            case BATTLE_AXE -> ability("ПКМ удар о землю", powers.cooldownLeft(id, "slam"))
                    .append(info("  |  "))
                    .append(ability("Крит", powers.cooldownLeft(id, "stun")));
            case SACRIFICE_BLADE -> info("Навсегда +" + powers.kills(item)
                    + (powers.boostLeft(id) > 0 ? "  |  Жертва +3: " + powers.boostLeft(id) + " с" : ""));
            case SPEED_TRIDENT -> ability("ЛКМ рывок", powers.cooldownLeft(id, "dash"))
                    .append(info("  |  "))
                    .append(ability("ПКМ тяга", powers.cooldownLeft(id, "pull")));
            case MJOLNIR -> ability("ПКМ бросок", powers.cooldownLeft(id, "throw"));
            case BETRAY_KNIFE -> info("Комбо: " + powers.combo(id) + "  |  ")
                    .append(ability("ПКМ тень", powers.cooldownLeft(id, "shadow")));
            case GRAPPLE -> ability("ПКМ крюк", powers.cooldownLeft(id, "grapple"));
            case MIRROR_SHIELD -> ability("ПКМ зеркало", powers.cooldownLeft(id, "mirror"));
            case HUNTER_COMPASS -> ability("ПКМ охота", powers.cooldownLeft(id, "compass"));
            case HOURGLASS -> ability("ПКМ назад во времени", powers.cooldownLeft(id, "hourglass"));
            case SHADOW_BOW -> ability("Стрела обмена", powers.cooldownLeft(id, "swap"));
            case IMPOSTOR_MASK -> ability("ПКМ маска", powers.cooldownLeft(id, "mask"));
            default -> null;
        };
    }

    private Component info(String text) {
        return Component.text(text, NamedTextColor.WHITE);
    }

    private Component ability(String name, long left) {
        return left > 0
                ? Component.text(name + ": " + left + " с", NamedTextColor.RED)
                : Component.text(name + ": готово", NamedTextColor.GREEN);
    }
}
