package fr.worldfarm.collection;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;

public final class MenuHolder implements InventoryHolder {
    public enum Type { MAIN, CATEGORY, TIERS }

    public final Type type;
    public final boolean admin;
    public final String categoryId;
    public final String collId;
    /** slot -> id (categorie, collection ou montant du palier) */
    public final Map<Integer, String> slotIds = new HashMap<>();
    private Inventory inventory;

    public MenuHolder(Type type, boolean admin, String categoryId, String collId) {
        this.type = type;
        this.admin = admin;
        this.categoryId = categoryId;
        this.collId = collId;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
