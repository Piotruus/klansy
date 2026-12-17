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
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.entity.Item;
import org.bukkit.entity.Projectile;
import org.bukkit.configuration.file.FileConfiguration;
import java.lang.reflect.Field;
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

import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.scheduler.BukkitRunnable;
import java.time.Duration;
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

    enum T { MAIN, MEMBERS, LOGS, RECR, RECRLIST, PRESTIGE, BONUS, PERMS, PERM1 }

    enum R {
        LIDER("LIDER", "&6&l"), ZASTEPCA("ZASTĘPCA", "&c&l"), WETERAN("WETERAN", "&d&l"),
        CZLONEK("CZŁONEK", "&7&l"), REKRUT("REKRUT", "&f&l");
        final String nazwa, kolor;
        R(String n, String k) { nazwa = n; kolor = k; }
    }

    enum Perm {
        ZAPRASZANIE("Zapraszanie graczy", Material.LIME_DYE),
        SOJUSZE("Zarządzanie sojuszami", Material.BRAIN_CORAL),
        REKRUTACJA("Zarządzanie rekrutacją", Material.OAK_SIGN),
        PVP("Zmiana PvP w klanie", Material.TARGET),
        WYPLATA("Wypłata ze skarbca", Material.SADDLE),
        WYRZUCANIE("Wyrzucanie graczy", Material.DIAMOND_SWORD),
        BONUSY("Kupowanie bonusów", Material.COMMAND_BLOCK_MINECART),
        EVENT("Zapis na event", Material.REDSTONE),
        WYMIANA("Wymiana odłamków na EXP", Material.PRISMARINE_SHARD);
        final String nazwa; final Material ikona;
        Perm(String n, Material m) { nazwa = n; ikona = m; }
    }
    static final int[] PERM_SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20};

    enum Misja {
        ZABIJAJ_GRACZY("Zabijaj graczy", 3),
        WYKOPUJ_RUDY("Wykopuj rudy", 32),
        ZABIJAJ_POTWORY("Zabijaj potwory", 40);
        final String nazwa; final int cel;
        Misja(String n, int c) { nazwa = n; cel = c; }
    }

    // poziomy: lv = od ktorego prestizu, disp = tekst w lore, val = wartosc liczbowa
    record Bonus(String id, String name, Material mat, boolean perk, int[] lv, String[] disp, double[] val, int cost, int hours) {}

    static String[] perkDisp(String[] a, String ca, String[] b, String cb, String[] c, String cc, String na, String nb, String nc) {
        String[] out = new String[a.length];
        for (int i = 0; i < a.length; i++)
            out[i] = ca + na + " +" + a[i] + "%&f|" + cb + nb + " +" + b[i] + "%&f|" + cc + nc + " +" + c[i] + "%";
        return out;
    }

    static final List<Bonus> BONUSY = List.of(
            new Bonus("dropu", "&e&lBonus Dropu", Material.GOLDEN_PICKAXE, false,
                    new int[]{1, 10, 20, 30, 40, 50, 60, 71},
                    new String[]{"&ex1.1", "&ex1.15", "&ex1.2", "&ex1.25", "&ex1.3", "&ex1.35", "&ex1.4", "&ex1.5"},
                    new double[]{1.1, 1.15, 1.2, 1.25, 1.3, 1.35, 1.4, 1.5}, 40, 24),
            new Bonus("kokos", "&e&lSzansa na efekty kokosa po zjedzeniu refila", Material.GOLDEN_APPLE, false,
                    new int[]{3, 18, 33, 53, 73},
                    new String[]{"&e2.0%", "&e4.0%", "&e6.0%", "&e8.0%", "&e10.0%"},
                    new double[]{2, 4, 6, 8, 10}, 60, 48),
            new Bonus("smoki", "&c&lDrop Smoczych Odłamków po zabójstwie", Material.DIAMOND_SWORD, false,
                    new int[]{2, 12, 24, 36, 48, 60, 72},
                    new String[]{"&ex1.1", "&ex1.15", "&ex1.2", "&ex1.25", "&ex1.3", "&ex1.4", "&ex1.5"},
                    new double[]{1.1, 1.15, 1.2, 1.25, 1.3, 1.4, 1.5}, 40, 24),
            new Bonus("hart", "&6&lHart Wojownika", Material.NETHERITE_CHESTPLATE, true,
                    new int[]{4, 7, 11, 16, 26, 46, 74},
                    perkDisp(new String[]{"2", "3", "4", "5", "6", "7", "8"}, "&c",
                            new String[]{"2", "3", "4", "5", "6", "7", "8"}, "&b",
                            new String[]{"1", "1,5", "2", "2,5", "3", "3,5", "4"}, "&d", "Siła", "Odporność", "Magia"),
                    new double[]{2, 3, 4, 5, 6, 7, 8}, 80, 48),
            new Bonus("mistyk", "&d&lInstynkt Mistyka", Material.ENCHANTED_BOOK, true,
                    new int[]{5, 8, 12, 17, 27, 47, 75},
                    perkDisp(new String[]{"2", "3", "4", "5", "6", "7", "8"}, "&6",
                            new String[]{"2", "3", "4", "5", "6", "7", "8"}, "&a",
                            new String[]{"1", "1,5", "2", "2,5", "3", "3,5", "4"}, "&d", "Zręczność", "Inteligencja", "Magia"),
                    new double[]{2, 3, 4, 5, 6, 7, 8}, 80, 48)
    );
    static final int[] BONUS_SLOTS = {20, 21, 22, 23, 24};

    static class H implements InventoryHolder {
        final T t; final String tag; Inventory inv; String extra;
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
    final Random rnd = new Random();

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

    Inventory nowe(T t, String tag, int size, String title) {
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

    // ----- role i uprawnienia -----
    R rola(Klan k, UUID u) {
        if (k.czyWlasciciel(u)) return R.LIDER;
        if (k.czyZastepca(u)) return R.ZASTEPCA;
        try { return R.valueOf(d.getString(p(k, "roles." + u), "CZLONEK")); } catch (Exception e) { return R.CZLONEK; }
    }

    void setRola(Klan k, UUID u, R r) {
        if (r == R.ZASTEPCA) k.zastepcy().add(u); else k.zastepcy().remove(u);
        set(p(k, "roles." + u), (r == R.WETERAN || r == R.REKRUT) ? r.name() : null);
        m().oznacz();
    }

    boolean domyslnie(R r, Perm pm) {
        return switch (r) {
            case LIDER, ZASTEPCA -> true;
            case WETERAN -> pm == Perm.ZAPRASZANIE;
            default -> false;
        };
    }

    boolean ma(Klan k, R r, Perm pm) {
        if (r == R.LIDER) return true;
        return d.getBoolean(p(k, "perms." + r.name() + "." + pm.name()), domyslnie(r, pm));
    }

    boolean can(Klan k, UUID u, Perm pm) { return ma(k, rola(k, u), pm); }

    boolean pvpWlaczone(Klan k) { return d.getBoolean(p(k, "pvp"), false); }

    String shardId() { return getConfig().getString("skarbiec.item-id", "smoczy_odlamek"); }

    int setLevel(Player pl) {
        String ph = getConfig().getString("poziom-seta-placeholder", "");
        if (ph == null || ph.isEmpty()) return 1;
        try {
            Class<?> cl = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
            String out = (String) cl.getMethod("setPlaceholders", OfflinePlayer.class, String.class).invoke(null, pl, ph);
            return Integer.parseInt(out.replaceAll("[^0-9]", ""));
        } catch (Throwable t) { return 1; }
    }

    void msg(Player p, String s) { Text.send(p, s); }
    void raw(Player p, String s) { p.sendMessage(c(s)); }

    Klan kl(Player p) { return m().klanGracza(p.getUniqueId()); }

    UUID czlonekPoNicku(Klan k, String nick) {
        for (UUID u : k.czlonkowie()) {
            String n = Bukkit.getOfflinePlayer(u).getName();
            if (n != null && n.equalsIgnoreCase(nick)) return u;
        }
        return null;
    }

    // ================= KOMENDY /klan =================
    void pomocBrakKlanu(Player p) {
        raw(p, "&6★ &c&lCENTRUM POMOCY KLANOM &6★");
        raw(p, "&7» &6/klan stworz [nazwa] &6- &7Tworzy klan.");
        raw(p, "&7» &6/klan dolacz [nazwa] &6- &7Dołącza do klanu.");
        raw(p, "&7» &6/klan info [nazwa] &6- &7Informacje o klanie.");
        raw(p, "&7» &6/klan rekrutacja &6- &7Otwiera listę rekrutacji klanów.");
    }

    void pomocKlan(Player p) {
        raw(p, "&a✈ &a&lZARZĄDZANIE KLANEM");
        raw(p, "&7» &a/klan zapros [nick] &a- &7Zaprasza gracza do klanu.");
        raw(p, "&7» &a/klan wyrzuc [nick] &a- &7Wyrzuca gracza z klanu.");
        raw(p, "&7» &a/klan sojusz [nazwa] &a- &7Zawiera lub zrywa sojusz.");
        raw(p, "&7» &a/klan pvp &a- &7Zmienia pvp w klanie.");
        raw(p, "&7» &a/klan ustawlidera [nick] &a- &7Zmienia lidera klanu.");
        raw(p, "&7» &a/klan zmiennazwe [nazwa] &a- &7Zmienia nazwę klanu.");
        raw(p, "&7» &a/klan usun &a- &7Usuwa klan.");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCmd(PlayerCommandPreprocessEvent e) {
        String[] a = e.getMessage().trim().split("\\s+");
        String base = a[0].toLowerCase(Locale.ROOT);
        if (!(base.equals("/klan") || base.equals("/klany") || base.equals("/clan"))) return;
        Player p = e.getPlayer();
        String sub = a.length > 1 ? a[1].toLowerCase(Locale.ROOT) : "";
        Klan k = kl(p);
        switch (sub) {
            case "", "panel", "menu" -> {
                e.setCancelled(true);
                if (k == null) pomocBrakKlanu(p); else { pomocKlan(p); main(p, k); }
            }
            case "wplac" -> { e.setCancelled(true); wplac(p, a.length > 2 ? a[2] : "all"); }
            case "wyplac" -> { e.setCancelled(true); wyplac(p, a.length > 2 ? a[2] : "1"); }
            case "rekrutacje", "rekrutacja" -> { e.setCancelled(true); listaRekrutacji(p); }
            case "zapros" -> { e.setCancelled(true); zapros(p, a); }
            case "wyrzuc" -> { e.setCancelled(true); wyrzuc(p, a); }
            case "pvp" -> { e.setCancelled(true); pvp(p); }
            case "ustawlidera" -> { e.setCancelled(true); ustawLidera(p, a); }
            case "zmiennazwe" -> { e.setCancelled(true); zmienNazwe(p, a); }
            case "sojusz" -> {
                if (k != null && !can(k, p.getUniqueId(), Perm.SOJUSZE)) { e.setCancelled(true); msg(p, "&cBrak uprawnień do zarządzania sojuszami."); }
            }
            default -> { }
        }
    }

    void zapros(Player p, String[] a) {
        Klan k = kl(p);
        if (k == null) { msg(p, "&cNie należysz do żadnego klanu."); return; }
        if (!can(k, p.getUniqueId(), Perm.ZAPRASZANIE)) { msg(p, "&cBrak uprawnień do zapraszania graczy."); return; }
        if (a.length < 3) { msg(p, "&cUżycie: &6/klan zapros [nick]"); return; }
        Player t = Bukkit.getPlayerExact(a[2]);
        if (t == null) { msg(p, "&cGracz jest offline."); return; }
        if (kl(t) != null) { msg(p, "&cTen gracz ma już klan."); return; }
        if (k.czlonkowie().size() >= m().maxCzlonkow()) { msg(p, "&cKlan jest pełny."); return; }
        m().zapros(k, t.getUniqueId());
        m().log(k, p.getName() + " zaprosił " + t.getName());
        msg(p, "&7Zaproszono gracza &a" + t.getName() + "&7.");
        msg(t, "&7Zaproszenie do klanu &6" + k.tag() + "&7! Wpisz &6/klan dolacz " + k.tag());
    }

    void wyrzuc(Player p, String[] a) {
        Klan k = kl(p);
        if (k == null) { msg(p, "&cNie należysz do żadnego klanu."); return; }
        if (!can(k, p.getUniqueId(), Perm.WYRZUCANIE)) { msg(p, "&cBrak uprawnień do wyrzucania graczy."); return; }
        if (a.length < 3) { msg(p, "&cUżycie: &6/klan wyrzuc [nick]"); return; }
        UUID u = czlonekPoNicku(k, a[2]);
        if (u == null) { msg(p, "&cTaki gracz nie jest w Twoim klanie."); return; }
        if (k.czyWlasciciel(u) || u.equals(p.getUniqueId())) { msg(p, "&cNie możesz wyrzucić tego gracza."); return; }
        if (k.czyZastepca(u) && !k.czyWlasciciel(p.getUniqueId())) { msg(p, "&cTylko lider może wyrzucić zastępcę."); return; }
        m().wyrzuc(k, u, p.getName());
    }

    void pvp(Player p) {
        Klan k = kl(p);
        if (k == null) { msg(p, "&cNie należysz do żadnego klanu."); return; }
        if (!can(k, p.getUniqueId(), Perm.PVP)) { msg(p, "&cBrak uprawnień do zmiany PvP."); return; }
        boolean now = !pvpWlaczone(k);
        set(p(k, "pvp"), now);
        m().log(k, p.getName() + (now ? " włączył" : " wyłączył") + " PvP w klanie");
        m().wyslij(k, "&7PvP w klanie: " + (now ? "&aWŁĄCZONE" : "&cWYŁĄCZONE"));
    }

    void ustawLidera(Player p, String[] a) {
        Klan k = kl(p);
        if (k == null || !k.czyWlasciciel(p.getUniqueId())) { msg(p, "&cTylko lider klanu może to zrobić."); return; }
        if (a.length < 3) { msg(p, "&cUżycie: &6/klan ustawlidera [nick]"); return; }
        UUID u = czlonekPoNicku(k, a[2]);
        if (u == null || u.equals(p.getUniqueId())) { msg(p, "&cTaki gracz nie jest w Twoim klanie."); return; }
        try {
            Field f = Klan.class.getDeclaredField("wlasciciel");
            f.setAccessible(true);
            f.set(k, u);
            k.zastepcy().remove(u);
            k.zastepcy().add(p.getUniqueId());
            set(p(k, "roles." + u), null);
            m().oznacz();
            m().log(k, p.getName() + " przekazał lidera graczowi " + a[2]);
            m().wyslij(k, "&7Nowym liderem klanu jest &6" + a[2] + "&7.");
        } catch (Exception ex) {
            getLogger().warning("ustawlidera: " + ex);
            msg(p, "&cNie udało się zmienić lidera.");
        }
    }

    @SuppressWarnings("unchecked")
    void zmienNazwe(Player p, String[] a) {
        Klan k = kl(p);
        if (k == null || !k.czyWlasciciel(p.getUniqueId())) { msg(p, "&cTylko lider klanu może zmienić nazwę."); return; }
        if (a.length < 3) { msg(p, "&cUżycie: &6/klan zmiennazwe [nazwa]"); return; }
        FileConfiguration fc = fk.getConfig();
        String nt = a[2].toUpperCase(Locale.ROOT), old = k.tag();
        if (!nt.matches("[A-Z0-9]+") || nt.length() < fc.getInt("klan.min-tag", 4) || nt.length() > fc.getInt("klan.max-tag", 7)) {
            msg(p, "&cNazwa musi mieć &f" + fc.getInt("klan.min-tag", 4) + "-" + fc.getInt("klan.max-tag", 7) + " &cznaków (litery i cyfry).");
            return;
        }
        for (String z : fc.getStringList("klan.zablokowane-tagi")) if (z.equalsIgnoreCase(nt)) { msg(p, "&cTa nazwa jest zablokowana."); return; }
        if (m().klan(nt) != null) { msg(p, "&cKlan o takiej nazwie już istnieje."); return; }
        try {
            Field tf = Klan.class.getDeclaredField("tag");
            tf.setAccessible(true);
            Field kf = KlanManager.class.getDeclaredField("klany");
            kf.setAccessible(true);
            Field gf = KlanManager.class.getDeclaredField("gracze");
            gf.setAccessible(true);
            tf.set(k, nt);
            Map<String, Klan> km = (Map<String, Klan>) kf.get(m());
            km.remove(old);
            km.put(nt, k);
            Map<UUID, String> gm = (Map<UUID, String>) gf.get(m());
            for (UUID u : k.czlonkowie()) gm.put(u, nt);
            for (Klan o : m().wszystkie()) if (o != k && o.sojusznicy().remove(old)) o.sojusznicy().add(nt);
            ConfigurationSection cs = d.getConfigurationSection("clans." + old);
            if (cs != null) {
                for (String key : cs.getKeys(true)) if (!cs.isConfigurationSection(key)) d.set("clans." + nt + "." + key, cs.get(key));
                d.set("clans." + old, null);
                dirty = true;
            }
            m().oznacz();
            fk.odswiezNametagi();
            m().log(k, p.getName() + " zmienił nazwę klanu z " + old + " na " + nt);
            m().wyslij(k, "&7Nazwa klanu zmieniona na &6" + nt + "&7.");
        } catch (Exception ex) {
            getLogger().warning("zmiennazwe: " + ex);
            msg(p, "&cNie udało się zmienić nazwy.");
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

    // ================= PANEL (menu glowne) =================
    void main(Player p, Klan k) {
        Inventory inv = nowe(T.MAIN, k.tag(), 54, "&cPanel");
        long ch = d.getLong(p(k, "event"), 0);
        inv.setItem(13, item(Material.ENDER_EYE, "&d&l" + sc("Zapis na event"), "",
                ch > 0 ? "&8✕ &7Kanał eventowy klanu: &e#" + ch : "&8✕ &7Kanał eventowy: &cbrak", "",
                "&eKliknij &f🖱 &eaby wylosować kanał eventowy", "&edla Twojego klanu!"));
        inv.setItem(21, item(Material.GOLD_BLOCK, "&6&l" + sc("Skarbiec"),
                "&8✕ &5&lSMOCZE ODŁAMKI&8: &dx" + shards(k), "",
                "&8✕ &7Aby wpłacić użyj &e/klan wplac"));
        ItemStack head = item(Material.PLAYER_HEAD, "&6&l" + sc("Członkowie"),
                "&8✕ &7Liczba członków: &f" + k.czlonkowie().size(), "", "&eKliknij &f🖱 &eaby wyświetlić");
        head.setAmount(Math.max(1, Math.min(64, k.czlonkowie().size())));
        inv.setItem(22, head);
        inv.setItem(24, item(Material.COMMAND_BLOCK_MINECART, "&b&l" + sc("Uprawnienia"), "", "&eKliknij &f🖱 &eaby zarządzać uprawnieniami"));
        inv.setItem(31, item(Material.BOOK, "&6&l" + sc("Logi klanu"), "", "&eKliknij &f🖱 &eaby wyświetlić logi"));
        inv.setItem(32, item(Material.NETHER_STAR, "&6&l" + sc("Prestiż klanu"), "", "&eKliknij &f🖱 &eaby wyświetlić"));
        long w = d.getLong(p(k, "recrExpire"), 0);
        inv.setItem(40, item(Material.OAK_SIGN, "&6&l" + sc("Rekrutacja"),
                "&8✕ &7Status: " + (k.rekrutacjaOtwarta() ? "&aOtwarta" : "&cZamknięta"),
                "&8✕ &7Wygasa: &f" + (k.rekrutacjaOtwarta() && w > 0 ? dataTxt(w) : "-"),
                "", "&eKliknij &f🖱 &eaby zarządzać rekrutacją!"));
        p.openInventory(inv);
    }

    // ================= CZLONKOWIE =================
    static final String[] SORT = {"Spędzony czas", "Ranking", "Zabójstwa", "Ostatnio online"};
    static final R[] DRABINA = {R.REKRUT, R.CZLONEK, R.WETERAN, R.ZASTEPCA};

    void members(Player p, Klan k) {
        Inventory inv = nowe(T.MEMBERS, k.tag(), 54, "&cCzłonkowie");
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
            R r = rola(k, u);
            sm.displayName(c(r.kolor + nm));
            long hrs = o.getStatistic(Statistic.PLAY_ONE_MINUTE) / 20 / 3600;
            List<String> lore = new ArrayList<>(List.of(
                    "&8✕ &7Rola: " + r.kolor + r.nazwa,
                    "&8✕ &7Status: " + (o.isOnline() ? "&aOnline" : "&cOffline"),
                    "&8✕ &7Ranking: &f" + fk.ranking().punkty(u),
                    "&8✕ &7Zabójstwa: &f" + fk.ranking().stat(u).zabojstwa,
                    "&8✕ &7Spędzony czas: &f" + hrs + "h",
                    "&8✕ &7Ostatnio online: &f" + (o.isOnline() ? "teraz" : o.getLastSeen() > 0 ? dataTxt(o.getLastSeen()) : "-")));
            if (!u.equals(p.getUniqueId()) && !k.czyWlasciciel(u)) {
                if (k.czyWlasciciel(p.getUniqueId())) { lore.add("&eQ: &7awansuj &8| &eF: &7degraduj"); }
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
        if (!(k.czyWlasciciel(p.getUniqueId()) || k.czyZastepca(p.getUniqueId()))) { msg(p, "&cTylko lider i zastępca widzą logi."); return; }
        Inventory inv = nowe(T.LOGS, k.tag(), 54, "&dLogi klanu");
        List<String> all = new ArrayList<>(k.logi());
        Collections.reverse(all);
        for (int i = 0; i < Math.min(28, all.size()); i++)
            inv.setItem(10 + (i / 7) * 9 + (i % 7), item(Material.PAPER, "&e" + all.get(i)));
        if (all.isEmpty()) inv.setItem(22, item(Material.BARRIER, "&7Brak wpisów"));
        inv.setItem(49, item(Material.BARRIER, "&c&l" + sc("Powrót")));
        p.openInventory(inv);
    }

    // ================= REKRUTACJA =================
    void recr(Player p, Klan k) {
        if (!can(k, p.getUniqueId(), Perm.REKRUTACJA)) { msg(p, "&cBrak uprawnień do zarządzania rekrutacją."); return; }
        Inventory inv = nowe(T.RECR, k.tag(), 27, "&6Rekrutacja klanu");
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
        Inventory inv = nowe(T.RECRLIST, "", 54, "&6Otwarte rekrutacje");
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
        Inventory inv = nowe(T.PRESTIGE, k.tag(), 45, "&6Prestiż klanu");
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
        set("mission.type", all[rnd.nextInt(all.length)].name());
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
                set("players." + u + ".coins", coins(UUID.fromString(u)) + 1);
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
        if (a != null && a != b) {
            // bonus: drop smoczych odlamkow po zabojstwie
            double mult = bonusVal(a, "smoki");
            if (mult > 1) for (ItemStack dr : e.getDrops()) {
                if (dr != null && shardId().equals(ev.items().idOf(dr))) dr.setAmount(Math.min(64, losuj(dr.getAmount() * mult)));
            }
        }
        if (a != null && a == b) return;
        if (!zabici.computeIfAbsent(kil.getUniqueId(), x -> new HashSet<>()).add(v.getUniqueId())) return;
        postep(kil, Misja.ZABIJAJ_GRACZY, 1);
    }

    int losuj(double v) {
        int n = (int) v;
        if (rnd.nextDouble() < v - n) n++;
        return Math.max(1, n);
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

    // ================= TYTUL "ZABOJSTWO" =================
    static final String[] GRAD = {"#F50000", "#F81E0E", "#FA3C1C", "#FD5A29", "#FF7837", "#FF5A29", "#FF3C1C", "#FF1E0E", "#FF0000"};
    static final String SLOWO = "\u1d22\u1d00\u0299\u1d0f\u1d0a\ua731\u1d1b\u1d21\u1d0f"; // ᴢᴀʙᴏᴊꜱᴛᴡᴏ
    final Map<UUID, Integer> przed = new HashMap<>();

    // przed obsluga rankingu w FirestarKlany zapamietujemy punkty zabojcy
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeathPre(PlayerDeathEvent e) {
        Player kil = e.getEntity().getKiller();
        if (kil != null) przed.put(kil.getUniqueId(), fk.ranking().punkty(kil.getUniqueId()));
    }

    // po obsludze rankingu liczymy ile punktow wpadlo i pokazujemy tytul
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeathPost(PlayerDeathEvent e) {
        Player v = e.getEntity(), kil = v.getKiller();
        if (kil == null) return;
        Integer before = przed.remove(kil.getUniqueId());
        if (kil.equals(v) || !getConfig().getBoolean("zabojstwo-tytul", true)) return;
        int now = fk.ranking().punkty(kil.getUniqueId());
        tytulZabojstwo(kil, before == null ? 0 : now - before, now);
    }

    void tytulZabojstwo(Player p, int gain, int now) {
        Component sub = c("&a" + (gain >= 0 ? "+" : "") + gain + " pkt &8| &7obecnie: &f" + now + " pkt");
        new BukkitRunnable() {
            int i = 0;
            @Override
            public void run() {
                if (!p.isOnline()) { cancel(); return; }
                i++;
                Component t = Component.empty();
                for (int j = 0; j < i; j++)
                    t = t.append(Component.text(String.valueOf(SLOWO.charAt(j)), TextColor.fromHexString(GRAD[j]), TextDecoration.BOLD));
                boolean last = i >= SLOWO.length();
                p.showTitle(Title.title(t, sub, Title.Times.times(Duration.ZERO,
                        Duration.ofMillis(last ? 2500 : 400), Duration.ofMillis(last ? 500 : 0))));
                p.playSound(p.getLocation(), last ? Sound.ENTITY_PLAYER_LEVELUP : Sound.UI_BUTTON_CLICK, 0.6f, last ? 1.2f : 1.6f);
                if (last) cancel();
            }
        }.runTaskTimer(Plus.this, 1L, 2L);
    }

    // ================= PVP W KLANIE =================
    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onPvp(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player v)) return;
        Player att = null;
        if (e.getDamager() instanceof Player pl) att = pl;
        else if (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player pl2) att = pl2;
        if (att == null || att.equals(v)) return;
        Klan a = kl(att);
        if (a != null && a == kl(v) && !pvpWlaczone(a)) e.setCancelled(true);
    }

    // ================= BONUSY =================
    int bonusIdx(Klan k, Bonus b) {
        int lvl = level(k), idx = -1;
        for (int i = 0; i < b.lv().length; i++) if (b.lv()[i] <= lvl) idx = i;
        return idx;
    }

    boolean bonusAktywny(Klan k, Bonus b) { return d.getLong(p(k, "bonus." + b.id()), 0) > System.currentTimeMillis(); }

    // wartosc bonusu dla klanu (0 gdy nieaktywny / za niski prestiz). Do uzycia tez przez inne pluginy.
    public double bonusVal(Klan k, String id) {
        if (k == null) return 0;
        for (Bonus b : BONUSY) if (b.id().equals(id) && bonusAktywny(k, b)) {
            int i = bonusIdx(k, b);
            return i < 0 ? 0 : b.val()[i];
        }
        return 0;
    }

    void bonusy(Player p, Klan k) {
        Inventory inv = nowe(T.BONUS, k.tag(), 45, "&6Bonusy klanowe");
        int lvl = level(k);
        inv.setItem(13, item(Material.NETHER_STAR, "&6&l" + sc("Prestiż klanu"),
                "&8✕ &7Aktualny prestiż: &e" + lvl + "★", "&8✕ &7Posiadasz: &6" + coins(p.getUniqueId()) + " ⛁"));
        long now = System.currentTimeMillis();
        for (int i = 0; i < BONUSY.size(); i++) {
            Bonus b = BONUSY.get(i);
            long until = d.getLong(p(k, "bonus." + b.id()), 0);
            List<String> lore = new ArrayList<>();
            lore.add("&8✕ &7Status: " + (until > now ? "&aAktywny &7(jeszcze " + dur(until - now) + ")" : "&cNieaktywny"));
            lore.add("");
            if (b.perk()) { lore.add("&7Wzmacnia bonusy posiadanych perków"); lore.add("&7z kategorii wymienionych poniżej."); lore.add(""); }
            lore.add("&8✕ &7Poziomy bonusu:");
            for (int j = 0; j < b.lv().length; j++)
                lore.add("&8– " + (lvl >= b.lv()[j] ? "&aOd " : "&cOd ") + b.lv()[j] + "&6★ &8– " + b.disp()[j]);
            lore.add("");
            lore.add("&8✕ &7Prestiż klanu: &e" + lvl + "★");
            lore.add("&8✕ &7Posiadasz: &e" + coins(p.getUniqueId()) + " ⛁");
            lore.add("&8✕ &7Cena: &e" + b.cost() + " ⛁ &7(czas trwania " + b.hours() + "h)");
            lore.add("");
            lore.add("&aKliknij &f🖱 &aaby zakupić bonus!");
            inv.setItem(BONUS_SLOTS[i], item(b.mat(), sc(b.name()), lore.toArray(new String[0])));
        }
        inv.setItem(40, item(Material.BARRIER, "&c&l" + sc("Powrót")));
        p.openInventory(inv);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDropBonus(BlockDropItemEvent e) {
        String n = e.getBlockState().getType().name();
        if (!(n.endsWith("_ORE") || n.equals("ANCIENT_DEBRIS"))) return;
        double mult = bonusVal(kl(e.getPlayer()), "dropu");
        if (mult <= 1) return;
        for (Item it : e.getItems()) {
            ItemStack st = it.getItemStack();
            st.setAmount(Math.min(64, losuj(st.getAmount() * mult)));
            it.setItemStack(st);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEat(PlayerItemConsumeEvent e) {
        ItemStack st = e.getItem();
        if (st.getType() != Material.GOLDEN_APPLE || ev.items().idOf(st) != null) return;
        double chance = bonusVal(kl(e.getPlayer()), "kokos");
        if (chance <= 0 || rnd.nextDouble() * 100 >= chance) return;
        Player pl = e.getPlayer();
        pl.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20 * 20, 1));
        pl.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 120 * 20, 4));
        pl.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 10 * 20, 1));
        pl.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 300 * 20, 0));
        pl.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 300 * 20, 0));
        raw(pl, "&d&lBonus klanowy! &7Otrzymujesz efekty kokosa.");
    }

    // ================= UPRAWNIENIA =================
    void perms(Player p, Klan k) {
        if (!k.czyWlasciciel(p.getUniqueId())) { msg(p, "&cTylko lider może zarządzać uprawnieniami."); return; }
        Inventory inv = nowe(T.PERMS, k.tag(), 54, "&bZarządzanie uprawnieniami");
        H h = (H) inv.getHolder();
        Perm[] ps = Perm.values();
        for (int i = 0; i < ps.length; i++) {
            Perm pm = ps[i];
            List<String> lore = new ArrayList<>();
            for (R r : R.values())
                lore.add("&8✕ " + r.kolor + r.nazwa + " &8- " + (ma(k, r, pm) ? "&a✔" : "&c✖"));
            lore.add("");
            lore.add("&eKliknij, aby &6zarządzać uprawnieniami tej roli");
            inv.setItem(PERM_SLOTS[i], item(pm.ikona, "&f" + pm.nazwa, lore.toArray(new String[0])));
            h.slotTag.put(PERM_SLOTS[i], pm.name());
        }
        inv.setItem(49, item(Material.BARRIER, "&c&l" + sc("Powrót")));
        p.openInventory(inv);
    }

    void permRole(Player p, Klan k, Perm pm) {
        Inventory inv = nowe(T.PERM1, k.tag(), 27, "&b" + pm.nazwa);
        H h = (H) inv.getHolder();
        h.extra = pm.name();
        R[] rs = {R.ZASTEPCA, R.WETERAN, R.CZLONEK, R.REKRUT};
        int[] sl = {10, 12, 14, 16};
        for (int i = 0; i < rs.length; i++) {
            boolean on = ma(k, rs[i], pm);
            inv.setItem(sl[i], item(on ? Material.LIME_DYE : Material.RED_DYE, rs[i].kolor + rs[i].nazwa,
                    "&8✕ &7" + pm.nazwa + ": " + (on ? "&aTAK" : "&cNIE"), "", "&eKliknij, aby zmienić"));
            h.slotTag.put(sl[i], rs[i].name());
        }
        inv.setItem(22, item(Material.BARRIER, "&c&l" + sc("Powrót")));
        p.openInventory(inv);
    }

    // ================= EVENT =================
    void event(Player p, Klan k) {
        if (!can(k, p.getUniqueId(), Perm.EVENT)) { msg(p, "&cBrak uprawnień do zapisu na event."); return; }
        long cur = d.getLong(p(k, "event"), 0);
        if (cur > 0) { msg(p, "&7Twój klan ma już kanał eventowy: &e#" + cur); return; }
        int max = getConfig().getInt("event.kanaly", 10);
        Set<Integer> used = new HashSet<>();
        for (Klan o : m().wszystkie()) { long ch = d.getLong(p(o, "event"), 0); if (ch > 0) used.add((int) ch); }
        List<Integer> free = new ArrayList<>();
        for (int i = 1; i <= max; i++) if (!used.contains(i)) free.add(i);
        int pick = free.isEmpty() ? 1 + rnd.nextInt(max) : free.get(rnd.nextInt(free.size()));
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
                    case 13 -> { event(p, k); main(p, k); }
                    case 22 -> members(p, k);
                    case 24 -> perms(p, k);
                    case 31 -> logi(p, k);
                    case 32 -> prestiz(p, k);
                    case 40 -> recr(p, k);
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
                if (ct == ClickType.DROP || ct == ClickType.CONTROL_DROP || ct == ClickType.SWAP_OFFHAND) {
                    if (!k.czyWlasciciel(p.getUniqueId())) return;
                    R cur = rola(k, u);
                    int idx = Arrays.asList(DRABINA).indexOf(cur);
                    int ni = (ct == ClickType.SWAP_OFFHAND) ? idx - 1 : idx + 1;
                    if (ni < 0 || ni >= DRABINA.length) return;
                    setRola(k, u, DRABINA[ni]);
                    m().log(k, p.getName() + " zmienił rolę " + Bukkit.getOfflinePlayer(u).getName() + " na " + DRABINA[ni].nazwa);
                    members(p, k);
                } else if (ct == ClickType.SHIFT_RIGHT) {
                    if (!can(k, p.getUniqueId(), Perm.WYRZUCANIE)) { msg(p, "&cBrak uprawnień."); return; }
                    if (k.czyZastepca(u) && !k.czyWlasciciel(p.getUniqueId())) { msg(p, "&cTylko lider może wyrzucić zastępcę."); return; }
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
                if (s == 40) { prestiz(p, k); return; }
                int idx = -1;
                for (int i = 0; i < BONUS_SLOTS.length; i++) if (BONUS_SLOTS[i] == s) idx = i;
                if (idx < 0) return;
                if (!can(k, p.getUniqueId(), Perm.BONUSY)) { msg(p, "&cBrak uprawnień do kupowania bonusów."); return; }
                Bonus b = BONUSY.get(idx);
                int cn = coins(p.getUniqueId());
                if (cn < b.cost()) { msg(p, "&cNie masz wystarczająco monet (&6" + cn + "&c/&6" + b.cost() + "&c)."); return; }
                set("players." + p.getUniqueId() + ".coins", cn - b.cost());
                long now = System.currentTimeMillis();
                set(p(k, "bonus." + b.id()), Math.max(now, d.getLong(p(k, "bonus." + b.id()), 0)) + b.hours() * 3600_000L);
                String plain = LS.serialize(c(b.name())).replaceAll("&.", "");
                m().log(k, p.getName() + " kupił bonus " + plain);
                m().wyslij(k, "&a" + p.getName() + " &7aktywował bonus klanowy: " + b.name().replace("&l", "") + " &7(" + b.hours() + "h).");
                bonusy(p, k);
            }
            case PERMS -> {
                if (!k.czyWlasciciel(p.getUniqueId())) { p.closeInventory(); return; }
                if (s == 49) { main(p, k); return; }
                String pn = h.slotTag.get(s);
                if (pn != null) permRole(p, k, Perm.valueOf(pn));
            }
            case PERM1 -> {
                if (!k.czyWlasciciel(p.getUniqueId())) { p.closeInventory(); return; }
                if (s == 22) { perms(p, k); return; }
                String rn = h.slotTag.get(s);
                if (rn == null || h.extra == null) return;
                R r = R.valueOf(rn);
                Perm pm = Perm.valueOf(h.extra);
                set(p(k, "perms." + r.name() + "." + pm.name()), !ma(k, r, pm));
                permRole(p, k, pm);
            }
        }
    }

    // ================= /klanplus =================
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String l, String[] a) {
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
