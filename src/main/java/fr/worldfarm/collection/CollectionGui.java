package fr.worldfarm.collection;

import fr.worldfarm.collection.CollectionManager.Category;
import fr.worldfarm.collection.CollectionManager.Coll;
import fr.worldfarm.collection.CollectionManager.Mode;
import fr.worldfarm.collection.CollectionManager.Tier;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public final class CollectionGui {
    private static final int[] SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43};
    private static final int BACK = 45;
    private static final int ADD = 49;

    private final CollectionPlugin plugin;
    private final CollectionManager m;
    private final Map<UUID, Consumer<String>> prompts = new ConcurrentHashMap<>();

    public CollectionGui(CollectionPlugin plugin, CollectionManager m) {
        this.plugin = plugin;
        this.m = m;
    }

    // ------------------------------------------------------------ outils

    private static ItemStack item(Material mat, String name, List<String> lore) {
        ItemStack it = new ItemStack(mat);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Text.c(name));
        if (lore != null) meta.lore(lore.stream().map(Text::c).toList());
        meta.addItemFlags(ItemFlag.values());
        it.setItemMeta(meta);
        return it;
    }

    private static void fill(Inventory inv) {
        ItemStack glass = item(Material.BLACK_STAINED_GLASS_PANE, " ", null);
        for (int i = 0; i < inv.getSize(); i++) {
            if (inv.getItem(i) == null) inv.setItem(i, glass);
        }
    }

    private static Material hand(Player p) {
        Material t = p.getInventory().getItemInMainHand().getType();
        return (t.isAir() || !t.isItem()) ? null : t;
    }

    private void msg(Player p, String s) {
        p.sendMessage(Text.c("&6[Collection] &e" + s));
    }

    private void ask(Player p, String question, Consumer<String> handler) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            p.closeInventory();
            msg(p, question);
            p.sendMessage(Text.c("&7Écris &cannuler &7pour annuler."));
            prompts.put(p.getUniqueId(), handler);
        });
    }

    public void cancelPrompt(UUID uuid) {
        prompts.remove(uuid);
    }

    public void onChat(AsyncChatEvent e) {
        Consumer<String> h = prompts.remove(e.getPlayer().getUniqueId());
        if (h == null) return;
        e.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (text.equalsIgnoreCase("annuler")) {
                msg(p, "Action annulée.");
                return;
            }
            h.accept(text);
        });
    }

    private static final List<String> HINT_CATEGORY = List.of(
            "&8&m                    ",
            "&eClic gauche &7: ouvrir",
            "&eClic droit &7: renommer",
            "&eShift + gauche &7: icône = item en main",
            "&eShift + droit &7: supprimer");
    private static final List<String> HINT_COLL = List.of(
            "&8&m                    ",
            "&eClic gauche &7: voir les paliers",
            "&eClic droit &7: renommer",
            "&eShift + gauche &7: icône + cible = item en main",
            "&eA (drop) &7: changer le type de suivi",
            "&eF (échange) &7: définir la cible (item/bloc/mob)",
            "&eShift + droit &7: supprimer");
    private static final List<String> HINT_TIER = List.of(
            "&8&m                    ",
            "&eClic gauche &7: changer l'objectif",
            "&eClic droit &7: ajouter une commande",
            "&eShift + gauche &7: retirer la dernière commande",
            "&eA (drop) &7: vider les commandes",
            "&eF (échange) &7: texte de récompense",
            "&eShift + droit &7: supprimer le palier");

    // ------------------------------------------------------------ menus

    public void openMain(Player p, boolean admin) {
        MenuHolder h = new MenuHolder(MenuHolder.Type.MAIN, admin, null, null);
        Inventory inv = Bukkit.createInventory(h, 54, Text.c(admin ? "&4Collections &8(Admin)" : "&8Collections"));
        h.setInventory(inv);
        int i = 0;
        for (Category c : m.categories.values()) {
            if (i >= SLOTS.length) break;
            int unlocked = 0, total = 0;
            for (Coll q : c.colls.values()) {
                long n = m.getCount(p.getUniqueId(), q.id);
                for (Tier t : q.tiers.values()) {
                    total++;
                    if (n >= t.amount) unlocked++;
                }
            }
            List<String> lore = new ArrayList<>();
            lore.add("&7Collections : &f" + c.colls.size());
            lore.add("&7Paliers : &f" + unlocked + "&7/&f" + total);
            lore.add(Text.bar(total == 0 ? 0 : (double) unlocked / total));
            lore.add("");
            if (admin) lore.addAll(HINT_CATEGORY);
            else lore.add("&8Clique pour ouvrir");
            inv.setItem(SLOTS[i], item(c.icon, c.name, lore));
            h.slotIds.put(SLOTS[i], c.id);
            i++;
        }
        if (admin) {
            inv.setItem(ADD, item(Material.EMERALD, "&a+ Créer une catégorie",
                    List.of("&7Clique puis écris le nom dans le chat", "&7Icône = item tenu en main")));
        }
        fill(inv);
        p.openInventory(inv);
    }

    public void openCategory(Player p, boolean admin, String catId) {
        Category cat = m.categories.get(catId);
        if (cat == null) {
            openMain(p, admin);
            return;
        }
        MenuHolder h = new MenuHolder(MenuHolder.Type.CATEGORY, admin, catId, null);
        Inventory inv = Bukkit.createInventory(h, 54, Text.c((admin ? "&4" : "&8") + "Collections &7» &r" + cat.name));
        h.setInventory(inv);
        int i = 0;
        for (Coll c : cat.colls.values()) {
            if (i >= SLOTS.length) break;
            long n = m.getCount(p.getUniqueId(), c.id);
            int unlocked = 0;
            Tier next = null;
            for (Tier t : c.tiers.values()) {
                if (n >= t.amount) unlocked++;
                else if (next == null) next = t;
            }
            List<String> lore = new ArrayList<>();
            lore.add("&7Progression : &e" + n);
            lore.add("&7Paliers : &f" + unlocked + "&7/&f" + c.tiers.size());
            if (next != null) {
                lore.add("&7Prochain palier : &f" + next.amount);
                lore.add(Text.bar((double) n / next.amount));
            } else if (!c.tiers.isEmpty()) {
                lore.add("&aTous les paliers atteints !");
            }
            if (admin) {
                lore.add("&7Suivi : &f" + c.mode.label + " &8(" + c.target + ")");
                lore.addAll(HINT_COLL);
            } else {
                lore.add("");
                lore.add("&8Clique pour voir les paliers");
            }
            inv.setItem(SLOTS[i], item(c.icon, c.name, lore));
            h.slotIds.put(SLOTS[i], c.id);
            i++;
        }
        inv.setItem(BACK, item(Material.ARROW, "&cRetour", null));
        if (admin) {
            inv.setItem(ADD, item(Material.EMERALD, "&a+ Créer une collection",
                    List.of("&7Clique puis écris le nom dans le chat",
                            "&7Tiens l'item à suivre en main", "&7(suivi : ramassage par défaut)")));
        }
        fill(inv);
        p.openInventory(inv);
    }

    public void openTiers(Player p, boolean admin, String catId, String collId) {
        Coll c = m.findColl(collId);
        if (c == null) {
            openCategory(p, admin, catId);
            return;
        }
        MenuHolder h = new MenuHolder(MenuHolder.Type.TIERS, admin, catId, collId);
        Inventory inv = Bukkit.createInventory(h, 54, Text.c((admin ? "&4" : "&8") + "Paliers &7» &r" + c.name));
        h.setInventory(inv);
        long n = m.getCount(p.getUniqueId(), c.id);
        int i = 0;
        for (Tier t : c.tiers.values()) {
            if (i >= SLOTS.length) break;
            boolean done = m.isClaimed(p.getUniqueId(), c.id, t.amount);
            boolean ready = !done && n >= t.amount;
            Material mat = done ? Material.LIME_CONCRETE : ready ? Material.YELLOW_CONCRETE : Material.RED_CONCRETE;
            String name = done ? "&a✔ Palier " + t.amount : ready ? "&e✦ Palier " + t.amount : "&c✘ Palier " + t.amount;
            List<String> lore = new ArrayList<>();
            lore.add("&7Objectif : &f" + t.amount);
            lore.add(Text.bar((double) n / t.amount));
            lore.add("&7Récompense : " + (t.reward.isEmpty() ? "&8(non définie)" : t.reward));
            if (admin) {
                lore.add("&8Commandes :");
                if (t.commands.isEmpty()) lore.add("&8 - aucune");
                for (String cmd : t.commands) lore.add("&8 - /" + cmd);
                lore.addAll(HINT_TIER);
            } else {
                lore.add("");
                lore.add(done ? "&aDéjà récupérée" : ready ? "&aClique pour récupérer !" : "&cPas encore débloqué");
            }
            inv.setItem(SLOTS[i], item(mat, name, lore));
            h.slotIds.put(SLOTS[i], String.valueOf(t.amount));
            i++;
        }
        inv.setItem(BACK, item(Material.ARROW, "&cRetour", null));
        inv.setItem(4, item(c.icon, c.name, List.of("&7Progression : &e" + n)));
        if (admin) {
            inv.setItem(ADD, item(Material.EMERALD, "&a+ Ajouter un palier",
                    List.of("&7Clique puis écris l'objectif (nombre)")));
        }
        fill(inv);
        p.openInventory(inv);
    }

    // ------------------------------------------------------------ clics

    public void handleClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof MenuHolder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        if (h.admin && !p.hasPermission("collection.admin")) {
            p.closeInventory();
            return;
        }
        int slot = e.getSlot();
        ClickType ct = e.getClick();

        if (slot == BACK && h.type != MenuHolder.Type.MAIN) {
            if (h.type == MenuHolder.Type.CATEGORY) openMain(p, h.admin);
            else openCategory(p, h.admin, h.categoryId);
            return;
        }
        if (slot == ADD && h.admin) {
            handleAdd(p, h);
            return;
        }
        String id = h.slotIds.get(slot);
        if (id == null) return;
        switch (h.type) {
            case MAIN -> clickCategory(p, h, id, ct);
            case CATEGORY -> clickColl(p, h, id, ct);
            case TIERS -> clickTier(p, h, id, ct);
        }
    }

    private void handleAdd(Player p, MenuHolder h) {
        switch (h.type) {
            case MAIN -> ask(p, "Nom de la nouvelle catégorie (couleurs &) :", s -> {
                Material icon = hand(p);
                m.createCategory(s, icon == null ? Material.CHEST : icon);
                openMain(p, true);
            });
            case CATEGORY -> ask(p, "Nom de la nouvelle collection (tiens l'item à suivre en main) :", s -> {
                Category cat = m.categories.get(h.categoryId);
                if (cat == null) return;
                Material icon = hand(p);
                m.createColl(cat, s, icon == null ? Material.STONE : icon);
                openCategory(p, true, h.categoryId);
            });
            case TIERS -> ask(p, "Objectif du palier (nombre entier) :", s -> {
                Coll c = m.findColl(h.collId);
                Integer n = parse(s);
                if (c == null) return;
                if (n == null || c.tiers.containsKey(n)) {
                    msg(p, "&cNombre invalide ou palier déjà existant.");
                } else {
                    c.tiers.put(n, new Tier(n));
                    m.saveStructure();
                }
                openTiers(p, true, h.categoryId, h.collId);
            });
        }
    }

    private static Integer parse(String s) {
        try {
            int n = Integer.parseInt(s.trim());
            return n > 0 ? n : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void clickCategory(Player p, MenuHolder h, String id, ClickType ct) {
        Category c = m.categories.get(id);
        if (c == null) return;
        if (!h.admin) {
            openCategory(p, false, id);
            return;
        }
        switch (ct) {
            case LEFT -> openCategory(p, true, id);
            case RIGHT -> ask(p, "Nouveau nom de la catégorie :", s -> {
                c.name = s;
                m.saveStructure();
                openMain(p, true);
            });
            case SHIFT_LEFT -> {
                Material mat = hand(p);
                if (mat == null) {
                    msg(p, "&cTiens un item en main.");
                    return;
                }
                c.icon = mat;
                m.saveStructure();
                openMain(p, true);
            }
            case SHIFT_RIGHT -> ask(p, "Écris &cCONFIRMER &epour supprimer la catégorie " + c.name + " :", s -> {
                if (s.equalsIgnoreCase("confirmer")) {
                    m.removeCategory(id);
                    msg(p, "Catégorie supprimée.");
                } else {
                    msg(p, "Suppression annulée.");
                }
                openMain(p, true);
            });
            default -> {
            }
        }
    }

    private void clickColl(Player p, MenuHolder h, String id, ClickType ct) {
        Coll c = m.findColl(id);
        if (c == null) return;
        if (!h.admin) {
            openTiers(p, false, h.categoryId, id);
            return;
        }
        switch (ct) {
            case LEFT -> openTiers(p, true, h.categoryId, id);
            case RIGHT -> ask(p, "Nouveau nom de la collection :", s -> {
                c.name = s;
                m.saveStructure();
                openCategory(p, true, h.categoryId);
            });
            case SHIFT_LEFT -> {
                Material mat = hand(p);
                if (mat == null) {
                    msg(p, "&cTiens un item en main.");
                    return;
                }
                c.icon = mat;
                if (c.mode != Mode.KILL) c.target = mat.name();
                m.reindex();
                m.saveStructure();
                openCategory(p, true, h.categoryId);
            }
            case DROP -> {
                c.mode = c.mode.next();
                String t = m.normalizeTarget(c.mode, c.target);
                if (t == null) t = c.mode == Mode.KILL ? "ZOMBIE" : c.icon.name();
                c.target = t;
                m.reindex();
                m.saveStructure();
                openCategory(p, true, h.categoryId);
            }
            case SWAP_OFFHAND -> ask(p, "Cible à suivre (" + c.mode.label + ") : nom d'item, de bloc ou de mob (ex: DIAMOND, ZOMBIE) :", s -> {
                String t = m.normalizeTarget(c.mode, s);
                if (t == null) {
                    msg(p, "&cCible inconnue pour le type " + c.mode.label + ".");
                } else {
                    c.target = t;
                    m.reindex();
                    m.saveStructure();
                }
                openCategory(p, true, h.categoryId);
            });
            case SHIFT_RIGHT -> ask(p, "Écris &cCONFIRMER &epour supprimer la collection " + c.name + " :", s -> {
                if (s.equalsIgnoreCase("confirmer")) {
                    m.removeColl(h.categoryId, id);
                    msg(p, "Collection supprimée.");
                } else {
                    msg(p, "Suppression annulée.");
                }
                openCategory(p, true, h.categoryId);
            });
            default -> {
            }
        }
    }

    private void clickTier(Player p, MenuHolder h, String id, ClickType ct) {
        Coll c = m.findColl(h.collId);
        Integer amount = parse(id);
        if (c == null || amount == null) return;
        Tier t = c.tiers.get(amount);
        if (t == null) return;

        if (!h.admin) {
            if (m.isClaimed(p.getUniqueId(), c.id, t.amount)) {
                msg(p, "&cTu as déjà récupéré ce palier.");
            } else if (m.getCount(p.getUniqueId(), c.id) < t.amount) {
                msg(p, "&cCe palier n'est pas encore débloqué.");
            } else {
                m.markClaimed(p.getUniqueId(), c.id, t.amount);
                for (String cmd : t.commands) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", p.getName()));
                }
                msg(p, "&aPalier &e" + t.amount + " &arécupéré !");
                p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
                openTiers(p, false, h.categoryId, h.collId);
            }
            return;
        }

        switch (ct) {
            case LEFT -> ask(p, "Nouvel objectif du palier " + t.amount + " :", s -> {
                Integer n = parse(s);
                if (n == null || (n != t.amount && c.tiers.containsKey(n))) {
                    msg(p, "&cNombre invalide ou palier déjà existant.");
                } else {
                    c.tiers.remove(t.amount);
                    t.amount = n;
                    c.tiers.put(n, t);
                    m.saveStructure();
                }
                openTiers(p, true, h.categoryId, h.collId);
            });
            case RIGHT -> ask(p, "Commande de récompense (sans /, %player% = joueur) :", s -> {
                t.commands.add(s.startsWith("/") ? s.substring(1) : s);
                m.saveStructure();
                openTiers(p, true, h.categoryId, h.collId);
            });
            case SHIFT_LEFT -> {
                if (!t.commands.isEmpty()) t.commands.remove(t.commands.size() - 1);
                m.saveStructure();
                openTiers(p, true, h.categoryId, h.collId);
            }
            case DROP -> {
                t.commands.clear();
                m.saveStructure();
                openTiers(p, true, h.categoryId, h.collId);
            }
            case SWAP_OFFHAND -> ask(p, "Texte de récompense affiché (couleurs &) :", s -> {
                t.reward = s;
                m.saveStructure();
                openTiers(p, true, h.categoryId, h.collId);
            });
            case SHIFT_RIGHT -> {
                c.tiers.remove(t.amount);
                m.saveStructure();
                openTiers(p, true, h.categoryId, h.collId);
            }
            default -> {
            }
        }
    }
}
