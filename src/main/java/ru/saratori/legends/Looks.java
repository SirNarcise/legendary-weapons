package ru.saratori.legends;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** То, что видят другие игроки: невидимость ножа и броня маски. Настоящие вещи не меняются. */
class Looks {

    private static final EquipmentSlot[] ARMOR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final EquipmentSlot[] ALL = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
            EquipmentSlot.HAND, EquipmentSlot.OFF_HAND};

    private final Map<UUID, Long> vanished = new HashMap<>();
    private final Map<UUID, Map<EquipmentSlot, ItemStack>> costumes = new HashMap<>();

    void vanish(Player player, int ticks) {
        // Без частиц и значка: остаётся только пыль из-под ног при беге
        player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, ticks, 0, false, false, false));
        player.setArrowsInBody(0);
        vanished.put(player.getUniqueId(), System.currentTimeMillis() + ticks * 50L);
    }

    void wear(Player player, Player model) {
        Map<EquipmentSlot, ItemStack> costume = new HashMap<>();
        for (EquipmentSlot slot : ARMOR) costume.put(slot, model.getInventory().getItem(slot).clone());
        costumes.put(player.getUniqueId(), costume);
    }

    void takeOff(Player player) {
        if (costumes.remove(player.getUniqueId()) != null) restore(player);
    }

    /** Каждый тик: сервер сам присылает настоящие вещи, поэтому подменяем снова. */
    void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            Long until = vanished.get(id);
            if (until != null) {
                if (System.currentTimeMillis() >= until || player.isDead()) {
                    vanished.remove(id);
                    restore(player);
                } else {
                    for (EquipmentSlot slot : ALL) send(player, slot, ItemStack.empty());
                    continue;
                }
            }
            Map<EquipmentSlot, ItemStack> costume = costumes.get(id);
            if (costume != null) costume.forEach((slot, item) -> send(player, slot, item));
        }
    }

    private void restore(Player player) {
        for (EquipmentSlot slot : ALL) send(player, slot, player.getInventory().getItem(slot));
    }

    private void send(Player target, EquipmentSlot slot, ItemStack item) {
        for (Player viewer : target.getWorld().getPlayers()) {
            if (!viewer.equals(target) && viewer.canSee(target)) viewer.sendEquipmentChange(target, slot, item);
        }
    }
}
