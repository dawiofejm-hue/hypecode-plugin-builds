package pl.hypecode.caseplugin.gui;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;
import pl.hypecode.caseplugin.HypeCasePlugin;
import pl.hypecode.caseplugin.model.CaseModel;
import pl.hypecode.caseplugin.model.CaseReward;
import pl.hypecode.caseplugin.util.ChatUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class CaseAnimationGui implements InventoryHolder {
    private final HypeCasePlugin plugin;
    private final CaseModel crate;
    private final Player player;
    private final int openAmount;
    private final Inventory inventory;
    private final List<ItemStack> winningRewards = new ArrayList<>();
    private final List<List<ItemStack>> rowRollItems = new ArrayList<>();
    private boolean finished = false;

    public CaseAnimationGui(HypeCasePlugin plugin, CaseModel crate, Player player) {
        this(plugin, crate, player, 1);
    }

    public CaseAnimationGui(HypeCasePlugin plugin, CaseModel crate, Player player, int openAmount) {
        this.plugin = plugin;
        this.crate = crate;
        this.player = player;
        this.openAmount = Math.max(1, openAmount);
        this.inventory = Bukkit.createInventory(this, 54, ChatUtil.color(