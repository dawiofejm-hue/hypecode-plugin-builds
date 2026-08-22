package pl.hypecode.caseplugin.manager;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import pl.hypecode.caseplugin.HypeCasePlugin;
import pl.hypecode.caseplugin.model.CaseModel;
import pl.hypecode.caseplugin.util.ChatUtil;

import java.util.Arrays;

public class KeyManager {
    private final HypeCasePlugin plugin;
    private final NamespacedKey keyTag;

    public KeyManager(HypeCasePlugin plugin) {
        this.plugin = plugin;
        this.keyTag = new NamespacedKey(plugin, "crate_key_id");
    }

    public ItemStack createKey(CaseModel crate, int amount) {
        ItemStack item = new ItemStack(Material.TRIPWIRE_HOOK, Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ChatUtil.color("&6&lKLUCZ &8» &e" + crate.getDisplayName()));
            meta.setLore(ChatUtil.color(Arrays.asList(
                    "&7Klucz umozliwia otwarcie skrzynki:",
                    " &8» &e" + crate.getDisplayName(),
                    "",
                    "&aKliknij PPM na skrzynke na spawnie!")));
            meta.addEnchant(Enchantment.LUCK, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            meta.getPersistentDataContainer().set(keyTag, PersistentDataType.STRING, crate.getId());
            item.setItemMeta(meta);
        }
        return item;
    }

    public boolean isKey(ItemStack item, String caseId) {
        if (item == null || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        String id = meta.getPersistentDataContainer().get(keyTag, PersistentDataType.STRING);
        return caseId != null && caseId.equalsIgnoreCase(id);
    }

    public int countKeys(Player player, String caseId) {
        int count = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (isKey(item, caseId)) {
                count += item.getAmount();
            }
        }
        return count;
    }

    public boolean removeKeys(Player player, String caseId, int amount) {
        if (countKeys(player, caseId) < amount) return false;
        int left = amount;
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (isKey(item, caseId)) {
                if (item.getAmount() <= left) {
                    left -= item.getAmount();
                    player.getInventory().setItem(i, null);
                } else {
                    item.setAmount(item.getAmount() - left);
                    left = 0;
                }
                if (left <= 0) break;
            }
        }
        player.updateInventory();
        return true;
    }
}
