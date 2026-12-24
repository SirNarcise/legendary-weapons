package ru.saratori.legends;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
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
            case SCULK_SWORD, SPEED_TRIDENT -> Color.fromRGB(30, 210, 200);
            case SACRIFICE_BLADE -> Color.fromRGB(140, 0, 20);
            case BETRAY_KNIFE -> Color.fromRGB(90, 200, 60);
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
            case BATTLE_AXE -> {
                world.spawnParticle(Particle.ELECTRIC_SPARK, hit, 30, 0.3, 0.5, 0.3, 0.3);
                world.playSound(hit, Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.8f, 0.7f);
            }
            case SCULK_SWORD -> {
                world.spawnParticle(Particle.SCULK_SOUL, hit, 30, 0.3, 0.5, 0.3, 0.08);
                world.playSound(hit, Sound.BLOCK_SCULK_SHRIEKER_BREAK, 0.6f, 1.2f);
            }
            case SPEED_TRIDENT -> world.spawnParticle(Particle.SPLASH, hit, 60, 0.4, 0.5, 0.4, 0.1);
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
            case SPEED_TRIDENT -> Sound.ENTITY_BREEZE_WIND_BURST;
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
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private interface Frame {
        void draw(int tick);
    }

    private void animate(LivingEntity target, int length, Frame frame) {
        new BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                if (tick >= length || !target.isValid() || target.isDead()) {
                    cancel();
                    return;
                }
                frame.draw(tick++);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void ring(LivingEntity target, Particle particle, double radius, double height, double turn, int points) {
        for (int i = 0; i < points; i++) {
            double angle = turn + i * Math.PI * 2 / points;
            target.getWorld().spawnParticle(particle, target.getLocation()
                    .add(Math.cos(angle) * radius, height, Math.sin(angle) * radius), 1, 0, 0, 0, 0);
        }
    }

    // Коса: сжимающийся вихрь, затем аура на всё время вампиризма
    void vampire(Player player) {
        animate(player, 200, t -> {
            if (t < 20) ring(player, Particle.WITCH, 2.5 - t * 0.1, t * 0.1, t * 0.3, 8);
            else if (t % 5 == 0) ring(player, Particle.WITCH, 0.6, 0.2, t * 0.1, 4);
        });
    }

    // Скалковый меч: расходящаяся волна
    void shockwave(Player player) {
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WARDEN_SONIC_CHARGE, 0.7f, 1.6f);
        animate(player, 12, t -> ring(player, Particle.SCULK_SOUL, 0.5 + t * 0.4, 0.2, 0, 24));
    }

    // Трезубец: след за рывком и тягой
    void trail(Player player) {
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, 0.7f, 1.3f);
        animate(player, 15, t -> {
            ring(player, Particle.BUBBLE_POP, 0.7, 1, t * 0.8, 6);
            player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation().add(0, 1, 0), 3, 0.2, 0.2, 0.2, 0.01);
        });
    }

    // Топор: звёзды кружат над головой оглушённого
    void stun(LivingEntity target) {
        target.getWorld().playSound(target.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.8f, 1.4f);
        animate(target, 30, t -> ring(target, Particle.CRIT, 0.6, target.getHeight() + 0.3, t * 0.4, 3));
    }

    // Клинок: поднимающаяся красная спираль
    void sacrifice(Player player) {
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WITHER_SHOOT, 0.4f, 0.6f);
        Particle.DustOptions red = color(Legend.SACRIFICE_BLADE);
        animate(player, 20, t -> {
            for (int arm = 0; arm < 2; arm++) {
                double angle = t * 0.5 + arm * Math.PI;
                player.getWorld().spawnParticle(Particle.DUST, player.getLocation()
                        .add(Math.cos(angle) * 0.8, t * 0.11, Math.sin(angle) * 0.8), 3, red);
            }
        });
    }

    void reloaded(LivingEntity shooter) {
        shooter.getWorld().playSound(shooter.getLocation(), Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 0.8f, 1.7f);
    }

    void jump(Player player) {
        animate(player, 6, t -> ring(player, Particle.CLOUD, 0.4 + t * 0.25, 0, 0, 12));
        player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation(), 20, 0.4, 0.1, 0.4, 0.02);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_BREEZE_WIND_BURST, 0.6f, 1.4f);
    }

    private Location orbit(Player player, int tick) {
        double angle = tick * 0.35;
        Location location = player.getLocation().add(Math.cos(angle) * 1.4, 1.2, Math.sin(angle) * 1.4);
        location.setYaw(tick * 24f);
        location.setPitch(0);
        return location;
    }
}
