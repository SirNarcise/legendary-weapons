package ru.saratori.legends;

import com.destroystokyo.paper.profile.PlayerProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Шесть новых предметов и возврат потерянных легендарок. */
class Extras implements Listener {

    private record Moment(Location place, double health) { }

    private final LegendsPlugin plugin;
    private final Powers powers;
    private final NamespacedKey swapKey;
    private final Map<UUID, Long> mirrors = new HashMap<>();
    private final Map<UUID, Long> softFall = new HashMap<>();
    private final Map<UUID, Deque<Moment>> history = new HashMap<>();
    private final Map<UUID, PlayerProfile> disguises = new HashMap<>();

    Extras(LegendsPlugin plugin, Powers powers) {
        this.plugin = plugin;
        this.powers = powers;
        swapKey = new NamespacedKey(plugin, "swap");
    }

    boolean disguised(UUID id) {
        return disguises.containsKey(id);
    }

    private static boolean active(Map<UUID, Long> map, UUID id) {
        return map.getOrDefault(id, 0L) > System.currentTimeMillis();
    }

    private boolean carries(Player player, Legend legend) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (plugin.legendOf(item) == legend) return true;
        }
        return false;
    }

    /** Раз в секунду: запоминаем положение владельцев песочных часов. */
    void second() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.isDead() || !carries(player, Legend.HOURGLASS)) {
                history.remove(player.getUniqueId());
                continue;
            }
            Deque<Moment> past = history.computeIfAbsent(player.getUniqueId(), id -> new ArrayDeque<>());
            past.addLast(new Moment(player.getLocation(), player.getHealth()));
            while (past.size() > 5) past.removeFirst();
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        Legend legend = plugin.legendOf(event.getItem());
        if (legend == null) return;
        Player player = event.getPlayer();
        switch (legend) {
            case GRAPPLE -> grapple(player);
            case MIRROR_SHIELD -> {
                if (powers.ready(player, "mirror", 40)) {
                    mirrors.put(player.getUniqueId(), System.currentTimeMillis() + 3000);
                    player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.8f);
                }
            }
            case HUNTER_COMPASS -> hunt(player);
            case HOURGLASS -> rewind(player);
            case IMPOSTOR_MASK -> disguise(player);
            default -> {
                return;
            }
        }
        event.setCancelled(true);
    }

    private void grapple(Player player) {
        Location eye = player.getEyeLocation();
        RayTraceResult hit = player.getWorld().rayTrace(eye, eye.getDirection(), 30, FluidCollisionMode.NEVER,
                true, 0.4, e -> e instanceof LivingEntity && !(e instanceof ArmorStand) && !e.equals(player));
        if (hit == null) {
            player.sendActionBar(Component.text("Не за что зацепиться"));
            return;
        }
        if (!powers.ready(player, "grapple", 8)) return;
        Location point = hit.getHitPosition().toLocation(player.getWorld());
        Vector toPoint = point.toVector().subtract(player.getLocation().toVector());
        double distance = toPoint.length();
        if (hit.getHitEntity() instanceof LivingEntity target) {
            target.damage(plugin.stat("abilities.grapple", 2), player);
            target.setVelocity(toPoint.clone().multiply(-0.13).add(new Vector(0, 0.35, 0)));
        } else {
            player.setVelocity(toPoint.multiply(0.14).add(new Vector(0, 0.4, 0)));
            softFall.put(player.getUniqueId(), System.currentTimeMillis() + 5000);
        }
        for (double step = 1; step < distance; step += 0.6) {
            player.getWorld().spawnParticle(Particle.CRIT,
                    eye.clone().add(eye.getDirection().multiply(step)), 1, 0, 0, 0, 0);
        }
        player.getWorld().playSound(eye, Sound.ENTITY_FISHING_BOBBER_THROW, 1f, 0.7f);
    }

    private void hunt(Player player) {
        Player best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Player other : player.getWorld().getPlayers()) {
            if (other.equals(player) || disguised(other.getUniqueId())) continue;
            boolean owner = false;
            for (ItemStack item : other.getInventory().getContents()) {
                Legend legend = plugin.legendOf(item);
                if (legend != null && legend != Legend.HUNTER_COMPASS) owner = true;
            }
            double distance = other.getLocation().distance(player.getLocation());
            if (owner && distance < bestDistance) {
                best = other;
                bestDistance = distance;
            }
        }
        if (best == null) {
            player.sendMessage(Component.text("В этом мире нет других владельцев легендарок"));
            return;
        }
        if (!powers.ready(player, "compass", 30)) return;
        player.setCompassTarget(best.getLocation());
        player.sendMessage(Component.text(best.getName() + ": " + (int) bestDistance + " блоков, X "
                + best.getLocation().getBlockX() / 50 * 50 + " Z " + best.getLocation().getBlockZ() / 50 * 50,
                NamedTextColor.GOLD));
        best.sendMessage(Component.text("Охотник взял ваш след!", NamedTextColor.RED));
        best.playSound(best.getLocation(), Sound.BLOCK_BELL_USE, 1f, 0.6f);
    }

    private void rewind(Player player) {
        Deque<Moment> past = history.get(player.getUniqueId());
        if (past == null || past.size() < 5) {
            player.sendActionBar(Component.text("Часы ещё не накопили время"));
            return;
        }
        if (!powers.ready(player, "hourglass", 90)) return;
        Moment then = past.getFirst();
        player.teleport(then.place());
        var max = player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        if (max != null) player.setHealth(Math.min(max.getValue(), then.health()));
        player.setFallDistance(0);
        past.clear();
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_PORTAL_TRAVEL, 0.3f, 2f);
    }

    // Маска берёт облик другого игрока на минуту; спадает при любом уроне
    private void disguise(Player player) {
        if (disguised(player.getUniqueId())) return;
        List<Player> others = new ArrayList<>(Bukkit.getOnlinePlayers());
        others.remove(player);
        if (others.isEmpty()) {
            player.sendMessage(Component.text("Некем притвориться"));
            return;
        }
        if (!powers.ready(player, "mask", 120)) return;
        Collections.shuffle(others);
        Player model = others.get(0);
        PlayerProfile original = player.getPlayerProfile();
        PlayerProfile fake = Bukkit.createProfile(player.getUniqueId(), model.getName());
        fake.setProperties(model.getPlayerProfile().getProperties());
        disguises.put(player.getUniqueId(), original);
        player.setPlayerProfile(fake);
        player.displayName(Component.text(model.getName())); // имя в чате
        plugin.looks().wear(player, model);
        player.playerListName(Component.text(model.getName()));
        player.sendMessage(Component.text("Вы выглядите как " + model.getName() + " на 60 секунд"));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (disguises.get(player.getUniqueId()) == original) reveal(player);
        }, 1200L);
    }

    void reveal(Player player) {
        PlayerProfile original = disguises.remove(player.getUniqueId());
        if (original == null) return;
        player.setPlayerProfile(original);
        player.playerListName(null);
        player.displayName(null);
        plugin.looks().takeOff(player);
        player.sendMessage(Component.text("Маска спала"));
    }

    // Раньше всех остальных: к моменту смерти и наград ник уже настоящий
    @EventHandler(priority = EventPriority.LOWEST)
    public void onAnyDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player victim) reveal(victim);
        if (event instanceof EntityDamageByEntityEvent hit && hit.getDamager() instanceof Player attacker) {
            reveal(attacker);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        reveal(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (event.getEntity() instanceof Player player && active(mirrors, player.getUniqueId())
                && event.getDamager() instanceof LivingEntity attacker) {
            double half = event.getDamage() * 0.5;
            event.setDamage(half);
            // damage без источника, чтобы два зеркала не отражали друг друга бесконечно
            attacker.damage(half);
        }
        if (event.getDamager() instanceof AbstractArrow arrow
                && arrow.getPersistentDataContainer().has(swapKey)
                && arrow.getShooter() instanceof Player shooter
                && event.getEntity() instanceof LivingEntity target && !target.equals(shooter)) {
            event.setDamage(plugin.stat("abilities.shadow-arrow", 4));
            Location mine = shooter.getLocation();
            Location theirs = target.getLocation();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (shooter.isDead() || target.isDead()) return;
                shooter.teleport(theirs);
                target.teleport(mine);
            });
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onReflect(ProjectileHitEvent event) {
        if (!(event.getHitEntity() instanceof Player player) || !active(mirrors, player.getUniqueId())) return;
        Projectile projectile = event.getEntity();
        event.setCancelled(true);
        projectile.setVelocity(projectile.getVelocity().multiply(-1));
        projectile.setShooter(player);
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_SHIELD_BLOCK, 1f, 1.4f);
    }

    @EventHandler(ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (plugin.legendOf(event.getBow()) != Legend.SHADOW_BOW) return;
        if (powers.ready(player, "swap", 15)) {
            event.getProjectile().getPersistentDataContainer().set(swapKey, PersistentDataType.BYTE, (byte) 1);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL
                && active(softFall, event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    // Легендарка сгорела, исчезла или упала в бездну: снова разрешаем крафт
    @EventHandler
    public void onRemove(EntityRemoveEvent event) {
        if (!(event.getEntity() instanceof Item item)) return;
        EntityRemoveEvent.Cause cause = event.getCause();
        if (cause != EntityRemoveEvent.Cause.DEATH && cause != EntityRemoveEvent.Cause.DESPAWN
                && cause != EntityRemoveEvent.Cause.OUT_OF_WORLD) return;
        plugin.lost(item.getItemStack());
    }
}
