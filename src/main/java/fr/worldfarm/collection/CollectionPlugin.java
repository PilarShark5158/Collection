package fr.worldfarm.collection;

import org.bukkit.plugin.java.JavaPlugin;

public final class CollectionPlugin extends JavaPlugin {
    private CollectionManager manager;
    private CollectionGui gui;

    @Override
    public void onEnable() {
        manager = new CollectionManager(this);
        manager.load();
        gui = new CollectionGui(this, manager);

        getServer().getPluginManager().registerEvents(new CollectionListener(this, manager, gui), this);

        CollectionCommand user = new CollectionCommand(this, false);
        CollectionCommand admin = new CollectionCommand(this, true);
        getCommand("collection").setExecutor(user);
        getCommand("collection").setTabCompleter(user);
        getCommand("collectionadmin").setExecutor(admin);
        getCommand("collectionadmin").setTabCompleter(admin);

        // sauvegarde auto toutes les 5 minutes
        getServer().getScheduler().runTaskTimer(this, () -> manager.saveIfDirty(), 6000L, 6000L);
    }

    @Override
    public void onDisable() {
        if (manager != null) manager.saveAll();
    }

    public CollectionManager manager() { return manager; }

    public CollectionGui gui() { return gui; }
}
