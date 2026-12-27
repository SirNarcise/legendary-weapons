package ru.saratori.legends;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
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
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Жизни, баны и их правила из файла life-rules.yml. */
class LivesManager implements Listener {

    final LegendsPlugin host;
    private final File file;
    private final YamlConfiguration data;
    private final LifeItems items;
    private final LivesMenus menus;
    private YamlConfiguration rules;
    private final Map<String, Long> recentKills = new HashMap<>();
    private final Set<UUID> farmed = new HashSet<>();
    // Умерли с выпадением вещей и ещё не возродились
    private final Set<UUID> dropped = new HashSet<>();

    LivesManager(LegendsPlugin host) {
        this.host = host;
        loadRules();
        file = new File(host.getDataFolder(), "lives.yml");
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
        applyRecipeRules();
        menus = new LivesMenus(this, items);
        Bukkit.getPluginManager().registerEvents(this, host);
        Bukkit.getPluginManager().registerEvents(items, host);
        Bukkit.getPluginManager().registerEvents(menus, host);
    }

    void loadRules() {
        File rulesFile = new File(host.getDataFolder(), "life-rules.yml");
        if (!rulesFile.exists()) host.saveResource("life-rules.yml", false);
        rules = YamlConfiguration.loadConfiguration(rulesFile);
    }

    // Выключенные крафты убираются (включить обратно можно после перезапуска)
    void applyRecipeRules() {
        if (!rules.getBoolean("life-craft", true)) Bukkit.removeRecipe(new NamespacedKey("lives", "life"));
        if (!rules.getBoolean("revive-craft", true)) Bukkit.removeRecipe(new NamespacedKey("lives", "revive"));
    }

    private int rule(String path, int fallback) {
        return rules.getInt(path, fallback);
    }

    LivesMenus menus() {
        return menus;
    }

    int maxLives() {
        return Math.max(1, rule("max-lives", 5));
    }

    int startLives() {
        return Math.max(1, Math.min(maxLives(), rule("start-lives", 2)));
    }

    int reviveLives() {
        return Math.max(1, rule("revive-lives", 1));
    }

    int lifeItemLives() {
        return Math.max(1, rule("life-item-lives", 1));
    }

    int banhammerExtraLoss() {
        return Math.max(0, rule("banhammer-extra-loss", 1));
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

    private void write() {
        try {
            data.save(file);
        } catch (IOException e) {
            host.getLogger().severe("Не удалось сохранить lives.yml: " + e.getMessage());
        }
    }

    private boolean spectatorMode() {
        return "spectator".equalsIgnoreCase(rules.getString("zero-lives", "ban"));
    }

    void setLives(UUID id, int lives) {
        int before = getLives(id);
        lives = Math.max(0, Math.min(maxLives(), lives));
        data.set("players." + id + ".lives", lives);
        if (lives == 0 && before > 0) {
            if (spectatorMode()) {
                data.set("players." + id + ".spectator", true);
            } else if (dropped.contains(id)) {
                data.set("players." + id + ".wipe", true);
            }
            // Только после обработки смерти: иначе вещи и выпадут, и сохранятся у игрока
            Bukkit.getScheduler().runTask(host, () -> finish(id));
        } else if (lives > 0 && before == 0) {
            revived(id);
        }
        write();
    }

    private void finish(UUID id) {
        if (getLives(id) > 0) return;
        Player online = Bukkit.getPlayer(id);
        if (spectatorMode()) {
            if (online != null) online.setGameMode(GameMode.SPECTATOR);
            return;
        }
        if (online != null && data.getBoolean("players." + id + ".wipe")) {
            wipe(online);
            online.saveData();
        }
        String reason = rules.getString("ban-message", "У вас закончились жизни");
        int hours = rule("ban-hours", 0);
        Date until = hours > 0 ? new Date(System.currentTimeMillis() + hours * 3_600_000L) : null;
        OfflinePlayer player = Bukkit.getOfflinePlayer(id);
        player.ban(reason, until, "Lives");
        if (player.getPlayer() != null) player.getPlayer().kick(Component.text(reason));
    }

    private void wipe(Player player) {
        player.getInventory().clear();
        player.setItemOnCursor(null);
        player.setLevel(0);
        player.setExp(0);
    }

    private void revived(UUID id) {
        org.bukkit.ban.ProfileBanList bans = Bukkit.getBanList(io.papermc.paper.ban.BanListType.PROFILE);
        bans.pardon(Bukkit.createProfile(id, playerName(id)));
        Player online = Bukkit.getPlayer(id);
        if (online != null && data.getBoolean("players." + id + ".spectator")) wakeUp(online);
    }

    private void wakeUp(Player player) {
        data.set("players." + player.getUniqueId() + ".spectator", null);
        player.setGameMode(GameMode.SURVIVAL);
        player.teleport(player.getRespawnLocation() != null
                ? player.getRespawnLocation() : player.getWorld().getSpawnLocation());
    }

    boolean farmed(UUID victim) {
        return farmed.contains(victim);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void checkFarm(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        farmed.remove(victim.getUniqueId());
        Player killer = victim.getKiller();
        if (killer == null || killer.equals(victim)) return;
        String pair = killer.getUniqueId() + ":" + victim.getUniqueId();
        long now = System.currentTimeMillis();
        if (now - recentKills.getOrDefault(pair, 0L) < rule("farm-minutes", 60) * 60_000L) {
            farmed.add(victim.getUniqueId());
            killer.sendMessage(Component.text("Вы недавно уже убивали этого игрока: награды нет"));
        } else {
            recentKills.put(pair, now);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        if (event.isCancelled()) return;
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        boolean byPlayer = killer != null && !killer.equals(victim);
        if (!event.getKeepInventory()) dropped.add(victim.getUniqueId());

        int loss = byPlayer ? rule("lives-lost-on-player-kill", 1) : rule("lives-lost-on-other-death", 1);
        if (loss <= 0) return;
        int before = getLives(victim.getUniqueId());
        int lost = Math.min(loss, before);
        setLives(victim.getUniqueId(), before - loss);

        if (byPlayer && lost > 0 && !farmed(victim.getUniqueId())) {
            String mode = rules.getString("on-player-kill", "transfer");
            if ("transfer".equalsIgnoreCase(mode)) {
                setLives(killer.getUniqueId(), getLives(killer.getUniqueId()) + lost);
                killer.sendMessage(Component.text("Ваши жизни: " + getLives(killer.getUniqueId())));
            } else if ("drop".equalsIgnoreCase(mode)) {
                // Жизнь выпадает предметом: кто подобрал, тот и использует
                var item = items.lifeItem();
                item.setAmount(lost);
                event.getDrops().add(item);
            }
        }
        if (getLives(victim.getUniqueId()) > 0) {
            victim.sendMessage(Component.text("Осталось жизней: " + getLives(victim.getUniqueId())));
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        dropped.remove(player.getUniqueId());
        if (getLives(player.getUniqueId()) == 0 && spectatorMode()) {
            Bukkit.getScheduler().runTask(host, () -> player.setGameMode(GameMode.SPECTATOR));
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        String path = "players." + id;
        data.set(path + ".name", player.getName());
        if (data.getBoolean(path + ".wipe")) {
            wipe(player); // вещи уже выпали при последней смерти
            data.set(path + ".wipe", null);
        }
        int fallback = player.getPersistentDataContainer()
                .getOrDefault(new NamespacedKey("lives", "lives"), PersistentDataType.INTEGER, startLives());
        int lives = data.getInt(path + ".lives", fallback);
        if (lives <= 0 && data.getBoolean(path + ".spectator")) {
            player.setGameMode(GameMode.SPECTATOR);
            lives = 0;
        } else if (lives <= 0) {
            lives = startLives(); // разбанен вручную или истёк срок бана
        }
        data.set(path + ".lives", Math.min(maxLives(), lives));
        if (lives > 0 && data.getBoolean(path + ".spectator")) wakeUp(player);
        write();
        items.discover(player);
        if (rules.getBoolean("join-title", true)) {
            Bukkit.getScheduler().runTaskLater(host, () -> showTitle(player), 30L);
        }
    }

    private void showTitle(Player player) {
        if (!player.isOnline()) return;
        int lives = getLives(player.getUniqueId());
        player.showTitle(Title.title(
                Component.text("❤ " + lives, NamedTextColor.RED),
                Component.text("Осталось жизней: " + lives + " из " + maxLives()),
                Title.Times.times(Duration.ofMillis(500), Duration.ofSeconds(4), Duration.ofSeconds(1))));
    }

    void showTick() {
        if (!rules.getBoolean("show-lives", true)) return;
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        Objective objective = board.getObjective("lives_hp");
        if (objective == null) {
            objective = board.registerNewObjective("lives_hp", Criteria.DUMMY,
                    Component.text("❤", NamedTextColor.RED));
            objective.setDisplaySlot(DisplaySlot.BELOW_NAME);
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (host.disguised(player.getUniqueId())) continue;
            int lives = getLives(player.getUniqueId());
            objective.getScore(player.getName()).setScore(lives);
            player.playerListName(Component.text(player.getName() + " ")
                    .append(Component.text("❤" + lives, NamedTextColor.RED)));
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
