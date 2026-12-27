package ru.saratori.legends;

import io.papermc.paper.event.player.PlayerStopUsingItemEvent;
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
import org.bukkit.entity.SpectralArrow;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Винтовка на основе подзорной трубы: ПКМ прицел, выстрел по отпусканию или ЛКМ. */
class Rifle implements Listener {

    private static final long RELOAD_MS = 3000;
    // Арбалет стреляет со скоростью 3.15
    private static final double SPEED = 4.5;

    private final LegendsPlugin plugin;
    private final NamespacedKey originKey;
    private final Map<UUID, Long> reloading = new HashMap<>();

    Rifle(LegendsPlugin plugin) {
        this.plugin = plugin;
        originKey = new NamespacedKey(plugin, "origin");
    }

    private boolean holds(Player player) {
        return plugin.legendOf(player.getInventory().getItemInMainHand()) == Legend.RIFLE;
    }

    // ПКМ не трогаем: игра сама включает зум и рамку подзорной трубы
    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (plugin.legendOf(event.getItem()) != Legend.RIFLE || !holds(event.getPlayer())) return;
        Action action = event.getAction();
        if (action != Action.LEFT_CLICK_AIR && action != Action.LEFT_CLICK_BLOCK) return;
        event.setCancelled(true);
        shoot(event.getPlayer());
    }

    // Опустили подзорную трубу: выстрел
    @EventHandler
    public void onStopScope(PlayerStopUsingItemEvent event) {
        if (plugin.legendOf(event.getItem()) != Legend.RIFLE) return;
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && !player.isDead() && holds(player)) shoot(player);
        });
    }

    private ItemStack findArrow(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (item == null) continue;
            Material type = item.getType();
            if (type == Material.ARROW || type == Material.SPECTRAL_ARROW || type == Material.TIPPED_ARROW) return item;
        }
        return null;
    }

    private boolean hasArrow(Player player) {
        return player.getGameMode() == GameMode.CREATIVE || findArrow(player) != null;
    }

    private boolean scoping(Player player) {
        return player.isHandRaised() && plugin.legendOf(player.getActiveItem()) == Legend.RIFLE;
    }

    // ЛКМ прямо по существу: вместо удара делаем выстрел
    @EventHandler
    public void onAttack(PrePlayerAttackEntityEvent event) {
        if (!holds(event.getPlayer())) return;
        event.setCancelled(true);
        shoot(event.getPlayer());
    }

    /** Вызывается каждые 2 тика: ведёт перезарядку. */
    void tick() {
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            Long start = reloading.get(id);
            if (start == null) continue;
            // Изменение предмета сбило бы прицел, поэтому ждём, пока его опустят
            if (scoping(player)) continue;
            long passed = now - start;
            if (passed < RELOAD_MS) {
                String model = passed < 900 ? "rifle_reload_0"
                        : passed < 2100 ? "rifle_reload_1" : "rifle_reload_2";
                show(player, new NamespacedKey(plugin, model));
                continue;
            }
            reloading.remove(id);
            show(player, new NamespacedKey(plugin, "rifle"));
            player.playSound(player.getLocation(), Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 0.8f, 1.7f);
        }
    }

    // Высота стрелы в точке, где она проходит мимо оси цели
    private boolean headshot(AbstractArrow arrow, org.bukkit.entity.Entity target) {
        if (!(target instanceof org.bukkit.entity.LivingEntity living)) return false;
        Location from = arrow.getLocation();
        Vector speed = arrow.getVelocity();
        double flat = speed.getX() * speed.getX() + speed.getZ() * speed.getZ();
        if (flat < 0.0001) return false;
        Location center = living.getLocation();
        double time = ((center.getX() - from.getX()) * speed.getX()
                + (center.getZ() - from.getZ()) * speed.getZ()) / flat;
        double height = from.getY() + speed.getY() * time - center.getY();
        return height >= living.getEyeHeight() - 0.25;
    }

    // Пробитие брони: броня поглощает вдвое меньше урона
    @SuppressWarnings("deprecation")
    private void pierceArmor(EntityDamageByEntityEvent event) {
        EntityDamageEvent.DamageModifier armor = EntityDamageEvent.DamageModifier.ARMOR;
        if (event.isApplicable(armor)) event.setDamage(armor, event.getDamage(armor) * 0.5);
    }

    /** Сколько секунд осталось до конца перезарядки. */
    long secondsLeft(UUID id) {
        Long start = reloading.get(id);
        if (start == null) return 0;
        return Math.max(1, (RELOAD_MS - (System.currentTimeMillis() - start) + 999) / 1000);
    }

    private void show(Player player, NamespacedKey model) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (plugin.legendOf(item) != Legend.RIFLE) continue;
            ItemMeta meta = item.getItemMeta();
            if (model.equals(meta.getItemModel())) continue;
            meta.setItemModel(model);
            item.setItemMeta(meta);
        }
    }

    private void shoot(Player player) {
        if (reloading.containsKey(player.getUniqueId())) {
            player.sendActionBar(Component.text("Перезарядка..."));
            return;
        }
        if (!hasArrow(player)) {
            player.sendActionBar(Component.text("Нужны стрелы"));
            return;
        }
        ItemStack found = findArrow(player);
        ItemStack ammo = found == null ? new ItemStack(Material.ARROW) : found.asOne();
        if (player.getGameMode() != GameMode.CREATIVE && found != null) found.setAmount(found.getAmount() - 1);
        reloading.put(player.getUniqueId(), System.currentTimeMillis());
        player.setCooldown(plugin.create(Legend.RIFLE), (int) (RELOAD_MS / 50));

        Vector velocity = player.getEyeLocation().getDirection().multiply(SPEED);
        AbstractArrow arrow = ammo.getType() == Material.SPECTRAL_ARROW
                ? player.launchProjectile(SpectralArrow.class, velocity)
                : player.launchProjectile(Arrow.class, velocity);
        // Эффекты зелья переносим на летящую стрелу
        if (arrow instanceof Arrow tipped && ammo.getItemMeta() instanceof PotionMeta potion) {
            if (potion.getBasePotionType() != null) tipped.setBasePotionType(potion.getBasePotionType());
            potion.getCustomEffects().forEach(effect -> tipped.addCustomEffect(effect, true));
        }
        arrow.setCritical(true);
        arrow.setPierceLevel(4); // пронзающая стрела проходит сквозь щит
        arrow.setPickupStatus(player.getGameMode() == GameMode.CREATIVE
                ? AbstractArrow.PickupStatus.CREATIVE_ONLY : AbstractArrow.PickupStatus.ALLOWED);
        Location from = player.getEyeLocation();
        arrow.getPersistentDataContainer().set(originKey, PersistentDataType.STRING,
                from.getX() + ";" + from.getY() + ";" + from.getZ());
        slowFall(arrow);
        player.getWorld().playSound(from, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.8f);
    }

    // Каждый тик возвращаем половину гравитации стрелы (она равна 0.05)
    private void slowFall(AbstractArrow arrow) {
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
        if (!(event.getDamager() instanceof AbstractArrow arrow)) return;
        String origin = arrow.getPersistentDataContainer().get(originKey, PersistentDataType.STRING);
        if (origin == null) return;
        String[] parts = origin.split(";");
        Vector start = new Vector(Double.parseDouble(parts[0]),
                Double.parseDouble(parts[1]), Double.parseDouble(parts[2]));
        double distance = event.getEntity().getLocation().toVector().distance(start);
        double damage = plugin.stat("abilities.rifle-damage", 12)
                + Math.min(120, distance) * plugin.stat("abilities.rifle-per-block", 0.15);
        if (headshot(arrow, event.getEntity())) {
            damage *= plugin.stat("abilities.rifle-headshot", 1.5);
            if (arrow.getShooter() instanceof Player shooter) {
                shooter.sendActionBar(Component.text("Выстрел в голову! x1.5"));
                shooter.playSound(shooter.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.6f);
            }
        }
        event.setDamage(damage);
        pierceArmor(event);
    }
}
