package ru.saratori.legends;

import io.papermc.paper.event.player.PlayerArmSwingEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

class Powers implements Listener {

    private final LegendsPlugin plugin;
    private final Effects effects;
    private final NamespacedKey killsKey;
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Long> vampires = new HashMap<>();
    private final Map<UUID, Long> stunned = new HashMap<>();
    private final Map<UUID, Long> mobBoost = new HashMap<>();
    private final Map<UUID, Integer> combo = new HashMap<>();
    private final Map<UUID, Long> lastHit = new HashMap<>();
    private final Set<UUID> jumped = new HashSet<>();
    private int ticks;

    Powers(LegendsPlugin plugin, Effects effects) {
        this.plugin = plugin;
        this.effects = effects;
        killsKey = new NamespacedKey(plugin, "kills");
    }

    private static boolean active(Map<UUID, Long> map, UUID id) {
        return map.getOrDefault(id, 0L) > System.currentTimeMillis();
    }

    /** Вызывается каждые 2 тика. */
    void tick() {
        ticks += 2;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (onGround(player)) jumped.remove(player.getUniqueId());
            if (ticks % 40 != 0 || player.isDead()) continue;
            if (plugin.legendOf(player.getInventory().getHelmet()) == Legend.HASTE_CROWN) {
                effect(player, PotionEffectType.HASTE, 100, 1);
            }
            if (plugin.legendOf(player.getInventory().getChestplate()) == Legend.ANCIENT_PLATE) {
                effect(player, PotionEffectType.HEALTH_BOOST, 100, 1);
                heal(player, 1);
            }
        }
    }

    @SuppressWarnings("deprecation")
    private boolean onGround(Player player) {
        return player.isOnGround();
    }

    private void heal(Player player, double amount) {
        AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
        if (max != null && !player.isDead()) {
            player.setHealth(Math.min(max.getValue(), player.getHealth() + amount));
        }
    }

    private void effect(LivingEntity target, PotionEffectType type, int duration, int level) {
        target.addPotionEffect(new PotionEffect(type, duration, level));
    }

    boolean ready(Player player, String ability, int seconds) {
        String key = player.getUniqueId() + ability;
        long now = System.currentTimeMillis();
        long until = cooldowns.getOrDefault(key, 0L);
        if (now < until) {
            player.sendActionBar(Component.text("Перезарядка: " + ((until - now) / 1000 + 1) + " с"));
            return false;
        }
        cooldowns.put(key, now + seconds * 1000L);
        // Белая анимация перезарядки на иконке (у рывка только текст)
        Legend shown = switch (ability) {
            case "vampire" -> Legend.SCYTHE;
            case "sculk" -> Legend.SCULK_SWORD;
            case "stun" -> Legend.BATTLE_AXE;
            case "pull" -> Legend.SPEED_TRIDENT;
            case "throw" -> Legend.MJOLNIR;
            case "shadow" -> Legend.BETRAY_KNIFE;
            case "slam" -> Legend.BATTLE_AXE;
            default -> null;
        };
        if (shown != null) player.setCooldown(plugin.create(shown), seconds * 20);
        return true;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        if (active(stunned, id)) {
            event.setCancelled(true);
            return;
        }
        Action action = event.getAction();
        Legend legend = plugin.legendOf(event.getItem());
        if (legend == null) return;

        if (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK) {
            if (legend == Legend.BETRAY_KNIFE) combo.remove(id);
            if (legend == Legend.SPEED_TRIDENT && ready(player, "dash", 6)) {
                Vector dash = player.getLocation().getDirection().setY(0);
                if (dash.lengthSquared() > 0.01) {
                    player.setVelocity(dash.normalize().multiply(1.6).setY(0.2));
                    effects.trail(player);
                }
            }
            return;
        }
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

        if (legend == Legend.SCYTHE) {
            event.setCancelled(true);
            if (!ready(player, "vampire", 45)) return;
            vampires.put(id, System.currentTimeMillis() + 10_000L);
            effects.ability(player, legend);
            effects.vampire(player);
            player.sendActionBar(Component.text("Вампиризм на 10 секунд"));
        } else if (legend == Legend.SCULK_SWORD) {
            event.setCancelled(true);
            if (player.getLevel() < 10) {
                player.sendActionBar(Component.text("Нужно 10 уровней опыта"));
                return;
            }
            if (!ready(player, "sculk", 45)) return;
            player.setLevel(player.getLevel() - 10);
            effect(player, PotionEffectType.STRENGTH, 160, 0);
            effect(player, PotionEffectType.RESISTANCE, 160, 0);
            effect(player, PotionEffectType.SPEED, 160, 0);
            // Скалковый взрыв вокруг владельца
            for (org.bukkit.entity.Entity near : player.getNearbyEntities(5, 3, 5)) {
                if (!(near instanceof LivingEntity target) || near instanceof org.bukkit.entity.ArmorStand) continue;
                if (near instanceof Player other && other.getGameMode() == org.bukkit.GameMode.SPECTATOR) continue;
                target.damage(5, player);
                effect(target, PotionEffectType.DARKNESS, 40, 0);
                effect(target, PotionEffectType.SLOWNESS, 60, 1);
                Vector push = target.getLocation().toVector().subtract(player.getLocation().toVector()).setY(0);
                if (push.lengthSquared() > 0.01) target.setVelocity(push.normalize().multiply(1.1).setY(0.45));
            }
            effects.ability(player, legend);
            effects.shockwave(player);
        } else if (legend == Legend.BETRAY_KNIFE) {
            event.setCancelled(true);
            if (!ready(player, "shadow", 30)) return;
            effect(player, PotionEffectType.INVISIBILITY, 80, 0);
            effect(player, PotionEffectType.SPEED, 80, 1);
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 0.8f, 1.2f);
            effects.ability(player, legend);
        } else if (legend == Legend.BATTLE_AXE) {
            event.setCancelled(true);
            if (!ready(player, "slam", 30)) return;
            for (org.bukkit.entity.Entity near : player.getNearbyEntities(4, 2, 4)) {
                if (!(near instanceof LivingEntity target) || near instanceof org.bukkit.entity.ArmorStand) continue;
                if (near instanceof Player other && other.getGameMode() == org.bukkit.GameMode.SPECTATOR) continue;
                target.damage(6, player);
                target.setVelocity(new Vector(0, 0.8, 0));
            }
            player.getWorld().playSound(player.getLocation(), Sound.ITEM_MACE_SMASH_GROUND, 1f, 0.8f);
            effects.ability(player, legend);
        } else if (legend == Legend.SPEED_TRIDENT) {
            event.setCancelled(true);
            if (!ready(player, "pull", 8)) return;
            player.setVelocity(player.getLocation().getDirection().multiply(2.2));
            player.setFallDistance(0);
            effects.ability(player, legend);
            effects.trail(player);
        }
    }

    // Комбо ножа сбрасывается при ударе по воздуху
    @EventHandler
    public void onSwing(PlayerArmSwingEvent event) {
        Player player = event.getPlayer();
        if (plugin.legendOf(player.getInventory().getItemInMainHand()) != Legend.BETRAY_KNIFE) return;
        if (player.getTargetEntity(4) == null) combo.remove(player.getUniqueId());
    }

    @EventHandler
    public void onConsume(PlayerItemConsumeEvent event) {
        if (active(stunned, event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (!(event.getEntity() instanceof LivingEntity target)) return;
        ItemStack item = player.getInventory().getItemInMainHand();
        Legend legend = plugin.legendOf(item);
        if (legend == null) return;
        UUID id = player.getUniqueId();
        // Бонус урона зависит от зарядки удара, чтобы быстрые клики не давали преимущества
        double charge = player.getAttackCooldown();

        if (legend == Legend.SCULK_SWORD) {
            event.setDamage(event.getDamage() + (player.getLevel() / 10) * charge);
        } else if (legend == Legend.SACRIFICE_BLADE) {
            int bonus = kills(item) + (active(mobBoost, id) ? 3 : 0);
            event.setDamage(event.getDamage() + bonus * charge);
        } else if (legend == Legend.BETRAY_KNIFE) {
            long now = System.currentTimeMillis();
            if (now - lastHit.getOrDefault(id, 0L) > 1000) combo.remove(id);
            int hits = combo.getOrDefault(id, 0);
            event.setDamage(event.getDamage() + hits * charge);
            combo.put(id, hits + 1);
            // Шипение яда: с ростом комбо звук всё выше
            float pitch = Math.min(2f, 0.9f + hits * 0.1f);
            target.getWorld().playSound(target.getLocation(), Sound.ENTITY_SPIDER_HURT, 0.6f, pitch);
            target.getWorld().playSound(target.getLocation(), Sound.BLOCK_BREWING_STAND_BREW, 0.8f, pitch);
            lastHit.put(id, now);
        } else if (legend == Legend.BATTLE_AXE && event.isCritical() && ready(player, "stun", 25)) {
            effect(target, PotionEffectType.SLOWNESS, 30, 254);
            effects.stun(target);
            if (target instanceof Player victim) {
                stunned.put(victim.getUniqueId(), System.currentTimeMillis() + 1500);
                victim.clearActiveItem();
                victim.sendActionBar(Component.text("Вы оглушены!"));
            }
        }
    }

    // Вампиризм считается от итогового урона
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVampire(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) return;
        if (!(event.getEntity() instanceof LivingEntity)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (plugin.legendOf(player.getInventory().getItemInMainHand()) != Legend.SCYTHE) return;
        if (active(vampires, player.getUniqueId())) heal(player, event.getFinalDamage() * 0.3);
    }

    @EventHandler(ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (event.getEntity() instanceof Player player && active(stunned, player.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        if (!event.isSneaking() || onGround(player) || player.isFlying() || player.isGliding()
                || player.isInWater() || player.isClimbing() || player.isInsideVehicle()) return;
        if (plugin.legendOf(player.getInventory().getLeggings()) != Legend.TRICK_LEGS) return;
        if (!jumped.add(player.getUniqueId())) return;
        Vector velocity = player.getLocation().getDirection().setY(0).multiply(0.4).setY(0.65);
        player.setVelocity(velocity);
        player.setFallDistance(0);
        effects.jump(player);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL
                && event.getEntity() instanceof Player player
                && plugin.legendOf(player.getInventory().getBoots()) == Legend.HERMES_BOOTS) {
            event.setCancelled(true);
        }
    }

    private static long secondsUntil(long time) {
        return Math.max(0, (time - System.currentTimeMillis() + 999) / 1000);
    }

    long cooldownLeft(UUID id, String ability) {
        return secondsUntil(cooldowns.getOrDefault(id + ability, 0L));
    }

    long vampireLeft(UUID id) {
        return secondsUntil(vampires.getOrDefault(id, 0L));
    }

    long boostLeft(UUID id) {
        return secondsUntil(mobBoost.getOrDefault(id, 0L));
    }

    int combo(UUID id) {
        if (System.currentTimeMillis() - lastHit.getOrDefault(id, 0L) > 1000) return 0;
        return combo.getOrDefault(id, 0);
    }

    int kills(ItemStack item) {
        return item.getItemMeta().getPersistentDataContainer()
                .getOrDefault(killsKey, PersistentDataType.INTEGER, 0);
    }

    // Срабатывает и для мобов, и для игроков
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        LivingEntity dead = event.getEntity();
        Player killer = dead.getKiller();
        if (killer == null || killer.equals(dead)) return;
        if (!(dead.getLastDamageCause() instanceof EntityDamageByEntityEvent hit)) return;
        if (!killer.equals(hit.getDamager())) return;
        ItemStack item = killer.getInventory().getItemInMainHand();
        Legend legend = plugin.legendOf(item);

        if (legend == Legend.SACRIFICE_BLADE) {
            if (dead instanceof Player) {
                int kills = Math.min(4, kills(item) + 1);
                ItemMeta meta = item.getItemMeta();
                meta.getPersistentDataContainer().set(killsKey, PersistentDataType.INTEGER, kills);
                item.setItemMeta(meta);
                effects.sacrifice(killer);
                killer.sendActionBar(Component.text("Постоянный бонус урона: +" + kills));
            } else {
                mobBoost.put(killer.getUniqueId(), System.currentTimeMillis() + 15_000L);
                effects.sacrifice(killer);
                killer.sendActionBar(Component.text("Жертва принята: +3 урона на 15 секунд"));
            }
        } else if (legend == Legend.BANHAMMER && dead instanceof Player) {
            UUID victim = dead.getUniqueId();
            UUID winner = killer.getUniqueId();
            // На следующем тике: сначала Lives переносит первую жизнь
            Bukkit.getScheduler().runTask(plugin, () -> takeSecondLife(victim, winner));
        }
    }

    private void takeSecondLife(UUID victim, UUID killer) {
        Plugin lives = Bukkit.getPluginManager().getPlugin("Lives");
        if (lives == null) return;
        try {
            Method get = lives.getClass().getDeclaredMethod("getLives", UUID.class);
            Method set = lives.getClass().getDeclaredMethod("setLives", UUID.class, int.class);
            get.setAccessible(true);
            set.setAccessible(true);
            int left = (int) get.invoke(lives, victim);
            if (left <= 0) return;
            set.invoke(lives, victim, left - 1);
            set.invoke(lives, killer, (int) get.invoke(lives, killer) + 1);
        } catch (ReflectiveOperationException e) {
            plugin.getLogger().warning("Нужна вторая версия плагина Lives: " + e.getMessage());
        }
    }
}
