package de.bloodlines;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

/** Gesamte Spiellogik: Familien, Alter, Tod, Wiedergeburt, Anfragen. */
public final class Manager {
    public static final List<NamedTextColor> PALETTE = List.of(
            NamedTextColor.RED, NamedTextColor.DARK_RED, NamedTextColor.GOLD, NamedTextColor.YELLOW,
            NamedTextColor.GREEN, NamedTextColor.DARK_GREEN, NamedTextColor.AQUA, NamedTextColor.DARK_AQUA,
            NamedTextColor.BLUE, NamedTextColor.LIGHT_PURPLE, NamedTextColor.DARK_PURPLE);

    public record Request(String type, UUID from, UUID to, long expires) {
    }

    private final Bloodlines plugin;
    private final Data data;
    private final Random rnd = new Random();
    private final Map<String, Request> requests = new ConcurrentHashMap<>();
    private final Set<UUID> familyChat = ConcurrentHashMap.newKeySet();

    public Manager(Bloodlines plugin, Data data) {
        this.plugin = plugin;
        this.data = data;
    }

    private FileConfiguration cfg() {
        return plugin.getConfig();
    }

    public Data data() {
        return data;
    }

    // ------------------------------------------------------------------ Lookup

    public Profile profile(UUID id) {
        return data.profiles.get(id);
    }

    public Profile byName(String name) {
        for (Profile p : data.profiles.values()) {
            if (p.name.equalsIgnoreCase(name)) return p;
        }
        return null;
    }

    public Family family(Profile p) {
        return p == null ? null : data.families.get(p.familyId);
    }

    public Family familyByName(String name) {
        for (Family f : data.families.values()) {
            if (f.name.equalsIgnoreCase(name)) return f;
        }
        return null;
    }

    public List<Profile> members(int familyId) {
        List<Profile> out = new ArrayList<>();
        for (Profile p : data.profiles.values()) {
            if (p.familyId == familyId) out.add(p);
        }
        return out;
    }

    public int count(int familyId) {
        int n = 0;
        for (Profile p : data.profiles.values()) {
            if (p.familyId == familyId) n++;
        }
        return n;
    }

    public int maxSize() {
        return cfg().getInt("family.max-size", 5);
    }

    public boolean related(Profile a, Profile b) {
        return b.id.equals(a.parentA) || b.id.equals(a.parentB)
                || a.id.equals(b.parentA) || a.id.equals(b.parentB);
    }

    public Set<UUID> familyChatSet() {
        return familyChat;
    }

    // ------------------------------------------------------------------ Stufen

    private double untilHours(Stage s) {
        double def = switch (s) {
            case BABY -> 2;
            case CHILD -> 8;
            case TEEN -> 16;
            case ADULT -> Double.MAX_VALUE;
        };
        if (s == Stage.ADULT) return def;
        return cfg().getDouble("stages." + s.key + ".until-hours", def);
    }

    public Stage stageFor(long ageSeconds) {
        double h = ageSeconds / 3600.0;
        if (h < untilHours(Stage.BABY)) return Stage.BABY;
        if (h < untilHours(Stage.CHILD)) return Stage.CHILD;
        if (h < untilHours(Stage.TEEN)) return Stage.TEEN;
        return Stage.ADULT;
    }

    /** Sekunden bis zur naechsten Stufe, -1 bei Erwachsenen. */
    public long secondsToNext(Profile p) {
        Stage s = stageFor(p.ageSeconds);
        if (s == Stage.ADULT) return -1;
        return (long) (untilHours(s) * 3600) - p.ageSeconds;
    }

    public long ageAtStageStart(Stage s) {
        return switch (s) {
            case BABY -> 0;
            case CHILD -> (long) (untilHours(Stage.BABY) * 3600);
            case TEEN -> (long) (untilHours(Stage.CHILD) * 3600);
            case ADULT -> (long) (untilHours(Stage.TEEN) * 3600);
        };
    }

    public double scaleOf(Stage s) {
        return cfg().getDouble("stages." + s.key + ".scale", 1.0);
    }

    public void applyStage(Player p, Profile pr) {
        Stage s = stageFor(pr.ageSeconds);
        pr.stage = s;
        AttributeInstance scale = p.getAttribute(Attribute.SCALE);
        if (scale != null) scale.setBaseValue(scaleOf(s));
        AttributeInstance hp = p.getAttribute(Attribute.MAX_HEALTH);
        if (hp != null) {
            double max = cfg().getDouble("stages." + s.key + ".health", 20);
            hp.setBaseValue(max);
            if (!p.isDead() && p.getHealth() > max) p.setHealth(max);
        }
    }

    // ------------------------------------------------------------------ Familien

    private NamedTextColor pickColor() {
        int best = Integer.MAX_VALUE;
        List<NamedTextColor> cands = new ArrayList<>();
        for (NamedTextColor c : PALETTE) {
            int used = 0;
            for (Family f : data.families.values()) if (f.color == c) used++;
            if (used < best) {
                best = used;
                cands.clear();
            }
            if (used == best) cands.add(c);
        }
        return cands.get(rnd.nextInt(cands.size()));
    }

    public Family createFamily() {
        List<String> all = cfg().getStringList("family.names");
        if (all.isEmpty()) all = List.of("House");
        Set<String> used = new HashSet<>();
        for (Family f : data.families.values()) used.add(f.name.toLowerCase());
        List<String> pool = new ArrayList<>();
        for (String n : all) if (!used.contains(n.toLowerCase())) pool.add(n);

        String name;
        if (!pool.isEmpty()) {
            name = pool.get(rnd.nextInt(pool.size()));
        } else {
            String base = all.get(rnd.nextInt(all.size()));
            int n = 2;
            while (used.contains((base + " " + n).toLowerCase())) n++;
            name = base + " " + n;
        }
        Family f = new Family(data.nextFamilyId++, name, pickColor());
        data.families.put(f.id, f);
        return f;
    }

    /** Entfernt Familien ohne Mitglieder. */
    public void cleanupFamilies() {
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Family f : new ArrayList<>(data.families.values())) {
            if (count(f.id) == 0) {
                data.families.remove(f.id);
                Team t = sb.getTeam("bl_" + f.id);
                if (t != null) t.unregister();
            }
        }
    }

    /** Waehlt eine Familie mit freiem Platz oder erstellt eine neue. */
    public Family pickFamily(int excludeId, boolean fillFirst) {
        cleanupFamilies();
        List<Family> open = new ArrayList<>();
        for (Family f : data.families.values()) {
            if (f.id != excludeId && count(f.id) < maxSize()) open.add(f);
        }
        if (open.isEmpty() && excludeId > 0) {
            for (Family f : data.families.values()) {
                if (count(f.id) < maxSize()) open.add(f);
            }
        }
        if (open.isEmpty()) return createFamily();

        if (fillFirst) {
            int best = -1;
            List<Family> top = new ArrayList<>();
            for (Family f : open) {
                int c = count(f.id);
                if (c > best) {
                    best = c;
                    top.clear();
                }
                if (c == best) top.add(f);
            }
            return top.get(rnd.nextInt(top.size()));
        }
        return open.get(rnd.nextInt(open.size()));
    }

    public void ensureHead(Family f) {
        Profile h = f.head == null ? null : profile(f.head);
        if (h != null && h.familyId == f.id) return;
        Profile best = null;
        for (Profile p : members(f.id)) {
            if (best == null || p.ageSeconds > best.ageSeconds) best = p;
        }
        f.head = best == null ? null : best.id;
    }

    // ------------------------------------------------------------------ Anzeige

    private void removeFromTeams(String entry) {
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Team t : new ArrayList<>(sb.getTeams())) {
            if (t.getName().startsWith("bl_") && t.hasEntry(entry)) t.removeEntry(entry);
        }
    }

    public void cleanupTeams() {
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Team t : new ArrayList<>(sb.getTeams())) {
            if (t.getName().startsWith("bl_")) t.unregister();
        }
    }

    /** Team (Namensschild/Tab), Anzeigename und Groesse eines Spielers aktualisieren. */
    public void refresh(Player p) {
        Profile pr = profile(p.getUniqueId());
        if (pr == null) return;
        removeFromTeams(p.getName());
        Family f = family(pr);
        if (f == null) {
            p.displayName(null);
            return;
        }
        ensureHead(f);

        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        Team t = sb.getTeam("bl_" + f.id);
        if (t == null) t = sb.registerNewTeam("bl_" + f.id);
        t.color(f.color);
        t.suffix(Component.text(" " + f.name, f.color));
        t.addEntry(p.getName());

        Component dn = Component.text(p.getName(), f.color).append(Component.text(" " + f.name, f.color));
        if (pr.bastard) {
            dn = dn.append(Component.text(" (" + cfg().getString("bastard-tag", "Bastard") + ")", NamedTextColor.GRAY));
        }
        p.displayName(dn);
        applyStage(p, pr);
    }

    public void refreshFamily(Family f) {
        for (Profile m : members(f.id)) {
            Player p = Bukkit.getPlayer(m.id);
            if (p != null) refresh(p);
        }
    }

    public void refreshAll() {
        for (Player p : Bukkit.getOnlinePlayers()) refresh(p);
    }

    public Component nameOf(Profile pr) {
        Family f = family(pr);
        if (f == null) return Component.text(pr.name, NamedTextColor.GRAY);
        return Component.text(pr.name + " " + f.name, f.color);
    }

    // ------------------------------------------------------------------ Join / Geburt

    public void onJoin(Player p) {
        Profile pr = profile(p.getUniqueId());
        if (pr == null) {
            firstJoin(p);
            return;
        }
        pr.name = p.getName();
        if (pr.rebirthAt > 0) {
            if (System.currentTimeMillis() >= pr.rebirthAt) {
                rebirth(p, pr);
            } else {
                p.kick(deathKickMessage(pr));
                return;
            }
        }
        if (pr.familyId <= 0 || family(pr) == null) {
            // Sicherheitsnetz, falls Familie fehlt
            pr.familyId = pickFamily(-1, true).id;
        }
        refresh(p);
    }

    private void firstJoin(Player p) {
        Profile pr = new Profile(p.getUniqueId(), p.getName());
        data.profiles.put(pr.id, pr);
        boolean baby = "BABY".equalsIgnoreCase(cfg().getString("first-join-stage", "ADULT"));
        if (baby) {
            pr.ageSeconds = 0;
            assignBirth(pr);
        } else {
            pr.ageSeconds = ageAtStageStart(Stage.ADULT) + 60;
            pr.familyId = pickFamily(-1, true).id;
        }
        refresh(p);
        Family f = family(pr);
        Bukkit.broadcast(Msg.PREFIX.append(Component.text(p.getName() + " ", NamedTextColor.WHITE))
                .append(Component.text(baby ? "wurde in die Familie " : "gehört jetzt zur Familie ", NamedTextColor.GRAY))
                .append(Component.text(f.name, f.color))
                .append(Component.text(baby ? " geboren." : ".", NamedTextColor.GRAY)));
        data.save();
    }

    private void expireBirths() {
        long ttl = (long) (cfg().getDouble("children.pending-expire-hours", 72) * 3600_000L);
        long now = System.currentTimeMillis();
        data.births.removeIf(b -> b.createdAt() + ttl < now);
    }

    /** Weist einem neu Geborenen (Neuspieler als Baby oder Wiedergeburt) eine Familie zu. */
    private void assignBirth(Profile pr) {
        pr.familyId = -1;
        expireBirths();
        PendingBirth pb = data.births.isEmpty() ? null : data.births.get(0);
        if (pb != null) {
            data.births.remove(pb);
            Family fam = null;
            for (UUID par : new UUID[]{pb.a(), pb.b()}) {
                Profile pp = profile(par);
                if (pp != null && pp.familyId > 0 && count(pp.familyId) < maxSize()) {
                    fam = data.families.get(pp.familyId);
                    break;
                }
            }
            if (fam == null) fam = pickFamily(cfg().getBoolean("death.avoid-old-family", true) ? pr.lastFamily : -1, false);
            pr.familyId = fam.id;
            pr.parentA = pb.a();
            pr.parentB = pb.b();
            pr.bastard = pb.bastard();
            for (UUID par : new UUID[]{pb.a(), pb.b()}) {
                Player pl = Bukkit.getPlayer(par);
                if (pl != null) {
                    Msg.ok(pl, "Euer Kind " + pr.name + " wurde geboren" + (pr.bastard ? " (unehelich)." : "!"));
                }
            }
        } else {
            Family fam = pickFamily(cfg().getBoolean("death.avoid-old-family", true) ? pr.lastFamily : -1, false);
            pr.familyId = fam.id;
            pr.parentA = null;
            pr.parentB = null;
            pr.bastard = false;
        }
    }

    // ------------------------------------------------------------------ Tod / Wiedergeburt

    public Component deathKickMessage(Profile pr) {
        long left = pr.rebirthAt - System.currentTimeMillis();
        return Component.text("Du bist gestorben.\n", NamedTextColor.RED)
                .append(Component.text("Deine Seele wird in " + Msg.duration(left) + " als Baby wiedergeboren.",
                        NamedTextColor.GRAY));
    }

    public void onDeath(Player p) {
        if (p.hasPermission("bloodlines.bypass")) return;
        Profile pr = profile(p.getUniqueId());
        if (pr == null || pr.rebirthAt > 0 || pr.familyId <= 0) return;

        Family old = family(pr);
        pr.deaths++;
        pr.lastFamily = pr.familyId;
        pr.familyId = -1;
        pr.rebirthAt = System.currentTimeMillis() + cfg().getLong("death.ban-minutes", 240) * 60_000L;
        endRelationships(pr);
        data.births.removeIf(b -> b.a().equals(pr.id) || b.b().equals(pr.id));
        familyChat.remove(pr.id);
        removeFromTeams(p.getName());
        if (old != null) ensureHead(old);
        cleanupFamilies();

        Component who = Component.text(p.getName(), old != null ? old.color : NamedTextColor.GRAY)
                .append(old != null ? Component.text(" " + old.name, old.color) : Component.empty());
        Bukkit.broadcast(Msg.PREFIX.append(Component.text("† ", NamedTextColor.DARK_GRAY)).append(who)
                .append(Component.text(" ist gestorben und kehrt in "
                        + Msg.duration(pr.rebirthAt - System.currentTimeMillis()) + " als Baby zurück.", NamedTextColor.GRAY)));
        data.save();

        long delay = cfg().getLong("death.kick-delay-ticks", 30);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            if (pr.rebirthAt <= System.currentTimeMillis()) return;
            if (p.isDead()) p.spigot().respawn();
            p.kick(deathKickMessage(pr));
        }, delay);
    }

    private void rebirth(Player p, Profile pr) {
        pr.rebirthAt = 0;
        pr.ageSeconds = 0;
        pr.spouse = null;
        pr.consorts.clear();
        assignBirth(pr);
        refresh(p);
        p.setHealth(Math.min(p.getHealth(), cfg().getDouble("stages.baby.health", 10)));
        Family f = family(pr);
        Bukkit.broadcast(Msg.PREFIX.append(Component.text(p.getName() + " ", NamedTextColor.WHITE))
                .append(Component.text("wurde als Baby in die Familie ", NamedTextColor.GRAY))
                .append(Component.text(f.name, f.color))
                .append(Component.text(" geboren" + (pr.bastard ? " (unehelich)." : "."), NamedTextColor.GRAY)));
        data.save();
    }

    /** Beendet Ehe und Konkubinate eines Toten. */
    private void endRelationships(Profile pr) {
        if (pr.spouse != null) {
            Profile sp = profile(pr.spouse);
            if (sp != null && pr.id.equals(sp.spouse)) {
                sp.spouse = null;
                Player pl = Bukkit.getPlayer(sp.id);
                if (pl != null) Msg.info(pl, pr.name + " ist gestorben. Du bist jetzt Witwe/Witwer.");
            }
            pr.spouse = null;
        }
        for (UUID c : new ArrayList<>(pr.consorts)) {
            Profile cp = profile(c);
            if (cp != null) cp.consorts.remove(pr.id);
        }
        pr.consorts.clear();
    }

    // ------------------------------------------------------------------ Alterung

    public void startTasks() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickAging, 100L, 100L);
        Bukkit.getScheduler().runTaskTimer(plugin, data::save, 6000L, 6000L);
    }

    private void tickAging() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Profile pr = profile(p.getUniqueId());
            if (pr == null || pr.rebirthAt > 0 || pr.familyId <= 0) continue;
            if (pr.stage == Stage.ADULT && stageFor(pr.ageSeconds) == Stage.ADULT) continue; // Erwachsene altern nicht
            pr.ageSeconds += 5;
            Stage now = stageFor(pr.ageSeconds);
            if (now != pr.stage) {
                applyStage(p, pr);
                Msg.ok(p, "Du bist gewachsen und jetzt: " + now.label + "!");
                Family f = family(pr);
                if (f != null && now == Stage.ADULT) {
                    Bukkit.broadcast(Msg.PREFIX.append(nameOf(pr))
                            .append(Component.text(" ist jetzt erwachsen.", NamedTextColor.GRAY)));
                }
            }
        }
    }

    // ------------------------------------------------------------------ Anfragen

    public void putRequest(String type, UUID from, UUID to) {
        long ttl = cfg().getLong("marriage.request-timeout-seconds", 60) * 1000L;
        requests.put(type + ":" + to, new Request(type, from, to, System.currentTimeMillis() + ttl));
    }

    /** Holt und entfernt eine offene Anfrage, null falls keine/abgelaufen. */
    public Request takeRequest(String type, UUID to) {
        Request r = requests.remove(type + ":" + to);
        if (r == null || r.expires() < System.currentTimeMillis()) return null;
        return r;
    }

    // ------------------------------------------------------------------ Admin

    public void reload() {
        plugin.reloadConfig();
        refreshAll();
    }

    public void setStage(Profile pr, Stage s) {
        pr.ageSeconds = ageAtStageStart(s) + (s == Stage.ADULT ? 60 : 0);
        Player p = Bukkit.getPlayer(pr.id);
        if (p != null) refresh(p);
    }
}
