package io.github.dawio.hypecodenagroda;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.requests.GatewayIntent;
import net.dv8tion.jda.api.utils.data.DataObject;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import javax.annotation.Nonnull;
import javax.security.auth.login.LoginException;
import java.awt.Color;
import java.util.EnumSet;
import java.util.logging.Level;

public class HypeCodeNagroda extends JavaPlugin {

    private JDA jda;
    private String discordBotToken;
    private long discordChannelId;
    private String rewardCommand;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadConfig();

        if (discordBotToken.equals("TWOJ_TOKEN_BOTA_DISCORD") || discordChannelId == -1) {
            getLogger().log(Level.SEVERE, "Discord bot token lub channel ID nie zostaly ustawione w config.yml! Plugin nie bedzie dzialac poprawnie.");
            getLogger().log(Level.SEVERE, "Wprowadz poprawne dane w pliku config.yml i zrestartuj serwer.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        try {
            // Initialize JDA with necessary GatewayIntents
            jda = JDABuilder.createDefault(discordBotToken,
                            EnumSet.of(GatewayIntent.GUILD_MESSAGES, GatewayIntent.MESSAGE_CONTENT))
                    .disableIntents(EnumSet.of(
                            GatewayIntent.SCHEDULED_EVENTS,
                            GatewayIntent.GUILD_MODERATION,
                            GatewayIntent.GUILD_WEBHOOKS,
                            GatewayIntent.GUILD_INVITES,
                            GatewayIntent.GUILD_VOICE_STATES,
                            GatewayIntent.GUILD_PRESENCES,
                            GatewayIntent.GUILD_MESSAGE_TYPING,
                            GatewayIntent.DIRECT_MESSAGES,
                            GatewayIntent.DIRECT_MESSAGE_REACTIONS,
                            GatewayIntent.DIRECT_MESSAGE_TYPING
                    ))
                    .build();
            jda.awaitReady(); // Wait until JDA is fully loaded
            getLogger().info("Polaczono z Discordem!");
            sendRewardEmbed();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            getLogger().log(Level.SEVERE, "Przerwanie podczas laczenia z Discordem.", e);
            getServer().getPluginManager().disablePlugin(this);
        } catch (Exception e) { // Catch generic Exception to handle other JDA startup issues like LoginException
            getLogger().log(Level.SEVERE, "Blad podczas laczenia z Discordem lub logowania: " + e.getMessage());
            getLogger().log(Level.SEVERE, "Upewnij sie, ze token bota jest poprawny i ma odpowiednie uprawnienia.");
            getServer().getPluginManager().disablePlugin(this);
        }

        getCommand("odeberznagrode").setExecutor(this);
    }

    @Override
    public void onDisable() {
        if (jda != null) {
            jda.shutdown();
            getLogger().info("Rozlaczono z Discordem.");
        }
    }

    private void loadConfig() {
        discordBotToken = getConfig().getString("discord-bot-token", "TWOJ_TOKEN_BOTA_DISCORD");
        discordChannelId = getConfig().getLong("discord-channel-id", -1);
        rewardCommand = getConfig().getString("reward-command", "give {PLAYER} diamond 10");
    }

    private void sendRewardEmbed() {
        new BukkitRunnable() {
            @Override
            public void run() {
                if (jda == null || !jda.getStatus().equals(JDA.Status.CONNECTED)) {
                    getLogger().warning("JDA nie jest polaczone. Nie mozna wyslac embedu.");
                    return;
                }
                TextChannel channel = jda.getTextChannelById(discordChannelId);
                if (channel == null) {
                    getLogger().log(Level.SEVERE, "Nie znaleziono kanalu Discord o ID: " + discordChannelId + ". Sprawdz config.yml.");
                    return;
                }

                EmbedBuilder embedBuilder = new EmbedBuilder();
                embedBuilder.setTitle("\uD83C\uDFC6 Nagroda dla graczy! \uD83C\uDFC6");
                embedBuilder.setDescription("Wszyscy gracze moga odebrac nagrode za wsparcie \uD83D\uDC9C!\n\nAby odebrac nagrode, wejdz na serwer Minecraft i uzyj komendy: **/odeberznagrode**");
                embedBuilder.setColor(new Color(0, 200, 255)); // HypeCode blue-ish color
                embedBuilder.setFooter("HypeCode Nagroda | Autor: dawio");
                embedBuilder.setTimestamp(java.time.Instant.now());

                channel.sendMessageEmbeds(embedBuilder.build()).queue(success -> {
                    getLogger().info("Wyslano embed z nagroda na Discord.");
                }, failure -> {
                    getLogger().log(Level.SEVERE, "Nie udalo sie wyslac embedu z nagroda na Discord: " + failure.getMessage());
                });
            }
        }.runTaskAsynchronously(this);
    }

    @Override
    public boolean onCommand(@Nonnull CommandSender sender, @Nonnull Command command, @Nonnull String label, @Nonnull String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(ChatColor.RED + "Tylko gracze moga uzyc tej komendy!");
            return true;
        }

        Player player = (Player) sender;

        if (command.getName().equalsIgnoreCase("odeberznagrode")) {
            String finalRewardCommand = rewardCommand.replace("{PLAYER}", player.getName());

            new BukkitRunnable() {
                @Override
                public void run() {
                    getLogger().info("Gracz " + player.getName() + " odebral nagrode. Wykonuje komende: " + finalRewardCommand);
                    getServer().dispatchCommand(getServer().getConsoleSender(), finalRewardCommand);
                    player.sendMessage(ChatColor.GREEN + "Pomyslnie odebrano nagrode! Gratulacje!");
                }
            }.runTask(this);
            return true;
        }
        return false;
    }
}