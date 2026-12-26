package ru.saratori.legends;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Мьёльнир: бросок с молнией на ПКМ и раскрутка с полётом при удержании ЛКМ. */
class Mjolnir implements Listener {

    private final LegendsPlugin plugin;
    private final Powers powers;
    private final Map<UUID, BukkitTask> spins = new HashMap<>();
    private final Map<UUID, Long> softLanding = new HashMap<>();

    Mjolnir(LegendsPlugin plugin, Powers powers) {
        this.plugin = plugin;
        this.powers = powers;
    }

    private boolean holds(Player player) {
        return plugin.legendOf(player.getInventory().getItemInMainHand()) == Legend.MJOLNIR;
    }

    private ItemDisplay display(Location at) {
        return at.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(plugin.create(Legend.MJOLNIR));
            d.setPersistent(false);
            d.setTeleportDuration(1);
        });
    }

    @EventHandler
    public void onThrow(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        Player player = event.getPlayer();
        if (plugin.legendOf(event.getItem()) != Legend.MJOLNIR || !holds(player)) return;
        event.setCancelled(true);
        if (!powers.ready(player, "throw", 12)) return;

        Vector step = player.getEyeLocation().getDirection().multiply(1.4);
        Location point = player.getEyeLocation().add(step);
        ItemDisplay hammer = display(point);
        player.getWorld().playSound(point, Sound.ITEM_TRIDENT_THROW, 1f, 0.7f);
        new BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                World world = point.getWorld();
                RayTraceResult hit = world.rayTrace(point, step, step.length(), FluidCollisionMode.NEVER, true, 0.5,
                        e -> e instanceof LivingEntity && !(e instanceof ArmorStand) && !e.equals(player));
                if (hit != null || ++tick > 24 || !player.isOnline()) {
                    Location end = hit == null ? point : hit.getHitPosition().toLocation(world);
                    strike(player, end);
                    hammer.remove();
                    cancel();
                    return;
                }
                point.add(step);
                Location shown = point.clone();
                shown.setYaw(tick * 50f);
                hammer.teleport(shown);
                world.spawnParticle(Particle.ELECTRIC_SPARK, point, 4, 0.1, 0.1, 0.1, 0.02);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // Молния только визуальная: урон наносим сами, чтобы не задеть владельца и не поджечь всё вокруг
    private void strike(Player owner, Location at) {
        at.getWorld().strikeLightningEffect(at);
        for (Entity near : at.getWorld().getNearbyEntities(at, 2.5, 2.5, 2.5)) {
            if (near instanceof LivingEntity target && !(near instanceof ArmorStand) && !near.equals(owner)) {
                target.damage(12, owner);
            }
        }
    }

    @EventHandler
    public void onHoldStart(BlockDamageEvent event) {
        Player player = event.getPlayer();
        if (!holds(player) || spins.containsKey(player.getUniqueId())) return;
        if (powers.cooldownLeft(player.getUniqueId(), "flight") > 0) return;
        ItemDisplay hammer = display(player.getEyeLocation());
        BukkitTask task = new BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || !holds(player)) {
                    stop(player.getUniqueId());
                    hammer.remove();
                    return;
                }
                if (!spins.containsKey(player.getUniqueId())) {
                    hammer.remove();
                    cancel();
                    return;
                }
                double angle = tick * (0.5 + tick * 0.02);
                Vector look = player.getLocation().getDirection().setY(0).normalize();
                Vector side = new Vector(-look.getZ(), 0, look.getX());
                Location at = player.getEyeLocation().add(look.clone().multiply(1.1 + Math.cos(angle) * 0.6))
                        .add(side.multiply(0.6)).add(0, Math.sin(angle) * 0.6 - 0.3, 0);
                hammer.teleport(at);
                player.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, at, 3, 0.1, 0.1, 0.1, 0.05);
                if (tick % 6 == 0) {
                    player.getWorld().playSound(at, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.7f, 0.6f + tick / 40f);
                }
                if (++tick >= 40) {
                    hammer.remove();
                    stop(player.getUniqueId());
                    fly(player);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
        spins.put(player.getUniqueId(), task);
    }

    // Отпустили ЛКМ раньше времени: раскрутка отменяется
    @EventHandler
    public void onHoldEnd(BlockDamageAbortEvent event) {
        BukkitTask task = spins.remove(event.getPlayer().getUniqueId());
        if (task == null) return;
        // Саму задачу не отменяем: на следующем тике она уберёт летающую модель
    }

    private void stop(UUID id) {
        BukkitTask task = spins.remove(id);
        if (task != null) task.cancel();
    }

    private void fly(Player player) {
        if (!powers.ready(player, "flight", 20)) return;
        Vector velocity = player.getLocation().getDirection().multiply(2.0);
        velocity.setY(Math.max(1.3, velocity.getY()));
        player.setVelocity(velocity);
        softLanding.put(player.getUniqueId(), System.currentTimeMillis() + 10_000L);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.6f, 1.6f);
    }

    // Одно приземление после полёта без урона
    @EventHandler(ignoreCancelled = true)
    public void onLand(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        if (softLanding.getOrDefault(event.getEntity().getUniqueId(), 0L) > System.currentTimeMillis()) {
            softLanding.remove(event.getEntity().getUniqueId());
            event.setCancelled(true);
        }
    }
}
