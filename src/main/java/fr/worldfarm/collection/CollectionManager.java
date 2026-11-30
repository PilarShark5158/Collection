package fr.worldfarm.collection;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.text.Normalizer;
import java.util.*;
import java.util.function.Predicate;

public final class CollectionManager {

    public enum Mode {
        PICKUP("Ramassage"), BREAK("Casse de blocs"), KILL("Kills de mobs");

        public final String label;

        Mode(String label) { this.label = label; }

        public Mode next() { return values()[(ordinal() + 1) % values().length]; }
    }

    public static final class Tier {
        public int amount;
        public String reward = "";
        public final List<String> commands = new ArrayList<>();

        public Tier(int amount) { this.amount = amount; }
    }

    public static final class Coll {
        public final String id;
        public String name;
        public Material icon;
        public Mode mode = Mode.PICKUP;
        public String target;
        public final TreeMap<Integer, Tier> tiers = new TreeMap<>();

        public Coll(String id, String name, Material icon) {
            this.id = id;
            this.name = name;
            this.icon = icon;
            this.target = icon.name();
        }
    }

    public static final class Category {
        public final String id;
        public String name;
        public Material icon;
        public final LinkedHashMap<String, Coll> colls = new LinkedHashMap<>();

        public Category(String id, String name, Material icon) {
            this.id = id;
            this.name = name;
            this.icon = icon;
        }
    }

    private final CollectionPlugin plugin;
    public final LinkedHashMap<String, Category> categories = new LinkedHashMap<>();
    private final Map<String, List<Coll>> index = new HashMap<>();
    private final Map<UUID, Map<String, Long>> counts = new HashMap<>();
    private final Map<UUID, Set<String>> claimed = new HashMap<>();
    private boolean dirty;

    public CollectionManager(CollectionPlugin plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------------- chargement

    public void load() {
        plugin.getDataFolder().mkdirs();
        File f = new File(plugin.getDataFolder(), "collections.yml");
        if (!f.exists()) plugin.saveResource("collections.yml", false);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);

        categories.clear();
        ConfigurationSection cs = y.getConfigurationSection("categories");
        if (cs != null) {
            for (String cid : cs.getKeys(false)) {
                ConfigurationSection s = cs.getConfigurationSection(cid);
                if (s == null) continue;
                Category cat = new Category(cid, s.getString("name", "&f" + cid), mat(s.getString("icon"), Material.CHEST));
                ConfigurationSection colls = s.getConfigurationSection("collections");
                if (colls != null) {
                    for (String id : colls.getKeys(false)) {
                        ConfigurationSection q = colls.getConfigurationSection(id);
                        if (q == null) continue;
                        Coll c = new Coll(id, q.getString("name", "&f" + id), mat(q.getString("icon"), Material.STONE));
                        try {
                            c.mode = Mode.valueOf(q.getString("mode", "PICKUP").toUpperCase(Locale.ROOT));
                        } catch (IllegalArgumentException ignored) {
                        }
                        c.target = q.getString("target", c.icon.name()).toUpperCase(Locale.ROOT);
                        ConfigurationSection ts = q.getConfigurationSection("tiers");
                        if (ts != null) {
                            for (String k : ts.getKeys(false)) {
                                int amount;
                                try {
                                    amount = Integer.parseInt(k);
                                } catch (NumberFormatException e) {
                                    continue;
                                }
                                Tier t = new Tier(amount);
                                t.reward = ts.getString(k + ".reward", "");
                                t.commands.addAll(ts.getStringList(k + ".commands"));
                                c.tiers.put(amount, t);
                            }
                        }
                        cat.colls.put(id, c);
                    }
                }
                categories.put(cid, cat);
            }
        }
        reindex();

        counts.clear();
        claimed.clear();
        File pf = new File(plugin.getDataFolder(), "players.yml");
        if (pf.exists()) {
            YamlConfiguration py = YamlConfiguration.loadConfiguration(pf);
            for (String key : py.getKeys(false)) {
                UUID uuid;
                try {
                    uuid = UUID.fromString(key);
                } catch (IllegalArgumentException e) {
                    continue;
                }
                ConfigurationSection cnt = py.getConfigurationSection(key + ".counts");
                if (cnt != null) {
                    Map<String, Long> map = new HashMap<>();
                    for (String id : cnt.getKeys(false)) map.put(id, cnt.getLong(id));
                    counts.put(uuid, map);
                }
                claimed.put(uuid, new HashSet<>(py.getStringList(key + ".claimed")));
            }
        }
        dirty = false;
    }

    private static Material mat(String name, Material def) {
        if (name == null) return def;
        Material m = Material.matchMaterial(name);
        return (m == null || !m.isItem() || m.isAir()) ? def : m;
    }

    // ---------------------------------------------------------------- sauvegarde

    public void saveAll() {
        saveStructure();
        savePlayers();
    }

    public void saveIfDirty() {
        if (dirty) savePlayers();
    }

    public void saveStructure() {
        YamlConfiguration y = new YamlConfiguration();
        for (Category cat : categories.values()) {
            String base = "categories." + cat.id;
            y.set(base + ".name", cat.name);
            y.set(base + ".icon", cat.icon.name());
            for (Coll c : cat.colls.values()) {
                String cb = base + ".collections." + c.id;
                y.set(cb + ".name", c.name);
                y.set(cb + ".icon", c.icon.name());
                y.set(cb + ".mode", c.mode.name());
                y.set(cb + ".target", c.target);
                for (Tier t : c.tiers.values()) {
                    String tb = cb + ".tiers." + t.amount;
                    y.set(tb + ".reward", t.reward);
                    y.set(tb + ".commands", t.commands);
                }
            }
        }
        try {
            y.save(new File(plugin.getDataFolder(), "collections.yml"));
        } catch (IOException e) {
            plugin.getLogger().severe("Impossible de sauvegarder collections.yml : " + e.getMessage());
        }
    }

    public void savePlayers() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, Map<String, Long>> e : counts.entrySet()) {
            for (Map.Entry<String, Long> c : e.getValue().entrySet()) {
                y.set(e.getKey() + ".counts." + c.getKey(), c.getValue());
            }
        }
        for (Map.Entry<UUID, Set<String>> e : claimed.entrySet()) {
            y.set(e.getKey() + ".claimed", new ArrayList<>(e.getValue()));
        }
        try {
            y.save(new File(plugin.getDataFolder(), "players.yml"));
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().severe("Impossible de sauvegarder players.yml : " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- structure

    public void reindex() {
        index.clear();
        for (Category cat : categories.values()) {
            for (Coll c : cat.colls.values()) {
                index.computeIfAbsent(c.mode.name() + ":" + c.target.toUpperCase(Locale.ROOT), k -> new ArrayList<>()).add(c);
            }
        }
    }

    public Coll findColl(String id) {
        for (Category cat : categories.values()) {
            Coll c = cat.colls.get(id);
            if (c != null) return c;
        }
        return null;
    }

    private String uniqueId(String name, Predicate<String> taken) {
        String base = Normalizer.normalize(Text.strip(name), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (base.isEmpty()) base = "element";
        String id = base;
        int n = 2;
        while (taken.test(id)) id = base + "-" + n++;
        return id;
    }

    public Category createCategory(String name, Material icon) {
        String id = uniqueId(name, categories::containsKey);
        Category c = new Category(id, name, icon);
        categories.put(id, c);
        saveStructure();
        return c;
    }

    public Coll createColl(Category cat, String name, Material icon) {
        String id = uniqueId(name, s -> findColl(s) != null);
        Coll c = new Coll(id, name, icon);
        cat.colls.put(id, c);
        reindex();
        saveStructure();
        return c;
    }

    public void removeCategory(String id) {
        categories.remove(id);
        reindex();
        saveStructure();
    }

    public void removeColl(String catId, String id) {
        Category cat = categories.get(catId);
        if (cat != null) cat.colls.remove(id);
        reindex();
        saveStructure();
    }

    public String normalizeTarget(Mode mode, String raw) {
        String s = raw.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
        if (mode == Mode.KILL) {
            try {
                return EntityType.valueOf(s).name();
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
        Material m = Material.matchMaterial(s);
        return m == null ? null : m.name();
    }

    // ---------------------------------------------------------------- donnees joueurs

    public long getCount(UUID uuid, String collId) {
        Map<String, Long> m = counts.get(uuid);
        return m == null ? 0L : m.getOrDefault(collId, 0L);
    }

    public void setCount(UUID uuid, String collId, long value) {
        counts.computeIfAbsent(uuid, k -> new HashMap<>()).put(collId, Math.max(0, value));
        dirty = true;
    }

    public void reset(UUID uuid, String collId) {
        if (collId == null) {
            counts.remove(uuid);
            claimed.remove(uuid);
        } else {
            Map<String, Long> m = counts.get(uuid);
            if (m != null) m.remove(collId);
            Set<String> set = claimed.get(uuid);
            if (set != null) set.removeIf(s -> s.startsWith(collId + ":"));
        }
        dirty = true;
    }

    public boolean isClaimed(UUID uuid, String collId, int amount) {
        Set<String> set = claimed.get(uuid);
        return set != null && set.contains(collId + ":" + amount);
    }

    public void markClaimed(UUID uuid, String collId, int amount) {
        claimed.computeIfAbsent(uuid, k -> new HashSet<>()).add(collId + ":" + amount);
        dirty = true;
    }

    public void add(Player p, Mode mode, String target, int amount) {
        List<Coll> list = index.get(mode.name() + ":" + target.toUpperCase(Locale.ROOT));
        if (list == null) return;
        Map<String, Long> m = counts.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>());
        for (Coll c : list) {
            long before = m.getOrDefault(c.id, 0L);
            long after = before + amount;
            m.put(c.id, after);
            dirty = true;
            for (Tier t : c.tiers.values()) {
                if (before < t.amount && after >= t.amount) {
                    p.sendMessage(Text.c("&6[Collection] &7Palier &e" + t.amount + " &7atteint pour " + c.name
                            + "&7 ! &a/collection &7pour récupérer ta récompense."));
                }
            }
        }
    }
}
