package pl.firestar.klanyplus;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import pl.firestar.eventowki.EventowkiPlugin;
import pl.firestar.klany.FirestarKlany;
import pl.firestar.klany.Klan;
import pl.firestar.klany.KlanManager;
import pl.firestar.klany.Text;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

public class Plus extends JavaPlugin implements Listener {

    // ================= STALE =================
    static final LegacyComponentSerializer LS = LegacyComponentSerializer.legacyAmpersand();
    static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    static final String FROM = "abcdefghijklmnopqrstuvwxyz";
    static final String TO = "\u1d00\u0299\u1d04\u1d05\u1d07\ua730\u0262\u029c\u026a\u1d0a\u1d0b\u029f\u1d0d\u0274\u1d0f\u1d18\u01eb\u0280\ua731\u1d1b\u1d1c\u1d20\u1d21x\u028f\u1d22";

    enum T { MAIN, MEMBERS, LOGS, RECR, RECRLIST, PRESTIGE, BONUS, PERMS }

    enum Perm {
        ZAPRASZANIE("Zapraszanie graczy", Material.PAPER),
        WYRZUCANIE("Wyrzucanie graczy", Material.IRON_BOOTS),
        REKRUTACJA("Zarządzanie rekrutacją", Material.OAK_SIGN),
        WYPLATA("Wypłata ze skarbca", Material.GOLD_INGOT),
        WYMIANA("Wymiana odłamków na EXP", Material.PRISMARINE_SHARD),
        BONUSY("Kupowanie bonusów", Material.LIME_DYE),
        EVENT("Zapis na event", Material.ENDER_EYE);
        final String nazwa; final Material ikona;
        Perm(String n, Material m) { nazwa = n; ikona = m; }
    }

    enum Misja {
        ZABIJAJ_GRACZY("Zabijaj graczy", 3),
        WYKOPUJ_RUDY("Wykopuj rudy", 32),
        ZABIJAJ_POTWORY("Zabijaj potwory", 40);
        final String nazwa; final int cel;
        Misja(String n, int c) { nazwa = n; cel = c; }
    }

    // id, nazwa, material, efekt, poziom(0=I), koszt monet, godzin
    record Bonus(String id, String nazwa, Material mat, String efekt, int amp, int koszt, int godzin) {}
    static final List<Bonus> BONUSY = List.of(
            new Bonus("szybkosc", "Szybkość I", Material.SUGAR, "speed", 0, 1, 24),
            new Bonus("pospiech", "Pośpiech I", Material.GOLDEN_PICKAXE, "haste", 0, 1, 24),
            new Bonus("ogien", "Odporność na ogień", Material.MAGMA_CREAM, "fire_resistance", 0, 1, 24)
    );

    static class H implements InventoryHolder {
        final T t; final String tag; Inventory inv;
        final Map<Integer, UUID> slotUuid = new HashMap<>();
        final Map<Integer, String> slotTag = new HashMap<>();
        H(T t, String tag) { this.t = t; this.tag = tag; }
        @Override public Inventory getInventory() { return inv; }
    }

    // ================= STAN =================
    FirestarKlany fk;
    EventowkiPlugin ev;
    File df;
    YamlConfiguration d;
    boolean dirty;
    ZoneId zone;
    final Map<UUID, Integer> sortuj = new HashMap<>();
    final Map<UUID, Set<UUID>> zabici = new HashMap<>();

    KlanManager m() { return fk.manager(); }

    // ================= START =================
    @Override
    public void onEnable() {
        saveDefaultConfig();
        fk = (FirestarKlany) Bukkit.getPluginManager().getPlugin("FirestarKlany");
        ev = (EventowkiPlugin) Bukkit.getPluginManager().getPlugin("EventowkiFS");
        zone = ZoneId.of(getConfig().getString("strefa-czasowa", "Europe/Warsaw"));
        df = new File(getDataFolder(), "data.yml");
        d = YamlConfiguration.loadConfiguration(df);
        Bukkit.getPluginManager().registerEvents(this, this);
        if (!d.contains("mission.type")) startMisja();
        // co 30s: rollover misji, wygasanie rekrutacji, zapis
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            long now = System.currentTimeMillis();
            if (now >= d.getLong("mission.end", 0)) { koniecMisji(); startMisja(); }
            for (Klan k : m().wszystkie()) {
                long w = d.getLong(p(k, "recrExpire"), 0);
                if (k.rekrutacjaOtwarta() && w > 0 && now >= w) {
                    k.setRekrutacja(false); m().oznacz(); m().log(k, "Rekrutacja wygasła.");
                }
            }
            if (dirty) zapisz();
        }, 600L, 600L);
        // co 5s: bonusy klanowe
        Bukkit.getScheduler().runTaskTimer(this, this::efekty, 100L, 100L);
        getLogger().info("FirestarKlanyPlus wlaczony.");
    }

    @Override
    public void onDisable() { zapisz(); }

    void zapisz() {
        try { d.save(df); dirty = false; } catch (IOException e) { getLogger().warning("Nie zapisano data.yml: " + e.getMessage()); }
    }

    // ================= HELPERY TEKSTU =================
    String sc(String s) {
        if (!getConfig().getBoolean("male-litery", true)) return s;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '&' && i + 1 < s.length()) { b.append(ch).append(s.charAt(++i)); continue; }
            int ix = FROM.indexOf(Character.toLowerCase(ch));
            b.append(ix >= 0 ? TO.charAt(ix) : ch);
        }
        return b.toString();
    }

    static Component c(String s) { return LS.deserialize(s).decoration(TextDecoration.ITALIC, false); }

    ItemStack item(Material mat, String name, String... lore) {
        ItemStack it = new ItemStack(mat);
        ItemMeta im = it.getItemMeta();
        im.displayName(c(name));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(c(s));
        im.lore(l);
        im.addItemFlags(org.bukkit.inventory.ItemFlag.values());
        it.setItemMeta(im);
        return it;
    }

    ItemStack szyba(Material mat) {
        ItemStack it = new ItemStack(mat);
        ItemMeta im = it.getItemMeta();
        im.displayName(Component.text(" "));
        it.setItemMeta(im);
        return it;
    }

    void ramka(Inventory inv) {
        int rows = inv.getSize() / 9;
        for (int s = 0; s < inv.getSize(); s++) {
            int r = s / 9, col = s % 9;
            boolean border = r == 0 || r == rows - 1 || col == 0 || col == 8;
            if (!border) { inv.setItem(s, szyba(Material.GRAY_STAINED_GLASS_PANE)); continue; }
            boolean corner = (r == 0 || r == rows - 1) && (col == 0 || col == 8);
            boolean next = (r == 0 || r == rows - 1) ? (col == 1 || col == 7) : (r == 1 || r == rows - 2);
            inv.setItem(s, szyba(corner ? Material.YELLOW_STAINED_GLASS_PANE
                    : next ? Material.BROWN_STAINED_GLASS_PANE : Material.LIGHT_GRAY_STAINED_GLASS_PANE));
        }
    }

    Inventory nowe(Player p, T t, String tag, int size, String title) {
        H h = new H(t, tag);
        Inventory inv = Bukkit.createInventory(h, size, c(sc(title)));
        h.inv = inv;
        ramka(inv);
        return inv;
    }

    String bar(int pct) {
        int g = Math.round(pct / 100f * 20);
        return "&8(&a" + "|".repeat(g) + "&c" + "|".repeat(20 - g) + "&8)";
    }

    String dur(long ms) {
        long s = Math.max(0, ms / 1000), h = s / 3600, mi = (s % 3600) / 60, se = s % 60;
        return h > 0 ? h + "h, " + mi + "min" : mi + "min, " + se + "s";
    }

    String dataTxt(long ms) { return FMT.format(Instant.ofEpochMilli(ms).atZone(zone)); }

    // ================= DANE =================
    String p(Klan k, String key) { return "clans." + k.tag() + "." + key; }

    int shards(Klan k) { return d.getInt(p(k, "shards"), 0); }
    int level(Klan k) { return d.getInt(p(k, "level"), 1); }
    int exp(Klan k) { return d.getInt(p(k, "exp"), 0); }
    int need(int lvl) { return getConfig().getInt("prestiz.exp-bazowe", 25) + (lvl - 1) * getConfig().getInt("prestiz.exp-przyrost", 5); }
    int coins(UUID u) { return d.getInt("players." + u + ".coins", 0); }

    void set(String path, Object v) { d.set(path, v); dirty = true; }

    void addExp(Klan k, int amt) {
        int lvl = level(k), e = exp(k) + amt, max = getConfig().getInt("prestiz.max", 75);
        while (lvl < max && e >= need(lvl)) { e -= need(lvl); lvl++; }
        set(p(k, "level"), lvl); set(p(k, "exp"), e);
    }

    boolean can(Klan k, UUID u, Perm pm) {
        if (k.czyWlasciciel(u)) return true;
        String r = k.czyZastepca(u) ? "deputy" : "member";
        return d.getBoolean(p(k, "perms." + r + "." + pm.name()), k.czyZastepca(u));
    }

    String shardId() { return getConfig().getString("skarbiec.item-id", "smoczy_odlamek"); }

    int setLevel(Player pl) {
        String ph = getConfig().getString("poziom-seta-placeholder", "");
        if (ph == null || ph.isEmpty()) return 1;
        try {
            Class<?> c = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
            String out = (String) c.getMethod("setPlaceholders", OfflinePlayer.class, String.class).invoke(null, pl, ph);
            return Integer.parseInt(out.replaceAll("[^0-9]", ""));
        } catch (Throwable t) { return 1; }
    }

    void msg(Player p, String s) { Text.send(p, s); }

    Klan kl(Player p) { return m().klanGracza(p.getUniqueId()); }

    // ================= KOMENDY /klan =================
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCmd(PlayerCommandPreprocessEvent e) {
        String[] a = e.getMessage().trim().split("\\s+");
        String base = a[0].toLowerCase(Locale.ROOT);
        if (!(base.equals("/klan") || base.equals("/klany") || base.equals("/clan"))) return;
        Player p = e.getPlayer();
        String sub = a.length > 1 ? a[1].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "", "panel", "menu" -> { e.setCancelled(true); Klan k = kl(p); if (k == null) msg(p, "&cNie należysz do żadnego klanu."); else main(p, k); }
            case "wplac" -> { e.setCancelled(true); wplac(p, a.length > 2 ? a[2] : "all"); }
            case "wyplac" -> { e.setCancelled(true); wyplac(p, a.length > 2 ? a[2] : "1"); }
            case "rekrutacje" -> { e.setCancelled(true); listaRekrutacji(p); }
            default -> { }
        }
    }

    void wplac(Player p, String arg) {
        Klan k = kl(p);
        if (k == null) { msg(p, "&cNie należysz do żadnego klanu."); return; }
        int want = arg.equalsIgnoreCase("all") ? Integer.MAX_VALUE : parse(arg);
        if (want <= 0) { msg(p, "&cUżycie: &6/klan wplac [ilość|all]"); return; }
        int taken = 0;
        ItemStack[] inv = p.getInventory().getContents();
        for (int i = 0; i < inv.length && taken < want; i++) {
            ItemStack s = inv[i];
            if (s == null || !shardId().equals(ev.items().idOf(s))) continue;
            int t = Math.min(s.getAmount(), want - taken);
            taken += t;
            if (t >= s.getAmount()) p.getInventory().setItem(i, null); else s.setAmount(s.getAmount() - t);
        }
        if (taken == 0) { msg(p, "&cNie masz smoczych odłamków w ekwipunku."); return; }
        set(p(k, "shards"), shards(k) + taken);
        m().log(k, p.getName() + " wpłacił " + taken + " smoczych odłamków do skarbca");
        m().wyslij(k, "&d" + p.getName() + " &7wpłacił &d" + taken + " &7smoczych odłamków do skarbca klanu.");
    }

    void wyplac(Player p, String arg) {
        Klan k = kl(p);
        if (k == null) { msg(p, "&cNie należysz do żadnego klanu."); return; }
        if (!can(k, p.getUniqueId(), Perm.WYPLATA)) { msg(p, "&cBrak uprawnień do wypłaty ze skarbca."); return; }
        int n = parse(arg);
        if (n <= 0 || n > 64) { msg(p, "&cUżycie: &6/klan wyplac <1-64>"); return; }
        if (shards(k) < n) { msg(p, "&cW skarbcu jest tylko &d" + shards(k) + " &codłamków."); return; }
        ItemStack st = ev.items().create(shardId(), n);
        if (st == null) { msg(p, "&cNie znaleziono itemu eventówki w EventowkiFS."); return; }
        set(p(k, "shards"), shards(k) - n);
        for (ItemStack left : p.getInventory().addItem(st).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
        m().log(k, p.getName() + " wypłacił " + n + " smoczych odłamków ze skarbca");
        msg(p, "&7Wypłacono &d" + n + " &7odłamków.");
    }

    static int parse(String s) { try { return Integer.parseInt(s); } catch (Exception e) { return -1; } }

    // ================= MENU GLOWNE =================
    void main(Player p, Klan k) {
        Inventory inv = nowe(p, T.MAIN, k.tag(), 27, "Klan " + k.tag());
        long ch = d.getLong(p(k, "event"), 0);
        inv.setItem(10, item(Material.ENDER_EYE, "&d&l" + sc("Zapis na event"), "",
                ch > 0 ? "&8✕ &7Kanał eventowy klanu: &e#" + ch : "&8✕ &7Kanał eventowy: &cbrak", "",
                "&eKliknij &f🖱 &eaby wylosować kanał eventowy", "&edla Twojego klanu!"));
        inv.setItem(11, item(Material.GOLD_BLOCK, "&6&l" + sc("Skarbiec"),
                "&8✕ &5&lSMOCZE ODŁAMKI&8: &dx" + shards(k), "",
                "&8✕ &7Aby wpłacić użyj &e/klan wplac", "&8✕ &7Aby wypłacić użyj &e/klan wyplac"));
        inv.setItem(12, item(Material.PLAYER_HEAD, "&6&l" + sc("Członkowie"),
                "&8✕ &7Liczba członków: &f" + k.czlonkowie().size(), "", "&eKliknij &f🖱 &eaby wyświetlić"));
        inv.setItem(13, item(Material.BOOK, "&6&l" + sc("Logi klanu"), "", "&eKliknij &f🖱 &eaby wyświetlić logi"));
        inv.setItem(14, item(Material.OAK_SIGN, "&6&l" + sc("Rekrutacja"),
                "&8✕ &7Status: " + (k.rekrutacjaOtwarta() ? "&aOtwarta" : "&cZamknięta"),
                "&8✕ &7Wygasa: &f" + (k.rekrutacjaOtwarta() && d.getLong(p(k, "recrExpire"), 0) > 0 ? dataTxt(d.getLong(p(k, "recrExpire"))) : "-"),
                "", "&eKliknij &f🖱 &eaby zarządzać rekrutacją!"));
        inv.setItem(15, item(Material.NETHER_STAR, "&6&l" + sc("Prestiż klanu"), "", "&eKliknij &f🖱 &eaby wyświetlić"));
        inv.setItem(16, item(Material.COMMAND_BLOCK_MINECART, "&b&l" + sc("Uprawnienia"), "", "&eKliknij &f🖱 &eaby zarządzać uprawnieniami"));
        p.openInventory(inv);
    }

    // ================= CZLONKOWIE =================
    static final String[] SORT = {"Spędzony czas", "Ranking", "Zabójstwa", "Ostatnio online"};

    void members(Player p, Klan k) {
        Inventory inv = nowe(p, T.MEMBERS, k.tag(), 54, "Członkowie");
        H h = (H) inv.getHolder();
        int mode = sortuj.getOrDefault(p.getUniqueId(), 0) % SORT.length;
        List<UUID> list = new ArrayList<>(k.czlonkowie());
        Comparator<UUID> cmp = switch (mode) {
            case 0 -> Comparator.comparingLong((UUID u) -> Bukkit.getOfflinePlayer(u).getStatistic(Statistic.PLAY_ONE_MINUTE));
            case 1 -> Comparator.comparingInt((UUID u) -> fk.ranking().punkty(u));
            case 2 -> Comparator.comparingInt((UUID u) -> fk.ranking().stat(u).zabojstwa);
            default -> Comparator.comparingLong((UUID u) -> { OfflinePlayer o = Bukkit.getOfflinePlayer(u); return o.isOnline() ? Long.MAX_VALUE : o.getLastSeen(); });
        };
        list.sort(cmp.reversed());
        int slot = 0;
        for (UUID u : list) {
            if (slot >= 28) break;
            int s = 10 + (slot / 7) * 9 + (slot % 7);
            OfflinePlayer o = Bukkit.getOfflinePlayer(u);
            ItemStack it = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta sm = (SkullMeta) it.getItemMeta();
            sm.setOwningPlayer(o);
            String nm = o.getName() == null ? "?" : o.getName();
            sm.displayName(c((k.czyWlasciciel(u) ? "&c" : k.czyZastepca(u) ? "&6" : "&a") + "&l" + nm));
            long hrs = o.getStatistic(Statistic.PLAY_ONE_MINUTE) / 20 / 3600;
            List<String> lore = new ArrayList<>(List.of(
                    "&8✕ &7Rola: " + (k.czyWlasciciel(u) ? "&cWłaściciel" : k.czyZastepca(u) ? "&6Zastępca" : "&aCzłonek"),
                    "&8✕ &7Status: " + (o.isOnline() ? "&aOnline" : "&cOffline"),
                    "&8✕ &7Ranking: &f" + fk.ranking().punkty(u),
                    "&8✕ &7Zabójstwa: &f" + fk.ranking().stat(u).zabojstwa,
                    "&8✕ &7Spędzony czas: &f" + hrs + "h",
                    "&8✕ &7Ostatnio online: &f" + (o.isOnline() ? "teraz" : o.getLastSeen() > 0 ? dataTxt(o.getLastSeen()) : "-")));
            if (!u.equals(p.getUniqueId()) && !k.czyWlasciciel(u)) {
                if (k.czyWlasciciel(p.getUniqueId())) lore.add("&eQ: &7" + (k.czyZastepca(u) ? "odbierz zastępcę" : "mianuj zastępcę"));
                if (can(k, p.getUniqueId(), Perm.WYRZUCANIE)) lore.add("&cShift+PPM: &7wyrzuć z klanu");
            }
            sm.lore(lore.stream().map(Plus::c).collect(Collectors.toList()));
            it.setItemMeta(sm);
            inv.setItem(s, it);
            h.slotUuid.put(s, u);
            slot++;
        }
        inv.setItem(49, item(Material.BARRIER, "&c&l" + sc("Powrót")));
        List<String> sl = new ArrayList<>();
        for (int i = 0; i < SORT.length; i++) sl.add("&8✕ " + (i == mode ? "&a&l" : "&c") + SORT[i]);
        inv.setItem(53, item(Material.HOPPER, "&6&l" + sc("Sortowanie") + " &7(Kliknij)", sl.toArray(new String[0])));
        p.openInventory(inv);
    }

    // ================= LOGI =================
    void logi(Player p, Klan k) {
        if (!(k.czyWlasciciel(p.getUniqueId()) || k.czyZastepca(p.getUniqueId()))) { msg(p, "&cTylko właściciel i zastępca widzą logi."); return; }
        Inventory inv = nowe(p, T.LOGS, k.tag(), 54, "Logi klanu");
        List<String> all = new ArrayList<>(k.logi());
        Collections.reverse(all);
        for (int i = 0; i < Math.min(28, all.size()); i++)
            inv.setItem(10 + (i / 7) * 9 + (i % 7), item(Material.PAPER, "&e" + all.get(i)));
        if (all.isEmpty()) inv.setItem(22, item(Material.BARRIER, "&7Brak wpisów"));
        inv.setItem(49, item(Material.BARRIER, "&c&l" + sc("Powrót")));
        p.openInventory(inv);
    }

    // ================= REKRUTACJA (zarzadzanie) =================
    void recr(Player p, Klan k) {
        if (!can(k, p.getUniqueId(), Perm.REKRUTACJA)) { msg(p, "&cBrak uprawnień do zarządzania rekrutacją."); return; }
        Inventory inv = nowe(p, T.RECR, k.tag(), 27, "Rekrutacja klanu");
        boolean open = k.rekrutacjaOtwarta();
        long w = d.getLong(p(k, "recrExpire"), 0);
        inv.setItem(11, item(open ? Material.LIME_DYE : Material.RED_DYE, "&6&l" + sc("Status rekrutacji"),
                "&8✕ &7Status: " + (open ? "&aOtwarta" : "&cZamknięta"),
                "&8✕ &7Wygasa: &f" + (open && w > 0 ? dataTxt(w) : "-"), "",
                "&aKliknij, aby zmienić!"));
        inv.setItem(13, item(Material.GOLDEN_SWORD, "&6&l" + sc("Wymagany ranking"),
                "&8✕ &7Aktualnie: &f" + d.getInt(p(k, "minRank"), 0), "",
                "&aLPM &7+100 &8| &aPPM &7-100 &8| &aShift &7±500"));
        inv.setItem(15, item(Material.DIAMOND_CHESTPLATE, "&b&l" + sc("Wymagany poziom seta"),
                "&8✕ &7Aktualnie: &f" + d.getInt(p(k, "minSet"), 1), "",
                "&aLPM &7+1 &8| &aPPM &7-1"));
        inv.setItem(22, item(Material.BARRIER, "&c&l" + sc("Powrót")));
        p.openInventory(inv);
    }

    void listaRekrutacji(Player p) {
        if (kl(p) != null) { msg(p, "&cJesteś już w klanie."); return; }
        Inventory inv = nowe(p, T.RECRLIST, "", 54, "Otwarte rekrutacje");
        H h = (H) inv.getHolder();
        int i = 0;
        for (Klan k : m().wszystkie()) {
            if (!k.rekrutacjaOtwarta() || i >= 28) continue;
            int s = 10 + (i / 7) * 9 + (i % 7);
            OfflinePlayer o = Bukkit.getOfflinePlayer(k.wlasciciel());
            ItemStack it = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta sm = (SkullMeta) it.getItemMeta();
            sm.setOwningPlayer(o);
            sm.displayName(c("&6&l" + k.tag()));
            sm.lore(List.of(
                    "&8✕ &7Członkowie: &f" + k.czlonkowie().size() + "/" + m().maxCzlonkow(),
                    "&8✕ &7Cena: &f" + Text.kwota(k.cena()),
                    "&8✕ &7Wymagany ranking: &f" + d.getInt(p(k, "minRank"), 0),
                    "&8✕ &7Wymagany poziom seta: &f" + d.getInt(p(k, "minSet"), 1), "",
                    "&eKliknij, aby dołączyć!").stream().map(Plus::c).collect(Collectors.toList()));
            it.setItemMeta(sm);
            inv.setItem(s, it);
            h.slotTag.put(s, k.tag());
            i++;
        }
        p.openInventory(inv);
    }

    // ================= PRESTIZ / MISJE =================
    Misja misja() {
        try { return Misja.valueOf(d.getString("mission.type", "ZABIJAJ_GRACZY")); } catch (Exception e) { return Misja.ZABIJAJ_GRACZY; }
    }

    List<String> partList(Klan k) { return d.getStringList(p(k, "m.part")); }
    int prog(Klan k, String u) { return d.getInt(p(k, "m.prog." + u), 0); }

    void prestiz(Player p, Klan k) {
        Inventory inv = nowe(p, T.PRESTIGE, k.tag(), 45, "Prestiż klanu");
        int lvl = level(k), e = exp(k), nd = need(lvl), max = getConfig().getInt("prestiz.max", 75);
        inv.setItem(21, item(Material.EXPERIENCE_BOTTLE, "&6&l" + sc("Prestiż klanu"),
                "&8✕ &7Aktualny prestiż: &e" + lvl + "★&7/&e" + max + "★",
                "&8✕ &7Exp: &e" + e + "&7/&e" + nd,
                "&8✕ &7Postęp: " + bar(nd == 0 ? 100 : e * 100 / nd) + " &7[&f" + (nd == 0 ? 100 : e * 100 / nd) + "%&7]", "",
                "&8≡ &e&lMisje klanowe",
                "&8➥ &7Codziennie o godzinie &f00:01 &7rozpoczyna się nowa misja",
                "&8➥ &7Za wykonanie misji każdy członek otrzymuje &6⛁&7, które może wydać na bonusy",
                "&8➥ &fExp klanowy &7otrzymacie jeśli przynajmniej &f50% &7członków ukończy misję", "",
                "&8≡ &e&lCo daje prestiż?",
                "&8➥ &7Wyższy poziom prestiżu = lepsze bonusy"));
        inv.setItem(22, item(Material.LIME_DYE, "&a&l" + sc("Bonusy klanowe"),
                "&8✕ &7Posiadasz: &6" + coins(p.getUniqueId()) + " ⛁", "", "&aKliknij &f🖱 &aaby zarządzać bonusami!"));
        // misja
        Misja ms = misja();
        List<String> part = partList(k);
        int n = part.size(), done = 0, sum = 0;
        for (String u : part) { int pr = Math.min(ms.cel, prog(k, u)); sum += pr; if (pr >= ms.cel) done++; }
        int pct = n == 0 ? 0 : done * 100 / n;
        String me = p.getUniqueId().toString();
        List<String> ml = new ArrayList<>(List.of(
                "&8✕ &7Aktualna misja: &c" + ms.nazwa,
                "&8✕ &7Czas do końca: &c" + dur(d.getLong("mission.end", 0) - System.currentTimeMillis()), "",
                "&8≡ &e&lTwój postęp:"));
        if (part.contains(me)) ml.add("&8➥ &7Wykonano: &f" + Math.min(ms.cel, prog(k, me)) + "&7/&f" + ms.cel);
        else { ml.add("&8➥ &cDołączyłeś do klanu po starcie misji"); ml.add("&8➥ &cWeźmiesz udział dopiero w następnej"); }
        ml.addAll(List.of("", "&8≡ &a&lPostęp Klanu:",
                "&8➥ &7Bierze udział &f" + n + " &7członków",
                "&8➥ &b" + sum + "/" + (n * ms.cel),
                "&8➥ " + bar(pct) + " &7(&f" + pct + "%&7)",
                "&8≡ &b&lNagrody dla Klanu:"));
        ConfigurationSection ns = getConfig().getConfigurationSection("misje.nagrody");
        if (ns != null) for (String key : ns.getKeys(false))
            ml.add("&8➥ &7za wykonanie &b" + key + "% &7klan otrzyma &f" + ns.getInt(key) + " exp");
        ml.add("&8(% oznacza jaki % członków ukończył misję)");
        inv.setItem(23, item(Material.BOOK, "&b&l" + sc("Misje klanowe"), ml.toArray(new String[0])));
        inv.setItem(31, item(Material.PRISMARINE_SHARD, "&d&l" + sc("Wymiana odłamków na EXP"),
                "&8✕ &7Skarbiec: &d" + shards(k) + " odłamków", "&8✕ &7Przelicznik: &f1 odłamek = 1 EXP", "",
                "&eKliknij &f🖱 &eaby wymienić odłamki na EXP"));
        inv.setItem(40, item(Material.BARRIER, "&c&l" + sc("Powrót")));
        p.openInventory(inv);
    }

    void startMisja() {
        Misja[] all = Misja.values();
        set("mission.type", all[new Random().nextInt(all.length)].name());
        ZonedDateTime now = ZonedDateTime.now(zone);
        ZonedDateTime next = now.toLocalDate().atTime(0, 1).atZone(zone);
        if (!next.isAfter(now)) next = next.plusDays(1);
        set("mission.end", next.toInstant().toEpochMilli());
        zabici.clear();
        for (Klan k : m().wszystkie()) {
            set(p(k, "m.part"), k.czlonkowie().stream().map(UUID::toString).collect(Collectors.toList()));
            set(p(k, "m.prog"), null);
        }
    }

    void koniecMisji() {
        Misja ms = misja();
        ConfigurationSection ns = getConfig().getConfigurationSection("misje.nagrody");
        for (Klan k : m().wszystkie()) {
            List<String> part = partList(k);
            if (part.isEmpty()) continue;
            int done = 0;
            for (String u : part) if (prog(k, u) >= ms.cel) {
                done++;
                UUID id = UUID.fromString(u);
                set("players." + u + ".coins", coins(id) + 1);
            }
            int pct = done * 100 / part.size(), reward = 0;
            if (ns != null) for (String key : ns.getKeys(false)) if (pct >= parse(key)) reward = Math.max(reward, ns.getInt(key));
            if (reward > 0) addExp(k, reward);
            m().log(k, "Misja \"" + ms.nazwa + "\" zakończona: " + pct + "% członków" + (reward > 0 ? ", +" + reward + " exp" : ""));
            m().wyslij(k, "&7Misja klanowa zakończona! Ukończyło &f" + pct + "% &7członków" + (reward > 0 ? "&7, klan otrzymuje &e" + reward + " exp&7." : "&7."));
        }
    }

    void postep(Player p, Misja typ, int ile) {
        if (misja() != typ) return;
        Klan k = kl(p);
        if (k == null) return;
        String u = p.getUniqueId().toString();
        if (!partList(k).contains(u)) return;
        int cur = prog(k, u);
        if (cur >= typ.cel) return;
        set(p(k, "m.prog." + u), Math.min(typ.cel, cur + ile));
    }

    @EventHandler(ignoreCancelled = true)
    public void onKill(PlayerDeathEvent e) {
        Player v = e.getEntity(), kil = v.getKiller();
        if (kil == null || kil.equals(v)) return;
        Klan a = kl(kil), b = kl(v);
        if (a != null && a == b) return;
        if (!zabici.computeIfAbsent(kil.getUniqueId(), x -> new HashSet<>()).add(v.getUniqueId())) return;
        postep(kil, Misja.ZABIJAJ_GRACZY, 1);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMob(EntityDeathEvent e) {
        if (e.getEntity() instanceof Monster && e.getEntity().getKiller() != null) postep(e.getEntity().getKiller(), Misja.ZABIJAJ_POTWORY, 1);
    }

    @EventHandler(ignoreCancelled = true)
    public void onOre(BlockBreakEvent e) {
        String n = e.getBlock().getType().name();
        if (n.endsWith("_ORE") || n.equals("ANCIENT_DEBRIS")) postep(e.getPlayer(), Misja.WYKOPUJ_RUDY, 1);
    }

    // ================= BONUSY =================
    void bonusy(Player p, Klan k) {
        Inventory inv = nowe(p, T.BONUS, k.tag(), 27, "Bonusy klanowe");
        int[] slots = {11, 13, 15};
        long now = System.currentTimeMillis();
        for (int i = 0; i < BONUSY.size(); i++) {
            Bonus b = BONUSY.get(i);
            long until = d.getLong(p(k, "bonus." + b.id()), 0);
            boolean on = until > now;
            inv.setItem(slots[i], item(b.mat(), "&a&l" + sc(b.nazwa()),
                    "&8✕ &7Koszt: &6" + b.koszt() + " ⛁ &8(&7masz &6" + coins(p.getUniqueId()) + "&8)",
                    "&8✕ &7Czas: &f" + b.godzin() + "h dla całego klanu",
                    "&8✕ &7Status: " + (on ? "&aaktywny &7(jeszcze " + dur(until - now) + ")" : "&cnieaktywny"), "",
                    "&aKliknij, aby kupić" + (on ? " &7(przedłuży o " + b.godzin() + "h)" : "")));
        }
        inv.setItem(22, item(Material.BARRIER, "&c&l" + sc("Powrót")));
        p.openInventory(inv);
    }

    void efekty() {
        long now = System.currentTimeMillis();
        for (Klan k : m().wszystkie()) {
            for (Bonus b : BONUSY) {
                if (d.getLong(p(k, "bonus." + b.id()), 0) <= now) continue;
                @SuppressWarnings("deprecation")
                PotionEffectType t = PotionEffectType.getByKey(NamespacedKey.minecraft(b.efekt()));
                if (t == null) continue;
                for (UUID u : k.czlonkowie()) {
                    Player pl = Bukkit.getPlayer(u);
                    if (pl != null) pl.addPotionEffect(new PotionEffect(t, 220, b.amp(), true, false, true));
                }
            }
        }
    }

    // ================= UPRAWNIENIA =================
    void perms(Player p, Klan k) {
        if (!k.czyWlasciciel(p.getUniqueId())) { msg(p, "&cTylko właściciel może zarządzać uprawnieniami."); return; }
        Inventory inv = nowe(p, T.PERMS, k.tag(), 45, "Uprawnienia");
        Perm[] ps = Perm.values();
        for (int i = 0; i < ps.length; i++) {
            Perm pm = ps[i];
            inv.setItem(10 + i, item(pm.ikona, "&e&l" + sc(pm.nazwa), "&7Zastępca w rzędzie niżej,", "&7członek jeszcze niżej."));
            boolean dep = d.getBoolean(p(k, "perms.deputy." + pm.name()), true);
            boolean mem = d.getBoolean(p(k, "perms.member." + pm.name()), false);
            inv.setItem(19 + i, item(dep ? Material.LIME_DYE : Material.RED_DYE, "&6Zastępca: " + (dep ? "&aTAK" : "&cNIE"), "&eKliknij, aby zmienić"));
            inv.setItem(28 + i, item(mem ? Material.LIME_DYE : Material.RED_DYE, "&aCzłonek: " + (mem ? "&aTAK" : "&cNIE"), "&eKliknij, aby zmienić"));
        }
        inv.setItem(40, item(Material.BARRIER, "&c&l" + sc("Powrót")));
        p.openInventory(inv);
    }

    // ================= EVENT =================
    void event(Player p, Klan k) {
        if (!can(k, p.getUniqueId(), Perm.EVENT)) { msg(p, "&cBrak uprawnień do zapisu na event."); return; }
        long cur = d.getLong(p(k, "event"), 0);
        if (cur > 0) { msg(p, "&7Twój klan ma już kanał eventowy: &e#" + cur); return; }
        int max = getConfig().getInt("event.kanaly", 10);
        Set<Integer> used = new HashSet<>();
        for (Klan o : m().wszystkie()) { long c = d.getLong(p(o, "event"), 0); if (c > 0) used.add((int) c); }
        List<Integer> free = new ArrayList<>();
        for (int i = 1; i <= max; i++) if (!used.contains(i)) free.add(i);
        int pick = free.isEmpty() ? 1 + new Random().nextInt(max) : free.get(new Random().nextInt(free.size()));
        set(p(k, "event"), pick);
        m().log(k, p.getName() + " wylosował kanał eventowy #" + pick);
        m().wyslij(k, "&7Klan zapisany na event! Wylosowany kanał: &e#" + pick);
    }

    // ================= KLIKNIECIA =================
    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof H) e.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof H h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() == null || e.getClickedInventory() != e.getView().getTopInventory()) return;
        int s = e.getRawSlot();
        Klan k = h.t == T.RECRLIST ? null : m().klan(h.tag);
        if (h.t != T.RECRLIST && (k == null || kl(p) != k)) { p.closeInventory(); return; }
        ClickType ct = e.getClick();

        switch (h.t) {
            case MAIN -> {
                switch (s) {
                    case 10 -> { event(p, k); main(p, k); }
                    case 12 -> members(p, k);
                    case 13 -> logi(p, k);
                    case 14 -> recr(p, k);
                    case 15 -> prestiz(p, k);
                    case 16 -> perms(p, k);
                    default -> { }
                }
            }
            case MEMBERS -> {
                if (s == 49) { main(p, k); return; }
                if (s == 53) {
                    int cur = sortuj.getOrDefault(p.getUniqueId(), 0);
                    sortuj.put(p.getUniqueId(), ct.isRightClick() ? (cur + SORT.length - 1) % SORT.length : (cur + 1) % SORT.length);
                    members(p, k); return;
                }
                UUID u = h.slotUuid.get(s);
                if (u == null || u.equals(p.getUniqueId()) || k.czyWlasciciel(u)) return;
                if (ct == ClickType.DROP || ct == ClickType.CONTROL_DROP) {
                    if (!k.czyWlasciciel(p.getUniqueId())) return;
                    if (k.czyZastepca(u)) k.zastepcy().remove(u); else k.zastepcy().add(u);
                    m().oznacz();
                    m().log(k, p.getName() + (k.czyZastepca(u) ? " mianował zastępcą " : " odebrał rangę zastępcy ") + Bukkit.getOfflinePlayer(u).getName());
                    members(p, k);
                } else if (ct == ClickType.SHIFT_RIGHT) {
                    if (!can(k, p.getUniqueId(), Perm.WYRZUCANIE)) { msg(p, "&cBrak uprawnień."); return; }
                    if (k.czyZastepca(u) && !k.czyWlasciciel(p.getUniqueId())) { msg(p, "&cNie możesz wyrzucić zastępcy."); return; }
                    m().wyrzuc(k, u, p.getName());
                    members(p, k);
                }
            }
            case LOGS -> { if (s == 49) main(p, k); }
            case RECR -> {
                if (!can(k, p.getUniqueId(), Perm.REKRUTACJA)) { p.closeInventory(); return; }
                if (s == 22) { main(p, k); return; }
                if (s == 11) {
                    boolean open = !k.rekrutacjaOtwarta();
                    k.setRekrutacja(open);
                    set(p(k, "recrExpire"), open ? System.currentTimeMillis() + getConfig().getLong("rekrutacja.czas-godzin", 48) * 3600_000L : 0L);
                    m().oznacz();
                    m().log(k, p.getName() + (open ? " otworzył" : " zamknął") + " rekrutację");
                } else if (s == 13) {
                    int step = ct.isShiftClick() ? 500 : 100;
                    int v = d.getInt(p(k, "minRank"), 0) + (ct.isRightClick() ? -step : step);
                    set(p(k, "minRank"), Math.max(0, Math.min(getConfig().getInt("rekrutacja.max-ranking", 10000), v)));
                } else if (s == 15) {
                    int v = d.getInt(p(k, "minSet"), 1) + (ct.isRightClick() ? -1 : 1);
                    set(p(k, "minSet"), Math.max(1, Math.min(getConfig().getInt("rekrutacja.max-set", 10), v)));
                } else return;
                recr(p, k);
            }
            case RECRLIST -> {
                String tag = h.slotTag.get(s);
                if (tag == null) return;
                Klan t = m().klan(tag);
                if (t == null || kl(p) != null) { p.closeInventory(); return; }
                if (fk.ranking().punkty(p.getUniqueId()) < d.getInt(p(t, "minRank"), 0)) { msg(p, "&cZa niski ranking, wymagane: &f" + d.getInt(p(t, "minRank"), 0)); return; }
                if (setLevel(p) < d.getInt(p(t, "minSet"), 1)) { msg(p, "&cZa niski poziom seta, wymagany: &f" + d.getInt(p(t, "minSet"), 1)); return; }
                String err = m().dolaczRekrutacja(p, t);
                if (err != null) msg(p, err); else p.closeInventory();
            }
            case PRESTIGE -> {
                if (s == 40) main(p, k);
                else if (s == 22) bonusy(p, k);
                else if (s == 31) {
                    if (!can(k, p.getUniqueId(), Perm.WYMIANA)) { msg(p, "&cBrak uprawnień do wymiany odłamków."); return; }
                    int n = shards(k);
                    if (n <= 0) { msg(p, "&cSkarbiec jest pusty."); return; }
                    set(p(k, "shards"), 0);
                    addExp(k, n);
                    m().log(k, p.getName() + " wymienił " + n + " odłamków na " + n + " EXP");
                    m().wyslij(k, "&d" + p.getName() + " &7wymienił &d" + n + " &7odłamków na &e" + n + " EXP &7klanu.");
                    prestiz(p, k);
                }
            }
            case BONUS -> {
                if (s == 22) { prestiz(p, k); return; }
                int idx = s == 11 ? 0 : s == 13 ? 1 : s == 15 ? 2 : -1;
                if (idx < 0) return;
                if (!can(k, p.getUniqueId(), Perm.BONUSY)) { msg(p, "&cBrak uprawnień do kupowania bonusów."); return; }
                Bonus b = BONUSY.get(idx);
                int c = coins(p.getUniqueId());
                if (c < b.koszt()) { msg(p, "&cNie masz wystarczająco monet (&6" + c + "&c/&6" + b.koszt() + "&c)."); return; }
                set("players." + p.getUniqueId() + ".coins", c - b.koszt());
                long now = System.currentTimeMillis();
                set(p(k, "bonus." + b.id()), Math.max(now, d.getLong(p(k, "bonus." + b.id()), 0)) + b.godzin() * 3600_000L);
                m().log(k, p.getName() + " kupił bonus " + b.nazwa());
                m().wyslij(k, "&a" + p.getName() + " &7aktywował bonus klanowy: &a" + b.nazwa() + " &7(" + b.godzin() + "h).");
                bonusy(p, k);
            }
            case PERMS -> {
                if (!k.czyWlasciciel(p.getUniqueId())) { p.closeInventory(); return; }
                if (s == 40) { main(p, k); return; }
                Perm[] ps = Perm.values();
                if (s >= 19 && s < 19 + ps.length) {
                    String path = p(k, "perms.deputy." + ps[s - 19].name());
                    set(path, !d.getBoolean(path, true));
                } else if (s >= 28 && s < 28 + ps.length) {
                    String path = p(k, "perms.member." + ps[s - 28].name());
                    set(path, !d.getBoolean(path, false));
                } else return;
                perms(p, k);
            }
        }
    }

    // ================= /klanplus =================
    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!s.hasPermission("firestarklanyplus.admin")) { s.sendMessage("Brak uprawnień."); return true; }
        if (a.length >= 1 && a[0].equalsIgnoreCase("reload")) { reloadConfig(); zone = ZoneId.of(getConfig().getString("strefa-czasowa", "Europe/Warsaw")); s.sendMessage("Przeładowano."); return true; }
        if (a.length >= 2 && a[0].equalsIgnoreCase("resetevent")) {
            Klan k = m().klan(a[1].toUpperCase(Locale.ROOT));
            if (k == null) { s.sendMessage("Nie ma takiego klanu."); return true; }
            set(p(k, "event"), 0); s.sendMessage("Zresetowano kanał eventowy klanu " + k.tag()); return true;
        }
        if (a.length >= 3 && a[0].equalsIgnoreCase("coins")) {
            Player t = Bukkit.getPlayer(a[1]);
            if (t == null) { s.sendMessage("Gracz offline."); return true; }
            set("players." + t.getUniqueId() + ".coins", coins(t.getUniqueId()) + parse(a[2]));
            s.sendMessage("Dodano monety."); return true;
        }
        s.sendMessage("/klanplus reload | resetevent <TAG> | coins <gracz> <ilość>");
        return true;
    }
}
