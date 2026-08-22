package pl.hypecode.caseplugin.listener;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import pl.hypecode.caseplugin.HypeCasePlugin;
import pl.hypecode.caseplugin.gui.CasePreviewGui;
import pl.hypecode.caseplugin.model.CaseModel;

public class CaseBlockListener implements Listener {
    private final HypeCasePlugin plugin;

    public CaseBlockListener(HypeCasePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK && event.getAction() != Action.LEFT_CLICK_BLOCK) return;
        Block clicked = event.getClickedBlock();
        if (clicked == null) return;

        CaseModel crate = plugin.getCaseManager().getCaseByLocation(clicked.getLocation());
        if (crate != null) {
            event.setCancelled(true);
            Player player = event.getPlayer();
            new CasePreviewGui(plugin, crate).open(player);
        }
    }
}
