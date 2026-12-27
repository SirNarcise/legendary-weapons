package ru.saratori.legends;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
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
import org.bukkit.inventory.meta.SkullMeta;

import java.util.List;
import java.util.UUID;

class LivesMenus implements Listener {

    private static final int PAGE = 45;

    private static class Menu implements InventoryHolder {
        final boolean admin;
        final int page;
        List<UUID> players;
        Inventory inventory;

        Menu(boolean admin, int page) {
            this.admin = admin;
            this.page = page;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final LivesManager plugin;
    private final LifeItems items;

    LivesMenus(LivesManager plugin, LifeItems items) {
        this.plugin = plugin;
        this.items = items;
    }

    void openAdmin(Player viewer, int page) {
        open(viewer, new Menu(true, page), "Жизни игроков", plugin.knownPlayers());
    }

    void openRevive(Player viewer, int page) {
        List<UUID> dead = plugin.knownPlayers().stream()
                .filter(id -> plugin.getLives(id) == 0).toList();
        if (dead.isEmpty()) {
            viewer.sendMessage(Component.text("Возрождать некого"));
            return;
        }
        open(viewer, new Menu(false, page), "Кого возродить?", dead);
    }

    private void open(Player viewer, Menu menu, String title, List<UUID> players) {
        menu.players = players;
        menu.inventory = Bukkit.createInventory(menu, 54, Component.text(title));
        int start = menu.page * PAGE;
        for (int i = 0; i < PAGE && start + i < players.size(); i++) {
            menu.inventory.setItem(i, head(players.get(start + i), menu.admin));
        }
        if (menu.page > 0) menu.inventory.setItem(45, button("Назад"));
        if (start + PAGE < players.size()) menu.inventory.setItem(53, button("Дальше"));
        viewer.openInventory(menu.inventory);
    }

    private Component text(String value) {
        return Component.text(value).decoration(TextDecoration.ITALIC, false);
    }

    private ItemStack head(UUID id, boolean admin) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(id));
        meta.displayName(text(plugin.playerName(id)));
        meta.lore(admin
                ? List.of(text("Жизней: " + plugin.getLives(id)),
                          text("ЛКМ: +1"), text("ПКМ: -1 (при 0 бан)"))
                : List.of(text("Нажмите, чтобы возродить")));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack button(String name) {
        ItemStack item = new ItemStack(Material.ARROW);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(text(name));
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        boolean left = event.isLeftClick();
        if (!left && !event.isRightClick()) return;
        int slot = event.getRawSlot();

        // Открывать и закрывать меню прямо внутри клика нельзя, поэтому на следующем тике
        Bukkit.getScheduler().runTask(plugin.host, () -> handle(player, menu, slot, left));
    }

    private void handle(Player player, Menu menu, int slot, boolean left) {
        // Меню уже закрыто или заменено другим кликом
        if (player.getOpenInventory().getTopInventory().getHolder() != menu) return;
        if (menu.admin && !player.hasPermission("lives.admin")) return;

        if (slot == 45 && menu.page > 0) {
            reopen(player, menu.admin, menu.page - 1);
            return;
        }
        if (slot == 53 && (menu.page + 1) * PAGE < menu.players.size()) {
            reopen(player, menu.admin, menu.page + 1);
            return;
        }
        int index = menu.page * PAGE + slot;
        if (slot < 0 || slot >= PAGE || index >= menu.players.size()) return;
        UUID target = menu.players.get(index);

        if (menu.admin) {
            plugin.setLives(target, plugin.getLives(target) + (left ? 1 : -1));
            reopen(player, true, menu.page);
            return;
        }
        player.closeInventory();
        if (plugin.getLives(target) != 0) {
            player.sendMessage(Component.text("Этого игрока уже возродили"));
        } else if (items.takeRevive(player)) {
            plugin.setLives(target, plugin.reviveLives());
            Bukkit.broadcast(Component.text(player.getName() + " возродил " + plugin.playerName(target)));
        }
    }

    private void reopen(Player player, boolean admin, int page) {
        if (admin) openAdmin(player, page);
        else openRevive(player, page);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
    }
}
