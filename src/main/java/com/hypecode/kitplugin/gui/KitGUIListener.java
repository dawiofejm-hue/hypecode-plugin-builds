package com.hypecode.kitplugin.gui;

import com.hypecode.kitplugin.KitPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.event.Listener;
import org.bukkit.event.EventHandler;
import org.bukkit.event.inventory.InventoryClickEvent;

public class KitGUIListener implements Listener {

    private final KitPlugin plugin;

    public KitGUIListener(KitPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        // Sprawdzamy, czy gracz kliknął w nasze GUI, porównując jego tytuł. 
        // Tytuły ekwipunków są teraz Componentami Adventure. Najprostszym sposobem na porównanie
        // Componentów jest przekonwertowanie ich na tekst i porównanie stringów, 
        // lub bezpośrednie porównanie Componentów, jeśli są identyczne (co jest rzadsze).
        // Użyjemy PlainTextComponentSerializer, aby uzyskać czysty tekst z komponentu tytułu.
        if (PlainTextComponentSerializer.plainText().serialize(event.getView().title()).equals("Wybierz Kit")) {
            event.setCancelled(true); // Zapobiegaj zabieraniu przedmiotów z GUI
            // Tutaj zaimplementuj logikę dawania kitu na podstawie event.getCurrentItem()
        }
    }
}