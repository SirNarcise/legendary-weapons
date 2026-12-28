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
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;


/** Мьёльнир: бросок с молнией на ПКМ. */
class Mjolnir implements Listener {

    private final LegendsPlugin plugin;
    private final Powers powers;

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
        point.setYaw(0);
        point.setPitch(0);
        ItemDisplay hammer = display(point);
        // Навершие (верх модели) смотрит по направлению полёта, молот не вращается
        Vector3f direction = step.toVector3f().normalize();
        hammer.setTransformation(new Transformation(new Vector3f(),
                new Quaternionf().rotationTo(new Vector3f(0, 1, 0), direction),
                new Vector3f(1, 1, 1), new Quaternionf()));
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
                hammer.teleport(point);
                world.spawnParticle(Particle.ELECTRIC_SPARK, point, 4, 0.1, 0.1, 0.1, 0.02);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // Молния только визуальная: урон наносим сами, чтобы не задеть владельца и не поджечь всё вокруг
    private void strike(Player owner, Location at) {
        at.getWorld().strikeLightningEffect(at);
        for (Entity near : at.getWorld().getNearbyEntities(at, 2.5, 2.5, 2.5)) {
            if (near instanceof LivingEntity target && !(near instanceof ArmorStand) && !near.equals(owner)) {
                target.damage(plugin.stat("abilities.mjolnir-throw", 11), owner);
            }
        }
    }

    // В дождь каждый удар вызывает молнию
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRainHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player) || !holds(player)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (!(event.getEntity() instanceof LivingEntity target) || !target.isInRain()) return;
        target.getWorld().strikeLightningEffect(target.getLocation());
        // Прибавляем к самому удару: отдельный урон съела бы неуязвимость после удара
        event.setDamage(event.getDamage() + plugin.stat("abilities.mjolnir-rain", 4));
    }
}
