package fr.worldfarm.collection;

import fr.worldfarm.collection.CollectionManager.Coll;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class CollectionCommand implements CommandExecutor, TabCompleter {
    private final CollectionPlugin plugin;
    private final boolean admin;

    public CollectionCommand(CollectionPlugin plugin, boolean admin) {
        this.plugin = plugin;
        this.admin = admin;
    }

    private static void send(CommandSender s, String msg) {
        s.sendMessage(Text.c("&6[Collection] &e" + msg));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (admin && !sender.hasPermission("collection.admin")) {
            send(sender, "&cTu n'as pas la permission.");
            return true;
        }
        CollectionManager m = plugin.manager();

        if (!admin || args.length == 0) {
            if (!(sender instanceof Player p)) {
                send(sender, "Commande réservée aux joueurs.");
                return true;
            }
            plugin.gui().openMain(p, admin);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> {
                m.savePlayers();
                m.load();
                send(sender, "&aConfiguration rechargée.");
            }
            case "set" -> {
                if (args.length < 4) {
                    send(sender, "&cUsage : /collectionadmin set <joueur> <collection> <nombre>");
                    return true;
                }
                OfflinePlayer t = target(args[1]);
                Coll c = m.findColl(args[2]);
                if (t == null || c == null) {
                    send(sender, "&cJoueur ou collection introuvable.");
                    return true;
                }
                try {
                    m.setCount(t.getUniqueId(), c.id, Long.parseLong(args[3]));
                    send(sender, "&a" + t.getName() + " : " + c.id + " = " + args[3]);
                } catch (NumberFormatException e) {
                    send(sender, "&cNombre invalide.");
                }
            }
            case "reset" -> {
                if (args.length < 2) {
                    send(sender, "&cUsage : /collectionadmin reset <joueur> [collection]");
                    return true;
                }
                OfflinePlayer t = target(args[1]);
                if (t == null) {
                    send(sender, "&cJoueur introuvable.");
                    return true;
                }
                String id = args.length >= 3 ? args[2] : null;
                if (id != null && m.findColl(id) == null) {
                    send(sender, "&cCollection introuvable.");
                    return true;
                }
                m.reset(t.getUniqueId(), id);
                send(sender, "&aProgression réinitialisée pour " + t.getName() + ".");
            }
            default -> send(sender, "&cUsage : /collectionadmin [reload|set|reset]");
        }
        return true;
    }

    private static OfflinePlayer target(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        return Bukkit.getOfflinePlayerIfCached(name);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (!admin || !sender.hasPermission("collection.admin")) return out;
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        if (args.length == 1) {
            out.addAll(List.of("reload", "set", "reset"));
        } else if (args.length == 2) {
            Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        } else if (args.length == 3 && (args[0].equalsIgnoreCase("set") || args[0].equalsIgnoreCase("reset"))) {
            plugin.manager().categories.values().forEach(cat -> out.addAll(cat.colls.keySet()));
        }
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
