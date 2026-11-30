package fr.worldfarm.collection;

import fr.worldfarm.collection.CollectionManager.Mode;
import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.GameMode;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

public final class CollectionListener implements Listener {
    private final CollectionPlugin plugin;
    private final CollectionManager m;
    private final CollectionGui gui;

    public CollectionListener(CollectionPlugin plugin, CollectionManager m, CollectionGui gui) {
        this.plugin = plugin;
        this.m = m;
        this.gui = gui;
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return;
        Item item = e.getItem();
        // evite de compter les items que le joueur a lui-meme jetes
        if (p.getUniqueId().equals(item.getThrower())) return;
        ItemStack st = item.getItemStack();
        m.add(p, Mode.PICKUP, st.getType().name(), st.getAmount());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE) return;
        m.add(p, Mode.BREAK, e.getBlock().getType().name(), 1);
    }

    @EventHandler
    public void onKill(EntityDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer == null || e.getEntity() instanceof Player) return;
        m.add(killer, Mode.KILL, e.getEntityType().name(), 1);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        gui.handleClick(e);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof MenuHolder) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        gui.onChat(e);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        gui.cancelPrompt(e.getPlayer().getUniqueId());
    }
}
