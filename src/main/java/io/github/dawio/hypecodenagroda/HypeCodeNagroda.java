package io.github.dawio.hypecodenagroda;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.exceptions.InsufficientPermissionException;
import net.dv8tion.jda.api.requests.GatewayIntent;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import javax.annotation.Nonnull;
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

        // Asynchronous JDA initialization to not block the main thread
        new BukkitRunnable() {
            @Override
            public void run() {
                try {
                    // Initialize JDA with necessary GatewayIntents
                    // Updated JDA version requires specific intents for certain actions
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
                    // Schedule embed sending after JDA is ready
                    new BukkitRunnable() {
                        @Override
                        public void run() {
                            sendRewardEmbed();
                        }
                    }.runTaskLater(HypeCodeNagroda.this, 20L); // Delay slightly to ensure JDA is fully operational
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    getLogger().log(Level.SEVERE, "Przerwanie podczas laczenia z Discordem.", e);
                    // Do not disable plugin immediately, as it might be a temporary issue
                } catch (Exception e) { // Catch generic Exception for other JDA startup issues
                    getLogger().log(Level.SEVERE, "Blad podczas laczenia z Discordem lub logowania: " + e.getMessage());
                    getLogger().log(Level.SEVERE, "Upewnij sie, ze token bota jest poprawny, ma odpowiednie uprawnienia i jest prawidlowo sformatowany.");
                    // Only disable if it's clearly a critical JDA startup failure
                    if (e instanceof InsufficientPermissionException || e.getMessage().contains("Login failure")) {
                         getLogger().log(Level.SEVERE, "Plugin wylaczony z powodu krytycznego bledu Discord API.");
                         getServer().getPluginManager().disablePlugin(HypeCodeNagroda.this);
                    }
                }
            }
        }.runTaskAsynchronously(this);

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
        // This method should already be running async or scheduled after JDA is ready
        if (jda == null || !jda.getStatus().equals(JDA.Status.CONNECTED)) {
            getLogger().warning("JDA nie jest polaczone. Nie mozna wyslac embedu.");
            return;
        }
        TextChannel channel = jda.getTextChannelById(discordChannelId);
        if (channel == null) {
            getLogger().log(Level.SEVERE, "Nie znaleziono kanalu Discord o ID: " + discordChannelId + ". Sprawdz config.yml lub uprawnienia bota.");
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
            if (failure instanceof InsufficientPermissionException) {
                getLogger().log(Level.SEVERE, "Bot Discord nie ma uprawnien do wysylania wiadomosci na kanale o ID: " + discordChannelId);
            }
        });
    }

    @Override
    public boolean onCommand(@Nonnull CommandSender sender, @Nonnull Command command, @Nonnull String label, @Nonnull String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(Component.text("Tylko gracze moga uzyc tej komendy!").color(NamedTextColor.RED));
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
                    player.sendMessage(Component.text("Pomyslnie odebrano nagrode! Gratulacje!").color(NamedTextColor.GREEN));
                }
            }.runTask(this);
            return true;
        }
        return false;
    }
}
