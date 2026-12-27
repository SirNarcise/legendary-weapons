package ru.saratori.legends;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

class LifeItems implements Listener {

    static final String LIFE = "life";
    static final String REVIVE = "revive";

    private final LivesManager plugin;
    private final NamespacedKey type;
    private final NamespacedKey lifeRecipe;
    private final NamespacedKey reviveRecipe;

    LifeItems(LivesManager plugin) {
        this.plugin = plugin;
        type = new NamespacedKey("lives", "item");
        lifeRecipe = new NamespacedKey("lives", "life");
        reviveRecipe = new NamespacedKey("lives", "revive");
    }

    private ItemStack create(Material material, String id, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name).decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("Нажмите правой кнопкой мыши")));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(type, PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        return item;
    }

    ItemStack lifeItem() {
        return create(Material.NETHER_STAR, LIFE, "Жизнь");
    }

    String typeOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(type, PersistentDataType.STRING);
    }

    void registerRecipes() {
        ShapedRecipe life = new ShapedRecipe(lifeRecipe, create(Material.NETHER_STAR, LIFE, "Жизнь"));
        life.shape("DND", "NHN", "DND");
        life.setIngredient('D', Material.DIAMOND_BLOCK);
        life.setIngredient('N', Material.NETHERITE_INGOT);
        life.setIngredient('H', Material.HEART_OF_THE_SEA);
        Bukkit.addRecipe(life);

        List<Material> discs = new ArrayList<>();
        for (Material material : Material.values()) {
            if (material.name().startsWith("MUSIC_DISC_")) discs.add(material);
        }
        ShapedRecipe revive = new ShapedRecipe(reviveRecipe,
                create(Material.RECOVERY_COMPASS, REVIVE, "Возрождение"));
        revive.shape("PPP", "PTP", "PBP");
        revive.setIngredient('P', new RecipeChoice.MaterialChoice(discs));
        revive.setIngredient('T', Material.TOTEM_OF_UNDYING);
        revive.setIngredient('B', Material.NETHERITE_BLOCK);
        Bukkit.addRecipe(revive);
    }

    void discover(Player player) {
        player.discoverRecipe(lifeRecipe);
        player.discoverRecipe(reviveRecipe);
    }

    // Наши предметы нельзя потратить в других крафтах
    @EventHandler
    public void onCraft(PrepareItemCraftEvent event) {
        for (ItemStack item : event.getInventory().getMatrix()) {
            if (typeOf(item) != null) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler
    public void onUse(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = event.getItem();
        String id = typeOf(item);
        if (id == null) return;
        event.setCancelled(true);
        Player player = event.getPlayer();

        if (id.equals(LIFE)) {
            if (plugin.getLives(player.getUniqueId()) >= plugin.maxLives()) {
                player.sendActionBar(Component.text("У вас уже максимум жизней"));
                return;
            }
            int lives = Math.min(plugin.maxLives(), plugin.getLives(player.getUniqueId()) + plugin.lifeItemLives());
            plugin.setLives(player.getUniqueId(), lives);
            item.setAmount(item.getAmount() - 1);
            player.sendMessage(Component.text("Вы получили жизнь. Ваши жизни: " + lives));
        } else if (id.equals(REVIVE)) {
            plugin.menus().openRevive(player, 0);
        }
    }

    /** Забирает один предмет возрождения из инвентаря. */
    boolean takeRevive(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (REVIVE.equals(typeOf(item))) {
                item.setAmount(item.getAmount() - 1);
                return true;
            }
        }
        return false;
    }
}
