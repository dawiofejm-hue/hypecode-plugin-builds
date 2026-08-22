package pl.hypecode.caseplugin.gui;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import pl.hypecode.caseplugin.HypeCasePlugin;
import pl.hypecode.caseplugin.model.CaseModel;
import pl.hypecode.caseplugin.util.ChatUtil;

import java.util.Arrays;

public class MassOpeningGui implements InventoryHolder {
    private final HypeCasePlugin plugin;
    private final CaseModel crate;
    private final Inventory inventory;

    public MassOpeningGui(HypeCasePlugin plugin, CaseModel crate, Player player) {
        this.plugin = plugin;
        this.crate = crate;
        this.inventory = Bukkit.createInventory(this, 27, ChatUtil.color(