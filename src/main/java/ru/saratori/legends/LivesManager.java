package ru.saratori.legends;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Жизни, баны, защита от фарма и отображение жизней. */
class LivesManager implements Listener {

    final LegendsPlugin host;
    private final File file;
    private final YamlConfiguration data;
    private final LifeItems items;
    private final LivesMenus menus;
    private final Map<String, Long> recentKills = new HashMap<>();
    private final Set<UUID> farmed = new HashSet<>();

    LivesManager(LegendsPlugin host) {
        this.host = host;
        file = new File(host.getDataFolder(), "lives.yml");
        // Переносим жизни из старого плагина Lives
        File old = new File(host.getDataFolder().getParentFile(), "Lives/data.yml");
        if (!file.exists() && old.exists()) {
            try {
                Files.copy(old.toPath(), file.toPath());
            } catch (IOException e) {
                host.getLogger().severe("Не удалось перенести жизни: " + e.getMessage());
            }
        }
        data = YamlConfiguration.loadConfiguration(file);
        items = new LifeItems(this);
        items.registerRecipes();
        menus = new LivesMenus(this, items);
        Bukkit.getPluginManager().registerEvents(this, host);
        Bukkit.getPluginManager().registerEvents(items, host);
        Bukkit.getPluginManager().registerEvents(menus, host);
    }

    LivesMenus menus() {
        return menus;
    }

    int maxLives() {
        return Math.max(1, host.getConfig().getInt("max-lives", 5));
    }

    int startLives() {
        return Math.max(1, Math.min(maxLives(), host.getConfig().getInt("start-lives", 2)));
    }

    int getLives(UUID id) {
        return data.getInt("players." + id + ".lives", startLives());
    }

    String playerName(UUID id) {
        return data.getString("players." + id + ".name", "?");
    }

    List<UUID> knownPlayers() {
        List<UUID> list = new ArrayList<>();
        ConfigurationSection section = data.getConfigurationSection("players");
        if (section != null) {
            for (String id : section.getKeys(false)) list.add(UUID.fromString(id));
        }
        list.sort(Comparator.comparing(this::playerName, String.CASE_INSENSITIVE_ORDER));
        return list;
    }

    private void save(UUID id, int lives) {
        data.set("players." + id + ".lives", lives);
        try {
            data.save(file);
        } catch (IOException e) {
            host.getLogger().severe("Не удалось сохранить lives.yml: " + e.getMessage());
        }
    }

    /** Меняет жизни (не больше максимума) и сам банит или разбанивает. */
    void setLives(UUID id, int lives) {
        int before = getLives(id);
        lives = Math.max(0, Math.min(maxLives(), lives));
        save(id, lives);
        OfflinePlayer player = Bukkit.getOfflinePlayer(id);
        if (lives == 0 && before > 0) {
            String reason = host.getConfig().getString("ban-message", "У вас закончились жизни");
            player.ban(reason, (Date) null, "Lives");
            Player online = player.getPlayer();
            if (online != null) {
                Bukkit.getScheduler().runTask(host, () -> online.kick(Component.text(reason)));
            }
        } else if (lives > 0 && before == 0) {
            org.bukkit.ban.ProfileBanList bans = Bukkit.getBanList(io.papermc.paper.ban.BanListType.PROFILE);
            bans.pardon(Bukkit.createProfile(id, playerName(id)));
        }
    }

    /** true, если эта смерть не должна приносить убийце награду. */
    boolean farmed(UUID victim) {
        return farmed.contains(victim);
    }

    // Срабатывает раньше остальных обработчиков смерти: отмечаем повторные убийства
    @EventHandler(priority = EventPriority.LOWEST)
    public void checkFarm(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        farmed.remove(victim.getUniqueId());
        Player killer = victim.getKiller();
        if (killer == null || killer.equals(victim)) return;
        String pair = killer.getUniqueId() + ":" + victim.getUniqueId();
        long now = System.currentTimeMillis();
        long window = host.getConfig().getInt("farm-minutes", 60) * 60_000L;
        if (now - recentKills.getOrDefault(pair, 0L) < window) {
            farmed.add(victim.getUniqueId());
            killer.sendMessage(Component.text("Вы недавно уже убивали этого игрока: награды нет"));
        } else {
            recentKills.put(pair, now);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        if (event.isCancelled()) return;
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        int lives = getLives(victim.getUniqueId()) - 1;
        setLives(victim.getUniqueId(), lives);
        if (killer != null && !killer.equals(victim) && !farmed(victim.getUniqueId())) {
            setLives(killer.getUniqueId(), getLives(killer.getUniqueId()) + 1);
            killer.sendMessage(Component.text("Ваши жизни: " + getLives(killer.getUniqueId())));
        }
        if (lives > 0) victim.sendMessage(Component.text("Вы потеряли жизнь. Осталось: " + lives));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        data.set("players." + id + ".name", player.getName());
        int fallback = player.getPersistentDataContainer()
                .getOrDefault(new NamespacedKey("lives", "lives"), PersistentDataType.INTEGER, startLives());
        int lives = data.getInt("players." + id + ".lives", fallback);
        if (lives <= 0) lives = startLives();
        save(id, Math.min(maxLives(), lives));
        items.discover(player);
        player.sendMessage(Component.text("Ваши жизни: " + getLives(id)));
    }

    /** Число жизней над ником и в списке Tab. */
    void showTick() {
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        Objective objective = board.getObjective("lives_hp");
        if (objective == null) {
            objective = board.registerNewObjective("lives_hp", Criteria.DUMMY,
                    Component.text("❤", NamedTextColor.RED));
            objective.setDisplaySlot(DisplaySlot.BELOW_NAME);
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            int lives = getLives(player.getUniqueId());
            objective.getScore(player.getName()).setScore(lives);
            if (!host.disguised(player.getUniqueId())) {
                player.playerListName(Component.text(player.getName() + " ")
                        .append(Component.text("❤" + lives, NamedTextColor.RED)));
            }
        }
    }

    boolean command(CommandSender sender, String[] args) {
        if (args.length == 0 && sender instanceof Player player) {
            sender.sendMessage(Component.text("Ваши жизни: " + getLives(player.getUniqueId())));
            return true;
        }
        if (args.length == 0) return false;
        if (!sender.hasPermission("lives.admin")) {
            sender.sendMessage(Component.text("Недостаточно прав"));
            return true;
        }
        if (args[0].equalsIgnoreCase("admin") && sender instanceof Player player) {
            menus.openAdmin(player, 0);
            return true;
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("set")) {
            int amount;
            try {
                amount = Integer.parseInt(args[2]);
            } catch (NumberFormatException e) {
                return false;
            }
            for (UUID id : knownPlayers()) {
                if (playerName(id).equalsIgnoreCase(args[1])) {
                    setLives(id, amount);
                    sender.sendMessage(Component.text(playerName(id) + ": жизней " + getLives(id)));
                    return true;
                }
            }
            sender.sendMessage(Component.text("Такой игрок ещё не заходил"));
            return true;
        }
        return false;
    }
}
