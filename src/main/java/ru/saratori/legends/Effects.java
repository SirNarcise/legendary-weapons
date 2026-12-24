package ru.saratori.legends;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

class Effects implements Listener {

    private final LegendsPlugin plugin;

    Effects(LegendsPlugin plugin) {
        this.plugin = plugin;
    }

    private Particle.DustOptions color(Legend legend) {
        Color color = switch (legend) {
            case BANHAMMER -> Color.fromRGB(220, 30, 50);
            case SCYTHE -> Color.fromRGB(150, 60, 240);
            case THUNDER_AXE -> Color.fromRGB(60, 220, 255);
            case FROST_BLADE -> Color.fromRGB(180, 240, 255);
            default -> Color.fromRGB(255, 200, 60);
        };
        return new Particle.DustOptions(color, 1.4f);
    }

    // Анимация удара: цветная дуга перед игроком, вспышка на цели и свой звук
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        Legend legend = plugin.legendOf(player.getInventory().getItemInMainHand());
        if (legend == null) return;

        slash(player, color(legend));
        World world = player.getWorld();
        Location hit = event.getEntity().getLocation().add(0, 1, 0);
        switch (legend) {
            case BANHAMMER -> {
                world.spawnParticle(Particle.LAVA, hit, 12, 0.4, 0.3, 0.4, 0);
                world.playSound(hit, Sound.BLOCK_ANVIL_LAND, 0.6f, 0.6f);
            }
            case SCYTHE -> {
                world.spawnParticle(Particle.SOUL_FIRE_FLAME, hit, 20, 0.3, 0.5, 0.3, 0.04);
                world.playSound(hit, Sound.ENTITY_WITHER_SHOOT, 0.4f, 1.6f);
            }
            case THUNDER_AXE -> {
                world.spawnParticle(Particle.ELECTRIC_SPARK, hit, 30, 0.3, 0.5, 0.3, 0.3);
                world.playSound(hit, Sound.ITEM_TRIDENT_THUNDER, 0.3f, 1.8f);
            }
            case FROST_BLADE -> {
                world.spawnParticle(Particle.SNOWFLAKE, hit, 30, 0.3, 0.5, 0.3, 0.08);
                world.playSound(hit, Sound.BLOCK_GLASS_BREAK, 0.6f, 1.5f);
            }
            case POSEIDON -> world.spawnParticle(Particle.SPLASH, hit, 60, 0.4, 0.5, 0.4, 0.1);
            default -> { }
        }
    }

    private void slash(Player player, Particle.DustOptions dust) {
        Location eye = player.getEyeLocation();
        Vector forward = eye.getDirection();
        Vector right = forward.clone().crossProduct(new Vector(0, 1, 0));
        if (right.lengthSquared() < 0.01) return;
        right.normalize();
        Vector up = right.clone().crossProduct(forward);
        new BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                for (int i = 0; i < 7; i++) {
                    double angle = -1.2 + (tick * 7 + i) * 0.115;
                    Location point = eye.clone()
                            .add(forward.clone().multiply(Math.cos(angle) * 1.8))
                            .add(right.clone().multiply(Math.sin(angle) * 1.8))
                            .add(up.clone().multiply(-Math.sin(angle) * 0.6 - 0.3));
                    eye.getWorld().spawnParticle(Particle.DUST, point, 2, dust);
                }
                if (++tick >= 3) cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // Анимация способности: предмет кружит вокруг игрока, а снизу поднимается спираль
    void ability(Player player, Legend legend) {
        ItemStack icon = plugin.create(legend);
        ItemDisplay display = player.getWorld().spawn(orbit(player, 0), ItemDisplay.class, d -> {
            d.setItemStack(icon);
            d.setPersistent(false);
            d.setTeleportDuration(2);
        });
        Sound sound = switch (legend) {
            case SCYTHE -> Sound.ENTITY_WITHER_SHOOT;
            case WIND_STAFF -> Sound.ENTITY_BREEZE_WIND_BURST;
            default -> Sound.BLOCK_BEACON_ACTIVATE;
        };
        player.getWorld().playSound(player.getLocation(), sound, 0.8f, 1.2f);
        Particle.DustOptions dust = color(legend);

        new BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                if (tick >= 30 || !player.isOnline() || player.isDead()) {
                    display.remove();
                    cancel();
                    return;
                }
                display.teleport(orbit(player, tick));
                for (int arm = 0; arm < 3; arm++) {
                    double angle = tick * 0.4 + arm * 2.094;
                    Location point = player.getLocation().add(
                            Math.cos(angle), tick * 0.08, Math.sin(angle));
                    player.getWorld().spawnParticle(Particle.DUST, point, 2, dust);
                }
                if (legend == Legend.WIND_STAFF) {
                    player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation(), 4, 0.2, 0.1, 0.2, 0.02);
                }
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private Location orbit(Player player, int tick) {
        double angle = tick * 0.35;
        Location location = player.getLocation().add(Math.cos(angle) * 1.4, 1.2, Math.sin(angle) * 1.4);
        location.setYaw(tick * 24f);
        location.setPitch(0);
        return location;
    }
}
