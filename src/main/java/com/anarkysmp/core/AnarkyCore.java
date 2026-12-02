package com.anarkysmp.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.OfflinePlayer;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import java.util.HashMap;

public final class AnarkyCore extends JavaPlugin implements Listener {
    private File dataFile;
    private YamlConfiguration data;
    private static final String PREFIX = ChatColor.DARK_GRAY + "[" + ChatColor.GOLD + "ANARKY" + ChatColor.DARK_GRAY + "] " + ChatColor.GRAY;
    private static final String SHOP_TITLE = ChatColor.DARK_GRAY + "✦ " + ChatColor.GOLD + "ANARKY SHOP";
    private static final String AH_TITLE = ChatColor.DARK_GRAY + "✦ " + ChatColor.GOLD + "AUCTION HOUSE";
    private static final String ADMIN_TITLE = ChatColor.DARK_GRAY + "✦ " + ChatColor.RED + "ADMIN MENU";
    private final Map<UUID, UUID> pendingTpa = new HashMap<>();

    @Override public void onEnable() {
        saveDefaultConfig();
        dataFile = new File(getDataFolder(), "data.yml");
        if (!getDataFolder().exists()) getDataFolder().mkdirs();
        data = YamlConfiguration.loadConfiguration(dataFile);
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("AnarkyCore enabled for Anarky SMP!");
        for (Player p : Bukkit.getOnlinePlayers()) updateBoard(p);
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player online : Bukkit.getOnlinePlayers()) updateBoard(online);
        }, 40L, 40L);
    }

    @Override public void onDisable() { saveData(); }

    private void saveData() {
        try { data.save(dataFile); } catch (IOException ex) { getLogger().severe("Could not save data.yml: " + ex.getMessage()); }
    }
    private String key(UUID id) { return "players." + id; }
    private double balance(UUID id) { return data.getDouble(key(id) + ".balance", 500.0); }
    private void setBalance(UUID id, double amount) { data.set(key(id) + ".balance", Math.max(0, amount)); saveData(); }
    private String cash(double amount) { return "$" + String.format(java.util.Locale.US, "%,.2f", amount); }
    private ItemStack item(Material material, String name, String... lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', name));
        List<String> lines = new ArrayList<>();
        for (String line : lore) lines.add(ChatColor.translateAlternateColorCodes('&', line));
        meta.setLore(lines); stack.setItemMeta(meta); return stack;
    }
    private void msg(CommandSender sender, String text) { sender.sendMessage(PREFIX + ChatColor.translateAlternateColorCodes('&', text)); }

    // Configurable vanilla sound cues. Server owners can change these in config.yml.
    private void playCue(Player player, String cue) {
        if (player == null || !player.isOnline() || !getConfig().getBoolean("sounds.enabled", true)) return;
        String soundName = getConfig().getString("sounds." + cue, "ENTITY_EXPERIENCE_ORB_PICKUP");
        try {
            Sound sound = Sound.valueOf(soundName.toUpperCase(java.util.Locale.ROOT));
            float volume = (float) getConfig().getDouble("sounds.volume", 0.8);
            float pitch = (float) getConfig().getDouble("sounds.pitch." + cue, 1.0);
            player.playSound(player.getLocation(), sound, volume, pitch);
        } catch (IllegalArgumentException ex) {
            getLogger().warning("Invalid sound configured for sounds." + cue + ": " + soundName);
        }
    }

    private void playTradeCue(Player first, Player second) {
        playCue(first, "trade-complete");
        playCue(second, "trade-complete");
    }

    private void requestTpa(Player requester, String targetName) {
        Player target = Bukkit.getPlayerExact(targetName);
        if (target == null || target.equals(requester)) { msg(requester, "That player is offline or invalid."); playCue(requester, "error"); return; }
        pendingTpa.put(target.getUniqueId(), requester.getUniqueId());
        msg(requester, "TPA request sent to &e" + target.getName() + "&7.");
        msg(target, "&e" + requester.getName() + " &7wants to teleport to you. Type &a/tpaccept &7or &c/tpdeny&7.");
        playCue(requester, "tpa-request");
        playCue(target, "tpa-request");
        Bukkit.getScheduler().runTaskLater(this, () -> {
            UUID current = pendingTpa.get(target.getUniqueId());
            if (requester.getUniqueId().equals(current)) {
                pendingTpa.remove(target.getUniqueId());
                if (requester.isOnline()) msg(requester, "Your TPA request expired.");
                if (target.isOnline()) msg(target, "The TPA request expired.");
            }
        }, 600L);
    }

    private void answerTpa(Player target, boolean accept) {
        UUID requesterId = pendingTpa.remove(target.getUniqueId());
        if (requesterId == null) { msg(target, "You don't have a pending TPA request."); playCue(target, "error"); return; }
        Player requester = Bukkit.getPlayer(requesterId);
        if (requester == null) { msg(target, "That player is no longer online."); playCue(target, "error"); return; }
        if (!accept) {
            msg(target, "TPA request denied."); msg(requester, "Your TPA request was denied.");
            playCue(target, "error"); playCue(requester, "error"); return;
        }
        requester.teleport(target.getLocation());
        msg(target, "You accepted &e" + requester.getName() + "&7's TPA request.");
        msg(requester, "TPA accepted! You have been teleported.");
        playCue(target, "tpa-complete"); playCue(requester, "tpa-complete");
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmd = command.getName().toLowerCase();
        if (cmd.equals("shop")) { if (sender instanceof Player p) openShop(p); else msg(sender, "Players only."); return true; }
        if (cmd.equals("sell")) { if (!(sender instanceof Player p)) return true; sellHand(p); return true; }
        if (cmd.equals("ah")) {
            if (!(sender instanceof Player p)) { msg(sender, "Players only."); return true; }
            if (args.length == 2 && args[0].equalsIgnoreCase("sell")) {
                double price; try { price = Double.parseDouble(args[1]); } catch (NumberFormatException e) { msg(p, "Use: /ah sell <price>"); return true; }
                listAuction(p, price); return true;
            }
            openAuction(p); return true;
        }
        if (cmd.equals("balance")) {
            if (args.length == 0 && sender instanceof Player p) msg(p, "Your balance: &a" + cash(balance(p.getUniqueId())));
            else if (args.length == 1) { OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]); msg(sender, target.getName() + "'s balance: &a" + cash(balance(target.getUniqueId()))); }
            else msg(sender, "Use: /balance [player]"); return true;
        }
        if (cmd.equals("pay")) {
            if (!(sender instanceof Player p) || args.length != 2) { msg(sender, "Use: /pay <player> <amount>"); return true; }
            Player target = Bukkit.getPlayerExact(args[0]); if (target == null || target.equals(p)) { msg(p, "That player is not online or is invalid."); return true; }
            double amount; try { amount = Double.parseDouble(args[1]); } catch (NumberFormatException e) { msg(p, "Enter a valid amount."); return true; }
            if (!Double.isFinite(amount) || amount <= 0 || amount > balance(p.getUniqueId())) { msg(p, "Invalid amount or insufficient funds."); return true; }
            setBalance(p.getUniqueId(), balance(p.getUniqueId()) - amount); setBalance(target.getUniqueId(), balance(target.getUniqueId()) + amount);
            msg(p, "You paid &a" + cash(amount) + " &7to &e" + target.getName() + "."); msg(target, "You received &a" + cash(amount) + " &7from &e" + p.getName() + "."); playTradeCue(p, target); updateBoard(p); updateBoard(target); return true;
        }
        if (cmd.equals("tpa")) { if (!(sender instanceof Player p) || args.length != 1) { msg(sender, "Use: /tpa <player>"); return true; } requestTpa(p, args[0]); return true; }
        if (cmd.equals("tpaccept")) { if (sender instanceof Player p) answerTpa(p, true); return true; }
        if (cmd.equals("tpdeny")) { if (sender instanceof Player p) answerTpa(p, false); return true; }
        if (cmd.equals("setspawn")) { if (sender instanceof Player p && p.hasPermission("anarky.admin")) { getConfig().set("spawn", p.getLocation()); saveConfig(); msg(p, "Spawn location saved."); } return true; }
        if (cmd.equals("spawn")) { if (!(sender instanceof Player p)) return true; Location loc = getConfig().getLocation("spawn"); if (loc == null) msg(p, "Spawn is not set yet."); else { p.teleport(loc); msg(p, "Teleported to spawn."); } return true; }
        if (cmd.equals("anarkyadmin")) { if (sender instanceof Player p && p.hasPermission("anarky.admin")) openAdmin(p); return true; }
        return false;
    }

    private void openShop(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, SHOP_TITLE);
        inv.setItem(10, item(Material.IRON_INGOT, "&fIron Ingot", "&7Price: &a$25", "&eClick to buy 1"));
        inv.setItem(12, item(Material.GOLD_INGOT, "&6Gold Ingot", "&7Price: &a$60", "&eClick to buy 1"));
        inv.setItem(14, item(Material.DIAMOND, "&bDiamond", "&7Price: &a$250", "&eClick to buy 1"));
        inv.setItem(16, item(Material.GOLDEN_APPLE, "&6Golden Apple", "&7Price: &a$180", "&eClick to buy 1"));
        inv.setItem(22, item(Material.BARRIER, "&cClose", "&7Close this menu")); p.openInventory(inv);
    }
    private void buy(Player p, Material material, double price) {
        if (balance(p.getUniqueId()) < price) { msg(p, "You need " + cash(price) + " to buy this."); return; }
        if (p.getInventory().firstEmpty() == -1) { msg(p, "Your inventory is full."); return; }
        setBalance(p.getUniqueId(), balance(p.getUniqueId()) - price); p.getInventory().addItem(new ItemStack(material)); msg(p, "Purchased " + material.name().toLowerCase().replace('_',' ') + " for &a" + cash(price) + "."); playCue(p, "purchase"); updateBoard(p);
    }
    private void sellHand(Player p) {
        ItemStack hand = p.getInventory().getItemInMainHand(); if (hand.getType().isAir()) { msg(p, "Hold an item in your main hand first."); return; }
        double price = getConfig().getDouble("sell-prices." + hand.getType().name(), 1.0) * hand.getAmount();
        p.getInventory().setItemInMainHand(null); setBalance(p.getUniqueId(), balance(p.getUniqueId()) + price);
        msg(p, "Sold " + hand.getAmount() + "x " + hand.getType().name().toLowerCase().replace('_',' ') + " for &a" + cash(price) + "."); playCue(p, "sell"); updateBoard(p);
    }

    private void listAuction(Player p, double price) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir() || !Double.isFinite(price) || price <= 0) { msg(p, "Hold an item and use /ah sell <price>."); return; }
        String id = UUID.randomUUID().toString(); data.set("auctions." + id + ".item", hand.clone()); data.set("auctions." + id + ".seller", p.getUniqueId().toString()); data.set("auctions." + id + ".price", price);
        p.getInventory().setItemInMainHand(null); saveData(); msg(p, "Listed your item for &a" + cash(price) + "."); playCue(p, "auction-list");
    }
    private void openAuction(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, AH_TITLE);
        ConfigurationSection sec = data.getConfigurationSection("auctions"); int slot = 0;
        if (sec != null) for (String id : sec.getKeys(false)) {
            if (slot >= 45) break;
            ItemStack stack = data.getItemStack("auctions." + id + ".item"); if (stack == null) continue;
            ItemStack display = stack.clone(); ItemMeta meta = display.getItemMeta();
            List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
            lore.add(ChatColor.GRAY + "Price: " + ChatColor.GREEN + cash(data.getDouble("auctions." + id + ".price")));
            lore.add(ChatColor.YELLOW + "Click to purchase"); meta.setLore(lore); display.setItemMeta(meta); inv.setItem(slot++, display);
        }
        inv.setItem(49, item(Material.PAPER, "&eHow to list", "&7Hold an item then use", "&f/ah sell <price>"));
        inv.setItem(53, item(Material.BARRIER, "&cClose")); p.openInventory(inv);
    }
    private void purchaseAuction(Player p, int slot) {
        ConfigurationSection sec = data.getConfigurationSection("auctions"); if (sec == null) return;
        List<String> ids = new ArrayList<>(sec.getKeys(false)); if (slot >= ids.size()) return;
        String id = ids.get(slot); String path = "auctions." + id;
        ItemStack stack = data.getItemStack(path + ".item"); if (stack == null) return;
        double price = data.getDouble(path + ".price");
        if (p.getInventory().firstEmpty() == -1) { msg(p, "Your inventory is full."); return; }
        if (balance(p.getUniqueId()) < price) { msg(p, "You cannot afford this item."); return; }
        UUID seller; try { seller = UUID.fromString(data.getString(path + ".seller")); } catch (Exception ex) { return; }
        if (seller.equals(p.getUniqueId())) { msg(p, "You cannot buy your own listing."); return; }
        setBalance(p.getUniqueId(), balance(p.getUniqueId()) - price); setBalance(seller, balance(seller) + price);
        p.getInventory().addItem(stack); data.set(path, null); saveData(); msg(p, "Purchase complete for &a" + cash(price) + "."); playCue(p, "purchase"); updateBoard(p);
        Player sellerOnline = Bukkit.getPlayer(seller); if (sellerOnline != null) { msg(sellerOnline, "Your auction sold for &a" + cash(price) + "."); playCue(sellerOnline, "auction-sold"); }
        openAuction(p);
    }
    private void openAdmin(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, ADMIN_TITLE);
        inv.setItem(11, item(Material.COMPASS, "&eSet Spawn", "&7Use /setspawn at your location"));
        inv.setItem(13, item(Material.GOLD_INGOT, "&6Economy Info", "&7Use /balance <player>"));
        inv.setItem(15, item(Material.BOOK, "&bPlugin Info", "&7AnarkyCore v1.0.0")); p.openInventory(inv);
    }

    @EventHandler public void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        String title = e.getView().getTitle();
        if (title.equals(SHOP_TITLE)) {
            e.setCancelled(true); if (e.getRawSlot() >= 27) return;
            switch (e.getRawSlot()) { case 10 -> buy(p, Material.IRON_INGOT, 25); case 12 -> buy(p, Material.GOLD_INGOT, 60); case 14 -> buy(p, Material.DIAMOND, 250); case 16 -> buy(p, Material.GOLDEN_APPLE, 180); case 22 -> p.closeInventory(); }
        } else if (title.equals(AH_TITLE)) {
            e.setCancelled(true); if (e.getRawSlot() < 45) purchaseAuction(p, e.getRawSlot()); else if (e.getRawSlot() == 53) p.closeInventory();
        } else if (title.equals(ADMIN_TITLE)) e.setCancelled(true);
    }

    @EventHandler public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer(); e.joinMessage(Component.text("✦ ", NamedTextColor.GOLD).append(Component.text(p.getName() + " joined Anarky SMP", NamedTextColor.GRAY)));
        p.sendTitle(ChatColor.GOLD + "ANARKY SMP", ChatColor.GRAY + "Welcome to the chaos", 10, 55, 15);
        playCue(p, "join");
        if (!data.contains(key(p.getUniqueId()) + ".balance")) setBalance(p.getUniqueId(), 500.0);
        updateBoard(p);
    }
    private void updateBoard(Player p) {
        Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();

        // Minimal black/grey scoreboard with restrained red accents.
        Component title = Component.text("ANARKY ", NamedTextColor.WHITE)
                .append(Component.text("SMP", NamedTextColor.RED));
        Objective obj = board.registerNewObjective("anarky", "dummy", title);
        obj.setDisplaySlot(DisplaySlot.SIDEBAR);

        List<Component> lines = List.of(
                Component.text("✦ ", NamedTextColor.RED).append(Component.text("SURVIVAL", NamedTextColor.GRAY)),
                Component.text("Player  ", NamedTextColor.GRAY).append(Component.text(p.getName(), NamedTextColor.WHITE)),
                Component.text("Balance  ", NamedTextColor.GRAY).append(Component.text("$" + cash(balance(p.getUniqueId())), NamedTextColor.GREEN)),
                Component.text("Kills  ", NamedTextColor.GRAY).append(Component.text(String.valueOf(p.getStatistic(org.bukkit.Statistic.PLAYER_KILLS)), NamedTextColor.WHITE)),
                Component.text("Deaths  ", NamedTextColor.GRAY).append(Component.text(String.valueOf(p.getStatistic(org.bukkit.Statistic.DEATHS)), NamedTextColor.WHITE)),
                Component.text("Online  ", NamedTextColor.GRAY).append(Component.text(Bukkit.getOnlinePlayers().size(), NamedTextColor.WHITE)),
                Component.text(" "),
                Component.text("IP  ", NamedTextColor.RED).append(Component.text("anarkysmp.play.hosting", NamedTextColor.GRAY))
        );

        ChatColor[] codes = ChatColor.values();
        for (int i = 0; i < lines.size(); i++) {
            String entry = codes[i].toString() + ChatColor.RESET;
            Team team = board.registerNewTeam("line" + i);
            team.addEntry(entry);
            team.prefix(lines.get(i));
            obj.getScore(entry).setScore(lines.size() - i);
        }
        p.setScoreboard(board);
    }
}
