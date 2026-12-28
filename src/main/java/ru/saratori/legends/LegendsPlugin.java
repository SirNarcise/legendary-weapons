package ru.saratori.legends;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;
import org.bukkit.advancement.Advancement;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.inventory.meta.components.UseCooldownComponent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.List;

public class LegendsPlugin extends JavaPlugin implements Listener {

    private NamespacedKey itemKey;
    private File dataFile;
    private YamlConfiguration data;
    private Menus menus;
    private YamlConfiguration stats;
    private LivesManager lives;
    private Extras extras;
    private Looks looks;
    private NamespacedKey copyKey;

    @Override
    public void onEnable() {
        getDataFolder().mkdirs();
        saveDefaultConfig();
        loadStats();
        org.bukkit.plugin.Plugin old = getServer().getPluginManager().getPlugin("Lives");
        if (old != null) {
            getLogger().warning("Найден старый Lives.jar: он отключён. Удалите этот файл из plugins");
            getServer().getPluginManager().disablePlugin(old);
            Bukkit.removeRecipe(new NamespacedKey("lives", "life"));
            Bukkit.removeRecipe(new NamespacedKey("lives", "revive"));
        }
        copyKey = new NamespacedKey(this, "copy");
        dataFile = new File(getDataFolder(), "data.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
        itemKey = new NamespacedKey(this, "legend");

        for (Legend legend : Legend.values()) {
            try {
                NamespacedKey key = new NamespacedKey(this, legend.id());
                ShapedRecipe recipe = new ShapedRecipe(key, create(legend));
                recipe.shape(legend.shape);
                legend.ingredients.forEach(recipe::setIngredient);
                Bukkit.removeRecipe(key);
                Bukkit.addRecipe(recipe);
            } catch (RuntimeException e) {
                getLogger().log(java.util.logging.Level.SEVERE, "Рецепт не добавлен: " + legend.id(), e);
            }
        }
        try {
            loadAdvancements();
        } catch (RuntimeException e) {
            getLogger().log(java.util.logging.Level.SEVERE, "Достижения не загружены", e);
        }

        menus = new Menus(this);
        Effects effects = new Effects(this);
        Powers powers = new Powers(this, effects);
        getServer().getPluginManager().registerEvents(effects, this);
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(menus, this);
        getServer().getPluginManager().registerEvents(powers, this);
        getServer().getScheduler().runTaskTimer(this, powers::tick, 20L, 2L);
        lives = new LivesManager(this);
        looks = new Looks();
        getServer().getScheduler().runTaskTimer(this, looks::tick, 1L, 1L);
        extras = new Extras(this, powers);
        getServer().getPluginManager().registerEvents(extras, this);
        getServer().getScheduler().runTaskTimer(this, extras::second, 20L, 20L);
        getServer().getScheduler().runTaskTimer(this, lives::showTick, 40L, 20L);
        getServer().getPluginManager().registerEvents(new Mjolnir(this, powers), this);
        Rifle rifle = new Rifle(this);
        getServer().getPluginManager().registerEvents(rifle, this);
        getServer().getScheduler().runTaskTimer(this, rifle::tick, 20L, 2L);
        Hud hud = new Hud(this, powers, rifle);
        getServer().getScheduler().runTaskTimer(this, hud::tick, 20L, 5L);
        getLogger().info("Legends 2.4: все способности включены");
    }

    private void loadStats() {
        File file = new File(getDataFolder(), "stats.yml");
        if (!file.exists()) saveResource("stats.yml", false);
        stats = YamlConfiguration.loadConfiguration(file);
    }

    double stat(String path, double fallback) {
        return stats.getDouble(path, fallback);
    }

    /** /leg reload: перечитать файлы и обновить предметы у игроков в сети. */
    private void reload() {
        reloadConfig();
        lives.loadRules();
        lives.applyRecipeRules();
        loadStats();
        for (Player player : Bukkit.getOnlinePlayers()) {
            for (ItemStack item : player.getInventory().getContents()) {
                Legend legend = legendOf(item);
                if (legend == null) continue;
                ItemMeta meta = item.getItemMeta();
                style(meta, legend);
                item.setItemMeta(meta);
            }
        }
    }

    Looks looks() {
        return looks;
    }

    LivesManager lives() {
        return lives;
    }

    boolean disguised(java.util.UUID id) {
        return extras != null && extras.disguised(id);
    }

    @Override
    public void onDisable() {
        if (extras != null) {
            for (Player player : Bukkit.getOnlinePlayers()) extras.reveal(player);
        }
    }

    /** Копия из админ-меню: её потеря не открывает крафт заново. */
    ItemStack copy(Legend legend) {
        ItemStack item = create(legend);
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(copyKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    void lost(ItemStack item) {
        Legend legend = legendOf(item);
        if (legend == null || !isCrafted(legend)
                || item.getItemMeta().getPersistentDataContainer().has(copyKey)) return;
        data.set(legend.id(), null);
        save();
        Bukkit.broadcast(Component.text(legend.title + " утерян: его снова можно скрафтить", NamedTextColor.GOLD));
    }

    ItemStack create(Legend legend) {
        ItemStack item = new ItemStack(legend.material);
        ItemMeta meta = item.getItemMeta();
        style(meta, legend);
        item.setItemMeta(meta);
        return item;
    }

    private void style(ItemMeta meta, Legend legend) {
        meta.displayName(Component.text(legend.title, NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(legend.card().stream()
                .map(line -> (Component) Component.text(line, NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false))
                .toList());
        UseCooldownComponent cooldown = meta.getUseCooldown();
        cooldown.setCooldownSeconds(0.05f);
        cooldown.setCooldownGroup(new NamespacedKey(this, legend.id()));
        meta.setUseCooldown(cooldown);
        meta.setUnbreakable(true);
        meta.setEnchantmentGlintOverride(false);
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, legend.id());
        stats(meta, legend);
        meta.setItemModel(new NamespacedKey(this, legend.id()));

        EquipmentSlot slot = switch (legend) {
            case HASTE_CROWN -> EquipmentSlot.HEAD;
            case ANCIENT_PLATE -> EquipmentSlot.CHEST;
            case TRICK_LEGS -> EquipmentSlot.LEGS;
            case HERMES_BOOTS -> EquipmentSlot.FEET;
            default -> null;
        };
        if (slot != null) {
            EquippableComponent equippable = meta.getEquippable();
            equippable.setSlot(slot);
            equippable.setModel(new NamespacedKey(this, legend.id()));
            meta.setEquippable(equippable);
        }
    }

    private void stats(ItemMeta meta, Legend legend) {
        boolean armor = switch (legend) {
            case HASTE_CROWN, ANCIENT_PLATE, TRICK_LEGS, HERMES_BOOTS -> true;
            default -> false;
        };
        // Броне атрибуты атаки не задаём: это убрало бы её защиту
        if (!armor) {
            double damage = stat("items." + legend.id() + ".damage", legend.damage > 0 ? legend.damage : 1);
            double speed = stat("items." + legend.id() + ".speed", legend.speed > 0 ? legend.speed : 4);
            meta.removeAttributeModifier(Attribute.ATTACK_DAMAGE);
            meta.removeAttributeModifier(Attribute.ATTACK_SPEED);
            // Базовые значения игрока: урон 1, скорость атаки 4
            modifier(meta, Attribute.ATTACK_DAMAGE, "damage", damage - 1);
            modifier(meta, Attribute.ATTACK_SPEED, "speed", speed - 4);
        }
        // Снимаем запрет ломать блоки, оставшийся от прошлой версии мьёльнира
        if (legend == Legend.MJOLNIR) meta.removeAttributeModifier(Attribute.BLOCK_BREAK_SPEED);
        switch (legend) {
            case HASTE_CROWN, ANCIENT_PLATE, TRICK_LEGS -> meta.addEnchant(Enchantment.PROTECTION, 4, true);
            case HERMES_BOOTS -> {
                meta.addEnchant(Enchantment.PROTECTION, 4, true);
                meta.addEnchant(Enchantment.BLAST_PROTECTION, 4, true);
                meta.addEnchant(Enchantment.FIRE_PROTECTION, 4, true);
                meta.removeEnchant(Enchantment.PROJECTILE_PROTECTION);
                meta.addEnchant(Enchantment.FEATHER_FALLING, 4, true);
                meta.addEnchant(Enchantment.DEPTH_STRIDER, 3, true);
                meta.addEnchant(Enchantment.SOUL_SPEED, 3, true);
                meta.addEnchant(Enchantment.THORNS, 3, true);
                meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                meta.addEnchant(Enchantment.MENDING, 1, true);
            }
            default -> { }
        }
    }

    private void modifier(ItemMeta meta, Attribute attribute, String name, double amount) {
        meta.addAttributeModifier(attribute, new AttributeModifier(new NamespacedKey(this, name), amount,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
    }

    // Обновляет вид предметов, скрафченных до появления текстур
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        for (ItemStack item : event.getPlayer().getInventory().getContents()) {
            Legend legend = legendOf(item);
            if (legend == null) continue;
            ItemMeta meta = item.getItemMeta();
            style(meta, legend);
            item.setItemMeta(meta);
        }
    }

    Legend legendOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        String id = item.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING);
        return find(id);
    }

    private Legend find(String id) {
        for (Legend legend : Legend.values()) {
            if (legend.id().equals(id)) return legend;
        }
        return null;
    }

    private Legend ofRecipe(Recipe recipe) {
        if (!(recipe instanceof Keyed keyed)) return null;
        if (!keyed.getKey().getNamespace().equals(itemKey.getNamespace())) return null;
        return find(keyed.getKey().getKey());
    }

    String owner(Legend legend) {
        return data.getString(legend.id() + ".name", "?");
    }

    boolean isCrafted(Legend legend) {
        return data.contains(legend.id());
    }

    private void save() {
        try {
            data.save(dataFile);
        } catch (IOException e) {
            getLogger().severe("Не удалось сохранить data.yml: " + e.getMessage());
        }
    }

    @EventHandler
    public void onPrepare(PrepareItemCraftEvent event) {
        for (ItemStack item : event.getInventory().getMatrix()) {
            if (legendOf(item) != null) {
                event.getInventory().setResult(null);
                return;
            }
        }
        Legend legend = ofRecipe(event.getRecipe());
        if (legend != null && isCrafted(legend)) event.getInventory().setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        Legend legend = ofRecipe(event.getRecipe());
        if (legend == null) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;

        ClickType click = event.getClick();
        boolean simple = (click == ClickType.LEFT || click == ClickType.RIGHT)
                && player.getItemOnCursor().getType().isAir();
        if (isCrafted(legend) || !simple) {
            event.setCancelled(true);
            player.sendMessage(Component.text(isCrafted(legend)
                    ? "Этот предмет уже скрафтили"
                    : "Заберите предмет обычным кликом с пустым курсором"));
            return;
        }

        data.set(legend.id() + ".uuid", player.getUniqueId().toString());
        data.set(legend.id() + ".name", player.getName());
        save();
        Bukkit.broadcast(Component.text(player.getName() + " создал легендарный предмет: " + legend.title
                + " (" + player.getWorld().getName() + " " + player.getLocation().getBlockX() + " "
                + player.getLocation().getBlockY() + " " + player.getLocation().getBlockZ() + ")",
                NamedTextColor.GOLD));
        award(player, "root");
        award(player, legend.id());
    }

    // Автокрафтер не может создавать легендарные предметы
    @EventHandler
    public void onCrafter(CrafterCraftEvent event) {
        if (ofRecipe(event.getRecipe()) != null) event.setCancelled(true);
    }

    @SuppressWarnings("deprecation")
    private void loadAdvancements() {
        load("root", "nether_star", "Легенды", "Создайте легендарный предмет", null);
        for (Legend legend : Legend.values()) {
            load(legend.id(), legend.material.getKey().getKey(), legend.title, legend.description, "root");
        }
    }

    @SuppressWarnings("deprecation")
    private void load(String id, String icon, String title, String description, String parent) {
        NamespacedKey key = new NamespacedKey(this, id);
        if (Bukkit.getAdvancement(key) != null) return;
        String link = parent == null
                ? "\"background\":\"minecraft:gui/advancements/backgrounds/stone\","
                : "";
        String head = parent == null ? "" : "\"parent\":\"legends:" + parent + "\",";
        String json = "{" + head + "\"display\":{" + link
                + "\"icon\":{\"id\":\"minecraft:" + icon + "\"},"
                + "\"title\":\"" + title + "\",\"description\":\"" + description + "\","
                + "\"frame\":\"challenge\",\"announce_to_chat\":false},"
                + "\"criteria\":{\"crafted\":{\"trigger\":\"minecraft:impossible\"}}}";
        Bukkit.getUnsafe().loadAdvancement(key, json);
    }

    private void award(Player player, String id) {
        Advancement advancement = Bukkit.getAdvancement(new NamespacedKey(this, id));
        if (advancement != null) player.getAdvancementProgress(advancement).awardCriteria("crafted");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("lives")) return lives.command(sender, args);
        if ((args.length == 0 || args.length == 1 && args[0].equalsIgnoreCase("craft"))
                && sender instanceof Player player) {
            menus.openList(player);
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("list")) {
            for (Legend legend : Legend.values()) {
                String owner = data.getString(legend.id() + ".name", "ещё не создан");
                sender.sendMessage(Component.text(legend.title + " (" + legend.id() + "): " + owner));
            }
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("admin") && sender instanceof Player player) {
            if (!player.hasPermission("legends.admin")) {
                player.sendMessage(Component.text("Недостаточно прав"));
            } else {
                menus.openAdmin(player);
            }
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("legends.admin")) {
                sender.sendMessage(Component.text("Недостаточно прав"));
            } else {
                reload();
                sender.sendMessage(Component.text("Настройки перезагружены"));
            }
            return true;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("reset")) {
            if (!sender.hasPermission("legends.admin")) {
                sender.sendMessage(Component.text("Недостаточно прав"));
                return true;
            }
            Legend legend = find(args[1]);
            if (legend == null) return false;
            data.set(legend.id(), null);
            save();
            sender.sendMessage(Component.text(legend.title + " снова можно скрафтить"));
            return true;
        }
        return false;
    }
}
