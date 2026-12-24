package ru.saratori.legends;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Trident;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

class Powers implements Listener {

    private final LegendsPlugin plugin;
    private final NamespacedKey projectileKey;
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Long> vampires = new HashMap<>();

    private final Effects effects;

    Powers(LegendsPlugin plugin, Effects effects) {
        this.plugin = plugin;
        this.effects = effects;
        projectileKey = new NamespacedKey(plugin, "projectile");
    }

    void armorTick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (plugin.legendOf(player.getInventory().getHelmet()) == Legend.CROWN) {
                effect(player, PotionEffectType.NIGHT_VISION, 320, 0);
            }
            if (plugin.legendOf(player.getInventory().getChestplate()) == Legend.TITAN_PLATE) {
                effect(player, PotionEffectType.HEALTH_BOOST, 100, 4);
            }
            if (plugin.legendOf(player.getInventory().getLeggings()) == Legend.SWIFT_LEGS) {
                effect(player, PotionEffectType.SPEED, 100, 1);
            }
            if (plugin.legendOf(player.getInventory().getBoots()) == Legend.HERMES_BOOTS) {
                effect(player, PotionEffectType.JUMP_BOOST, 100, 1);
            }
        }
    }

    private void effect(LivingEntity target, PotionEffectType type, int ticks, int level) {
        target.addPotionEffect(new PotionEffect(type, ticks, level));
    }

    private boolean ready(Player player, Legend legend, int seconds) {
        String key = player.getUniqueId() + legend.id();
        long now = System.currentTimeMillis();
        long until = cooldowns.getOrDefault(key, 0L);
        if (now < until) {
            player.sendActionBar(Component.text("Перезарядка: " + ((until - now) / 1000 + 1) + " с"));
            return false;
        }
        cooldowns.put(key, now + seconds * 1000L);
        return true;
    }

    @EventHandler
    public void onUse(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        Legend legend = plugin.legendOf(event.getItem());
        Player player = event.getPlayer();
        if (legend == Legend.SCYTHE) {
            event.setCancelled(true);
            if (!ready(player, legend, 60)) return;
            effects.ability(player, legend);
            vampires.put(player.getUniqueId(), System.currentTimeMillis() + 10_000L);
            player.sendActionBar(Component.text("Вампиризм на 10 секунд"));
        } else if (legend == Legend.WIND_STAFF) {
            event.setCancelled(true);
            if (!ready(player, legend, 15)) return;
            effects.ability(player, legend);
            player.setVelocity(player.getLocation().getDirection().multiply(1.8));
        } else if (legend == Legend.ANCIENT_HEART) {
            event.setCancelled(true);
            if (!ready(player, legend, 90)) return;
            effects.ability(player, legend);
            effect(player, PotionEffectType.REGENERATION, 200, 1);
            effect(player, PotionEffectType.ABSORPTION, 600, 1);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (!(event.getEntity() instanceof LivingEntity target)) return;
        Legend legend = plugin.legendOf(player.getInventory().getItemInMainHand());

        if (legend == Legend.SCYTHE
                && vampires.getOrDefault(player.getUniqueId(), 0L) > System.currentTimeMillis()) {
            AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
            if (max != null && !player.isDead()) {
                player.setHealth(Math.min(max.getValue(), player.getHealth() + event.getFinalDamage() * 0.5));
            }
        } else if (legend == Legend.FROST_BLADE) {
            effect(target, PotionEffectType.SLOWNESS, 60, 1);
        } else if (legend == Legend.THUNDER_AXE && ThreadLocalRandom.current().nextInt(5) == 0) {
            // На следующем тике, чтобы молния не накладывалась на текущий удар
            Bukkit.getScheduler().runTask(plugin,
                    () -> target.getWorld().strikeLightning(target.getLocation()));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL
                && event.getEntity() instanceof Player player
                && plugin.legendOf(player.getInventory().getBoots()) == Legend.HERMES_BOOTS) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (plugin.legendOf(event.getBow()) == Legend.HUNTER_BOW) {
            tag(event.getProjectile(), Legend.HUNTER_BOW);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        if (event.getEntity() instanceof Trident trident
                && plugin.legendOf(trident.getItemStack()) == Legend.POSEIDON) {
            tag(trident, Legend.POSEIDON);
        }
    }

    private void tag(org.bukkit.entity.Entity entity, Legend legend) {
        entity.getPersistentDataContainer().set(projectileKey, PersistentDataType.STRING, legend.id());
    }

    @EventHandler
    public void onProjectileHit(ProjectileHitEvent event) {
        String id = event.getEntity().getPersistentDataContainer().get(projectileKey, PersistentDataType.STRING);
        if (id == null) return;
        // Срабатывает только один раз
        event.getEntity().getPersistentDataContainer().remove(projectileKey);
        if (id.equals(Legend.POSEIDON.id())) {
            event.getEntity().getWorld().strikeLightning(event.getEntity().getLocation());
        } else if (event.getHitEntity() instanceof LivingEntity target) {
            effect(target, PotionEffectType.POISON, 100, 0);
            effect(target, PotionEffectType.GLOWING, 200, 0);
        }
    }

    // Banhammer: плагин Lives отнимает одну жизнь, здесь отнимаем вторую
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.equals(victim)) return;
        if (!(victim.getLastDamageCause() instanceof EntityDamageByEntityEvent hit)) return;
        if (!killer.equals(hit.getDamager())) return;
        if (plugin.legendOf(killer.getInventory().getItemInMainHand()) != Legend.BANHAMMER) return;

        UUID id = victim.getUniqueId();
        Bukkit.getScheduler().runTask(plugin, () -> takeLife(id));
    }

    private void takeLife(UUID id) {
        Plugin lives = Bukkit.getPluginManager().getPlugin("Lives");
        if (lives == null) return;
        try {
            Method get = lives.getClass().getDeclaredMethod("getLives", UUID.class);
            Method set = lives.getClass().getDeclaredMethod("setLives", UUID.class, int.class);
            get.setAccessible(true);
            set.setAccessible(true);
            int current = (int) get.invoke(lives, id);
            set.invoke(lives, id, current - 1);
        } catch (ReflectiveOperationException e) {
            plugin.getLogger().warning("Нужна вторая версия плагина Lives: " + e.getMessage());
        }
    }
}
