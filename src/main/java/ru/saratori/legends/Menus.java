package ru.saratori.legends;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

class Menus implements Listener {

    private static class Menu implements InventoryHolder {
        final boolean list;
        Inventory inventory;
        boolean admin;

        Menu(boolean list) {
            this.list = list;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final int[] GRID = {10, 11, 12, 19, 20, 21, 28, 29, 30};

    private final LegendsPlugin plugin;

    Menus(LegendsPlugin plugin) {
        this.plugin = plugin;
    }

    void openList(Player player) {
        Menu menu = new Menu(true);
        menu.inventory = Bukkit.createInventory(menu, 54, Component.text("Крафты: зелёный свободен, красный создан"));
        for (Legend legend : Legend.values()) {
            // Ряд предметов, под ним ряд со статусом
            int slot = legend.ordinal() / 9 * 18 + legend.ordinal() % 9;
            menu.inventory.setItem(slot, plugin.create(legend));
            boolean crafted = plugin.isCrafted(legend);
            ItemStack status = new ItemStack(crafted ? Material.RED_STAINED_GLASS_PANE : Material.LIME_STAINED_GLASS_PANE);
            ItemMeta meta = status.getItemMeta();
            meta.displayName(Component.text(crafted ? "Уже создан: " + plugin.owner(legend) : "Можно создать"));
            status.setItemMeta(meta);
            menu.inventory.setItem(slot + 9, status);
        }
        player.openInventory(menu.inventory);
    }

    void openAdmin(Player player) {
        Menu menu = new Menu(false);
        menu.admin = true;
        menu.inventory = Bukkit.createInventory(menu, 27, Component.text("Выдача легендарных предметов"));
        for (Legend legend : Legend.values()) {
            menu.inventory.setItem(legend.ordinal(), plugin.create(legend));
        }
        player.openInventory(menu.inventory);
    }

    private void openRecipe(Player player, Legend legend) {
        Menu menu = new Menu(false);
        menu.inventory = Bukkit.createInventory(menu, 45, Component.text(legend.title));
        for (int i = 0; i < 9; i++) {
            Material material = legend.ingredients.get(legend.shape[i / 3].charAt(i % 3));
            if (material != null) menu.inventory.setItem(GRID[i], new ItemStack(material));
        }
        menu.inventory.setItem(24, plugin.create(legend));
        ItemStack back = new ItemStack(Material.ARROW);
        ItemMeta meta = back.getItemMeta();
        meta.displayName(Component.text("Назад"));
        back.setItemMeta(meta);
        menu.inventory.setItem(40, back);
        player.openInventory(menu.inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        int slot = event.getRawSlot();
        if (menu.admin) {
            // Выдача копии: data.yml не меняется, лимит крафта не тратится
            if (slot >= 0 && slot < Legend.values().length && player.hasPermission("legends.admin")) {
                player.getInventory().addItem(plugin.copy(Legend.values()[slot]))
                        .values().forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
            }
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            int index = slot >= 0 && slot < 54 && slot / 9 % 2 == 0 ? slot / 18 * 9 + slot % 9 : -1;
            if (menu.list && index >= 0 && index < Legend.values().length) {
                openRecipe(player, Legend.values()[index]);
            } else if (!menu.list && slot == 40) {
                openList(player);
            }
        });
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
    }
}
