package ru.saratori.legends;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Винтовка: ПКМ включает и выключает прицел, ЛКМ стреляет. */
class Rifle implements Listener {

    private static final long RELOAD_MS = 3000;
    // Арбалет стреляет со скоростью 3.15
    private static final double SPEED = 4.5;

    private final LegendsPlugin plugin;
    private final NamespacedKey originKey;
    private final Set<UUID> scoped = new HashSet<>();
    private final Map<UUID, Long> loadedAt = new HashMap<>();
    private final Map<UUID, Long> lastRightClick = new HashMap<>();

    Rifle(LegendsPlugin plugin) {
        this.plugin = plugin;
        originKey = new NamespacedKey(plugin, "origin");
    }

    private boolean holds(Player player) {
        return plugin.legendOf(player.getInventory().getItemInMainHand()) == Legend.RIFLE;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (plugin.legendOf(event.getItem()) != Legend.RIFLE || !holds(event.getPlayer())) return;
        Player player = event.getPlayer();
        Action action = event.getAction();
        if (action == Action.PHYSICAL) return;
        event.setCancelled(true);

        if (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK) {
            shoot(player);
            return;
        }
        // Пока ПКМ зажата, клики повторяются: прицел переключается один раз
        long now = System.currentTimeMillis();
        long previous = lastRightClick.getOrDefault(player.getUniqueId(), 0L);
        lastRightClick.put(player.getUniqueId(), now);
        if (now - previous < 300) return;
        if (scoped.add(player.getUniqueId())) {
            player.playSound(player.getLocation(), Sound.ITEM_SPYGLASS_USE, 1f, 1f);
        } else {
            unscope(player);
        }
    }

    // ЛКМ прямо по существу: вместо удара делаем выстрел
    @EventHandler
    public void onAttack(PrePlayerAttackEntityEvent event) {
        if (!holds(event.getPlayer())) return;
        event.setCancelled(true);
        shoot(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (scoped.contains(event.getPlayer().getUniqueId())) unscope(event.getPlayer());
    }

    /** Вызывается каждые 2 тика. */
    void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!scoped.contains(player.getUniqueId())) continue;
            if (!holds(player) || player.isDead()) {
                unscope(player);
                continue;
            }
            // Сильное замедление сужает обзор на клиенте и даёт приближение
            player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20, 6, false, false, false));
        }
    }

    private void unscope(Player player) {
        scoped.remove(player.getUniqueId());
        player.removePotionEffect(PotionEffectType.SLOWNESS);
        player.playSound(player.getLocation(), Sound.ITEM_SPYGLASS_STOP_USING, 1f, 1f);
    }

    private void shoot(Player player) {
        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();
        long ready = loadedAt.getOrDefault(id, 0L);
        if (now < ready) {
            player.sendActionBar(Component.text("Перезарядка..."));
            return;
        }
        if (player.getGameMode() != GameMode.CREATIVE) {
            if (!player.getInventory().containsAtLeast(new ItemStack(Material.ARROW), 1)) {
                player.sendActionBar(Component.text("Нужны стрелы"));
                return;
            }
            player.getInventory().removeItem(new ItemStack(Material.ARROW));
        }
        loadedAt.put(id, now + RELOAD_MS);

        Arrow arrow = player.launchProjectile(Arrow.class,
                player.getEyeLocation().getDirection().multiply(SPEED));
        arrow.setCritical(true);
        arrow.setPickupStatus(player.getGameMode() == GameMode.CREATIVE
                ? AbstractArrow.PickupStatus.CREATIVE_ONLY : AbstractArrow.PickupStatus.ALLOWED);
        Location from = player.getEyeLocation();
        arrow.getPersistentDataContainer().set(originKey, PersistentDataType.STRING,
                from.getX() + ";" + from.getY() + ";" + from.getZ());
        slowFall(arrow);
        player.getWorld().playSound(from, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.8f);
        reload(player);
    }

    // Каждый тик возвращаем половину гравитации стрелы (она равна 0.05)
    private void slowFall(Arrow arrow) {
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!arrow.isValid() || arrow.isInBlock() || arrow.isInWater()) {
                    cancel();
                    return;
                }
                arrow.setVelocity(arrow.getVelocity().add(new Vector(0, 0.025, 0)));
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    // Урон зависит от расстояния: 16 в упор, 40 со 120 блоков
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Arrow arrow)) return;
        String origin = arrow.getPersistentDataContainer().get(originKey, PersistentDataType.STRING);
        if (origin == null) return;
        String[] parts = origin.split(";");
        Vector start = new Vector(Double.parseDouble(parts[0]),
                Double.parseDouble(parts[1]), Double.parseDouble(parts[2]));
        double distance = event.getEntity().getLocation().toVector().distance(start);
        event.setDamage(16 + Math.min(120, distance) * 0.2);
    }

    private void reload(Player player) {
        frame(player, "rifle_reload_0", 5);
        frame(player, "rifle_reload_1", 20);
        frame(player, "rifle_reload_2", 40);
        frame(player, "rifle", 60);
    }

    private void frame(Player player, String model, long delay) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (ItemStack item : player.getInventory().getContents()) {
                if (plugin.legendOf(item) != Legend.RIFLE) continue;
                ItemMeta meta = item.getItemMeta();
                meta.setItemModel(new NamespacedKey(plugin, model));
                item.setItemMeta(meta);
            }
            if (model.equals("rifle")) {
                player.playSound(player.getLocation(), Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 0.8f, 1.7f);
            }
        }, delay);
    }
}
