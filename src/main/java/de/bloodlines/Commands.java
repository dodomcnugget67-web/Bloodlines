package de.bloodlines;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public final class Commands implements CommandExecutor, TabCompleter {
    private final Manager mgr;

    public Commands(Manager mgr) {
        this.mgr = mgr;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        switch (cmd.getName().toLowerCase()) {
            case "bloodlines" -> admin(sender, a);
            default -> {
                if (!(sender instanceof Player p)) {
                    Msg.err(sender, "Nur für Spieler.");
                    return true;
                }
                Profile me = mgr.profile(p.getUniqueId());
                if (me == null || me.familyId <= 0) {
                    Msg.err(p, "Du gehörst gerade zu keiner Familie.");
                    return true;
                }
                switch (cmd.getName().toLowerCase()) {
                    case "family" -> family(p, me, a);
                    case "marriage" -> marriage(p, me, a);
                    case "consort" -> consort(p, me, a);
                    case "child" -> child(p, me, a);
                    case "age" -> age(p, me);
                    case "fc" -> familyChat(p, me, a);
                    default -> {
                    }
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ /family

    private void family(Player p, Profile me, String[] a) {
        String sub = a.length == 0 ? "info" : a[0].toLowerCase();
        Family f = mgr.family(me);
        switch (sub) {
            case "info" -> showFamily(p, f);
            case "list" -> {
                Msg.info(p, "Alle Familien:");
                for (Family x : mgr.data().families.values()) {
                    p.sendMessage(Component.text(" • " + x.name, x.color)
                            .append(Component.text(" (" + mgr.count(x.id) + "/" + mgr.maxSize() + ")", NamedTextColor.GRAY)));
                }
            }
            case "me" -> showMe(p, me);
            case "rename" -> {
                if (!isHead(f, me)) {
                    Msg.err(p, "Nur das Familienoberhaupt darf das.");
                    return;
                }
                if (a.length < 2 || !a[1].matches("[\\p{L}]{3,16}")) {
                    Msg.err(p, "Nutze: /family rename <Name> (3-16 Buchstaben)");
                    return;
                }
                Family other = mgr.familyByName(a[1]);
                if (other != null && other.id != f.id) {
                    Msg.err(p, "Diesen Familiennamen gibt es schon.");
                    return;
                }
                f.name = a[1];
                mgr.refreshFamily(f);
                mgr.data().save();
                Msg.ok(p, "Eure Familie heißt jetzt " + f.name + ".");
            }
            case "color" -> {
                if (!isHead(f, me)) {
                    Msg.err(p, "Nur das Familienoberhaupt darf das.");
                    return;
                }
                NamedTextColor c = a.length < 2 ? null : NamedTextColor.NAMES.value(a[1].toLowerCase());
                if (c == null || !Manager.PALETTE.contains(c)) {
                    List<String> names = new ArrayList<>();
                    for (NamedTextColor x : Manager.PALETTE) names.add(Msg.colorName(x));
                    Msg.err(p, "Nutze: /family color <" + String.join("|", names) + ">");
                    return;
                }
                f.color = c;
                mgr.refreshFamily(f);
                mgr.data().save();
                Msg.ok(p, "Familienfarbe geändert.");
            }
            default -> Msg.info(p, "/family [info|list|me|rename <name>|color <farbe>]");
        }
    }

    private boolean isHead(Family f, Profile me) {
        mgr.ensureHead(f);
        return me.id.equals(f.head);
    }

    private void showFamily(Player p, Family f) {
        mgr.ensureHead(f);
        p.sendMessage(Component.text("══ Familie " + f.name + " ══", f.color));
        for (Profile m : mgr.members(f.id)) {
            Component line = Component.text(" • ", NamedTextColor.GRAY)
                    .append(Component.text(m.name, f.color));
            if (m.id.equals(f.head)) line = line.append(Component.text(" ♛", NamedTextColor.GOLD));
            line = line.append(Component.text(" [" + m.stage.label + "]", NamedTextColor.GRAY));
            if (m.bastard) {
                line = line.append(Component.text(" (" + Bloodlines.getPlugin(Bloodlines.class).getConfig()
                        .getString("bastard-tag", "Bastard") + ")", NamedTextColor.DARK_GRAY));
            }
            Profile sp = m.spouse == null ? null : mgr.profile(m.spouse);
            if (sp != null) line = line.append(Component.text(" ❤ " + sp.name, NamedTextColor.RED));
            if (Bukkit.getPlayer(m.id) != null) line = line.append(Component.text(" ●", NamedTextColor.GREEN));
            p.sendMessage(line);
        }
    }

    private void showMe(Player p, Profile me) {
        Family f = mgr.family(me);
        p.sendMessage(Component.text("══ " + me.name + " " + f.name + " ══", f.color));
        Msg.info(p, "Stufe: " + me.stage.label + (me.bastard ? " (unehelich)" : ""));
        Msg.info(p, "Eltern: " + nameOrDash(me.parentA) + " & " + nameOrDash(me.parentB));
        Msg.info(p, "Ehepartner: " + nameOrDash(me.spouse));
        List<String> cs = new ArrayList<>();
        for (UUID c : me.consorts) cs.add(nameOrDash(c));
        Msg.info(p, "Konkubinen: " + (cs.isEmpty() ? "-" : String.join(", ", cs)));
        List<String> kids = new ArrayList<>();
        for (Profile k : mgr.data().profiles.values()) {
            if (me.id.equals(k.parentA) || me.id.equals(k.parentB)) kids.add(k.name + (k.bastard ? " (B)" : ""));
        }
        Msg.info(p, "Kinder: " + (kids.isEmpty() ? "-" : String.join(", ", kids)));
        Msg.info(p, "Tode: " + me.deaths);
    }

    private String nameOrDash(UUID id) {
        if (id == null) return "-";
        Profile pr = mgr.profile(id);
        return pr == null ? "?" : pr.name;
    }

    // ------------------------------------------------------------------ /age

    private void age(Player p, Profile me) {
        Msg.info(p, "Stufe: " + me.stage.label + " (Größe " + mgr.scaleOf(me.stage) + ")");
        long left = mgr.secondsToNext(me);
        if (left < 0) Msg.info(p, "Du bist erwachsen und alterst nicht mehr.");
        else Msg.info(p, "Nächste Stufe in " + Msg.duration(left * 1000L) + " Spielzeit.");
    }

    // ------------------------------------------------------------------ /fc

    private void familyChat(Player p, Profile me, String[] a) {
        Family f = mgr.family(me);
        if (a.length == 0) {
            if (mgr.familyChatSet().remove(p.getUniqueId())) Msg.info(p, "Familienchat aus.");
            else {
                mgr.familyChatSet().add(p.getUniqueId());
                Msg.info(p, "Familienchat an. Alles, was du schreibst, sieht nur deine Familie.");
            }
            return;
        }
        Component msg = Component.text("[Familie] ", f.color)
                .append(Component.text(p.getName(), f.color))
                .append(Component.text(": " + String.join(" ", a), NamedTextColor.GRAY));
        for (Profile m : mgr.members(f.id)) {
            Player t = Bukkit.getPlayer(m.id);
            if (t != null) t.sendMessage(msg);
        }
        Bukkit.getConsoleSender().sendMessage(msg);
    }

    // ------------------------------------------------------------------ /marriage

    private void marriage(Player p, Profile me, String[] a) {
        if (a.length == 0) {
            Msg.info(p, "/marriage <spieler|accept|deny|divorce|info>");
            return;
        }
        switch (a[0].toLowerCase()) {
            case "accept" -> {
                Manager.Request r = mgr.takeRequest("marriage", p.getUniqueId());
                if (r == null) {
                    Msg.err(p, "Du hast keine offene Heiratsanfrage.");
                    return;
                }
                Profile other = mgr.profile(r.from());
                Player op = Bukkit.getPlayer(r.from());
                if (other == null || op == null) {
                    Msg.err(p, "Dein Verlobter ist nicht mehr online.");
                    return;
                }
                String problem = marriageProblem(me, other);
                if (problem != null) {
                    Msg.err(p, problem);
                    return;
                }
                me.spouse = other.id;
                other.spouse = me.id;
                mgr.data().save();
                Bukkit.broadcast(Msg.PREFIX.append(Component.text("❤ ", NamedTextColor.RED))
                        .append(mgr.nameOf(me)).append(Component.text(" und ", NamedTextColor.GRAY))
                        .append(mgr.nameOf(other)).append(Component.text(" haben geheiratet!", NamedTextColor.GRAY)));
            }
            case "deny" -> {
                Manager.Request r = mgr.takeRequest("marriage", p.getUniqueId());
                if (r == null) {
                    Msg.err(p, "Du hast keine offene Heiratsanfrage.");
                    return;
                }
                Msg.info(p, "Antrag abgelehnt.");
                Player op = Bukkit.getPlayer(r.from());
                if (op != null) Msg.err(op, p.getName() + " hat deinen Antrag abgelehnt.");
            }
            case "divorce" -> {
                if (me.spouse == null) {
                    Msg.err(p, "Du bist nicht verheiratet.");
                    return;
                }
                Profile sp = mgr.profile(me.spouse);
                if (sp != null && me.id.equals(sp.spouse)) {
                    sp.spouse = null;
                    Player spp = Bukkit.getPlayer(sp.id);
                    if (spp != null) Msg.info(spp, p.getName() + " hat sich von dir scheiden lassen.");
                }
                me.spouse = null;
                mgr.data().save();
                Msg.ok(p, "Du bist jetzt geschieden.");
            }
            case "info" -> Msg.info(p, "Ehepartner: " + nameOrDash(me.spouse));
            default -> {
                Player t = Bukkit.getPlayerExact(a[0]);
                if (t == null || t.equals(p)) {
                    Msg.err(p, "Spieler nicht gefunden (muss online sein, nicht du selbst).");
                    return;
                }
                Profile tp = mgr.profile(t.getUniqueId());
                if (tp == null || tp.familyId <= 0) {
                    Msg.err(p, "Dieser Spieler kann gerade nicht heiraten.");
                    return;
                }
                String problem = marriageProblem(me, tp);
                if (problem != null) {
                    Msg.err(p, problem);
                    return;
                }
                mgr.putRequest("marriage", p.getUniqueId(), t.getUniqueId());
                Msg.ok(p, "Heiratsantrag an " + t.getName() + " gesendet.");
                t.sendMessage(Msg.PREFIX.append(Component.text(p.getName() + " will dich heiraten! ", NamedTextColor.LIGHT_PURPLE))
                        .append(Component.text("/marriage accept", NamedTextColor.GREEN))
                        .append(Component.text(" oder ", NamedTextColor.GRAY))
                        .append(Component.text("/marriage deny", NamedTextColor.RED)));
            }
        }
    }

    /** null = alles ok, sonst Fehlertext. */
    private String marriageProblem(Profile a, Profile b) {
        if (a.stage != Stage.ADULT || b.stage != Stage.ADULT) return "Nur Erwachsene können heiraten.";
        if (a.spouse != null) return a.name + " ist bereits verheiratet.";
        if (b.spouse != null) return b.name + " ist bereits verheiratet.";
        if (a.familyId == b.familyId) return "Innerhalb derselben Familie darf nicht geheiratet werden.";
        if (mgr.related(a, b)) return "Ihr seid direkt miteinander verwandt.";
        return null;
    }

    // ------------------------------------------------------------------ /consort

    private void consort(Player p, Profile me, String[] a) {
        if (a.length == 0) {
            Msg.info(p, "/consort <spieler|accept|deny|remove <spieler>|list>");
            return;
        }
        switch (a[0].toLowerCase()) {
            case "list" -> {
                List<String> cs = new ArrayList<>();
                for (UUID c : me.consorts) cs.add(nameOrDash(c));
                Msg.info(p, "Konkubinen: " + (cs.isEmpty() ? "-" : String.join(", ", cs)));
            }
            case "accept" -> {
                Manager.Request r = mgr.takeRequest("consort", p.getUniqueId());
                if (r == null) {
                    Msg.err(p, "Du hast keine offene Anfrage.");
                    return;
                }
                Profile other = mgr.profile(r.from());
                if (other == null || Bukkit.getPlayer(r.from()) == null) {
                    Msg.err(p, "Der Spieler ist nicht mehr online.");
                    return;
                }
                String problem = consortProblem(other, me);
                if (problem != null) {
                    Msg.err(p, problem);
                    return;
                }
                me.consorts.add(other.id);
                other.consorts.add(me.id);
                mgr.data().save();
                Msg.ok(p, "Du bist jetzt Konkubine/Konkubinat von " + other.name + ".");
                Msg.ok(Bukkit.getPlayer(other.id), p.getName() + " hat angenommen.");
                notifySpouse(me, other);
                notifySpouse(other, me);
            }
            case "deny" -> {
                Manager.Request r = mgr.takeRequest("consort", p.getUniqueId());
                if (r == null) {
                    Msg.err(p, "Du hast keine offene Anfrage.");
                    return;
                }
                Msg.info(p, "Abgelehnt.");
                Player op = Bukkit.getPlayer(r.from());
                if (op != null) Msg.err(op, p.getName() + " hat abgelehnt.");
            }
            case "remove" -> {
                if (a.length < 2) {
                    Msg.err(p, "Nutze: /consort remove <spieler>");
                    return;
                }
                Profile t = mgr.byName(a[1]);
                if (t == null || !me.consorts.contains(t.id)) {
                    Msg.err(p, "Das ist keine deiner Konkubinen.");
                    return;
                }
                me.consorts.remove(t.id);
                t.consorts.remove(me.id);
                mgr.data().save();
                Msg.ok(p, "Beziehung zu " + t.name + " beendet.");
                Player tp = Bukkit.getPlayer(t.id);
                if (tp != null) Msg.info(tp, p.getName() + " hat die Beziehung beendet.");
            }
            default -> {
                Player t = Bukkit.getPlayerExact(a[0]);
                if (t == null || t.equals(p)) {
                    Msg.err(p, "Spieler nicht gefunden (muss online sein, nicht du selbst).");
                    return;
                }
                Profile tp = mgr.profile(t.getUniqueId());
                if (tp == null || tp.familyId <= 0) {
                    Msg.err(p, "Dieser Spieler ist gerade nicht verfügbar.");
                    return;
                }
                String problem = consortProblem(me, tp);
                if (problem != null) {
                    Msg.err(p, problem);
                    return;
                }
                mgr.putRequest("consort", p.getUniqueId(), t.getUniqueId());
                Msg.ok(p, "Anfrage an " + t.getName() + " gesendet.");
                t.sendMessage(Msg.PREFIX.append(Component.text(p.getName() + " möchte deine Konkubine/dein Konkubinat sein. ", NamedTextColor.LIGHT_PURPLE))
                        .append(Component.text("/consort accept", NamedTextColor.GREEN))
                        .append(Component.text(" oder ", NamedTextColor.GRAY))
                        .append(Component.text("/consort deny", NamedTextColor.RED)));
            }
        }
    }

    private String consortProblem(Profile a, Profile b) {
        int max = Bloodlines.getPlugin(Bloodlines.class).getConfig().getInt("consorts.max-per-player", 3);
        if (a.stage != Stage.ADULT || b.stage != Stage.ADULT) return "Nur Erwachsene können Konkubinen haben.";
        if (a.id.equals(b.spouse)) return "Das ist dein Ehepartner.";
        if (a.consorts.contains(b.id)) return "Ihr seid bereits zusammen.";
        if (a.consorts.size() >= max || b.consorts.size() >= max) return "Maximale Anzahl an Konkubinen erreicht.";
        if (a.familyId == b.familyId) return "Innerhalb derselben Familie nicht möglich.";
        if (mgr.related(a, b)) return "Ihr seid direkt miteinander verwandt.";
        return null;
    }

    private void notifySpouse(Profile who, Profile with) {
        if (!Bloodlines.getPlugin(Bloodlines.class).getConfig().getBoolean("consorts.notify-spouse", true)) return;
        if (who.spouse == null) return;
        Player sp = Bukkit.getPlayer(who.spouse);
        if (sp != null) {
            Msg.err(sp, "Skandal! Dein Partner " + who.name + " hat jetzt eine Konkubine/einen Konkubinat: " + with.name + ".");
        }
    }

    // ------------------------------------------------------------------ /child

    private void child(Player p, Profile me, String[] a) {
        if (a.length == 0) {
            Msg.info(p, "/child <spieler|accept|deny>  (mit Ehepartner oder Konkubine)");
            return;
        }
        switch (a[0].toLowerCase()) {
            case "accept" -> {
                Manager.Request r = mgr.takeRequest("child", p.getUniqueId());
                if (r == null) {
                    Msg.err(p, "Du hast keine offene Anfrage.");
                    return;
                }
                Profile other = mgr.profile(r.from());
                if (other == null || Bukkit.getPlayer(r.from()) == null) {
                    Msg.err(p, "Der Spieler ist nicht mehr online.");
                    return;
                }
                String problem = childProblem(other, me);
                if (problem != null) {
                    Msg.err(p, problem);
                    return;
                }
                boolean bastard = !other.id.equals(me.spouse);
                long now = System.currentTimeMillis();
                other.lastChildAt = now;
                me.lastChildAt = now;
                mgr.data().births.add(new PendingBirth(other.id, me.id, bastard, now));
                mgr.data().save();
                String txt = bastard
                        ? "Ein uneheliches Kind ist unterwegs! Es kommt zu " + other.name + "s Familie, sobald jemand wiedergeboren wird."
                        : "Ein Kind ist unterwegs! Der nächste Wiedergeborene kommt zu euch.";
                Msg.ok(p, txt);
                Msg.ok(Bukkit.getPlayer(other.id), txt);
            }
            case "deny" -> {
                Manager.Request r = mgr.takeRequest("child", p.getUniqueId());
                if (r == null) {
                    Msg.err(p, "Du hast keine offene Anfrage.");
                    return;
                }
                Msg.info(p, "Abgelehnt.");
                Player op = Bukkit.getPlayer(r.from());
                if (op != null) Msg.err(op, p.getName() + " möchte kein Kind.");
            }
            default -> {
                Player t = Bukkit.getPlayerExact(a[0]);
                if (t == null || t.equals(p)) {
                    Msg.err(p, "Spieler nicht gefunden (muss online sein, nicht du selbst).");
                    return;
                }
                Profile tp = mgr.profile(t.getUniqueId());
                if (tp == null || tp.familyId <= 0) {
                    Msg.err(p, "Dieser Spieler ist gerade nicht verfügbar.");
                    return;
                }
                String problem = childProblem(me, tp);
                if (problem != null) {
                    Msg.err(p, problem);
                    return;
                }
                mgr.putRequest("child", p.getUniqueId(), t.getUniqueId());
                boolean bastard = !tp.id.equals(me.spouse);
                Msg.ok(p, "Anfrage an " + t.getName() + " gesendet" + (bastard ? " (Kind wäre unehelich)." : "."));
                t.sendMessage(Msg.PREFIX.append(Component.text(p.getName() + " wünscht sich ein Kind mit dir"
                                + (bastard ? " (unehelich)" : "") + ". ", NamedTextColor.LIGHT_PURPLE))
                        .append(Component.text("/child accept", NamedTextColor.GREEN))
                        .append(Component.text(" oder ", NamedTextColor.GRAY))
                        .append(Component.text("/child deny", NamedTextColor.RED)));
            }
        }
    }

    private String childProblem(Profile a, Profile b) {
        boolean spouse = a.id.equals(b.spouse);
        boolean consort = a.consorts.contains(b.id);
        if (!spouse && !consort) return "Kinder gibt es nur mit Ehepartner oder Konkubine.";
        if (a.stage != Stage.ADULT || b.stage != Stage.ADULT) return "Nur Erwachsene können Kinder bekommen.";
        long cd = (long) (Bloodlines.getPlugin(Bloodlines.class).getConfig().getDouble("children.cooldown-hours", 24) * 3600_000L);
        long now = System.currentTimeMillis();
        if (a.lastChildAt + cd > now) return "Du musst noch " + Msg.duration(a.lastChildAt + cd - now) + " warten.";
        if (b.lastChildAt + cd > now) return b.name + " muss noch " + Msg.duration(b.lastChildAt + cd - now) + " warten.";
        for (PendingBirth pb : mgr.data().births) {
            boolean involved = pb.a().equals(a.id) || pb.b().equals(a.id) || pb.a().equals(b.id) || pb.b().equals(b.id);
            if (involved) return "Ein Kind von euch ist schon unterwegs.";
        }
        return null;
    }

    // ------------------------------------------------------------------ /bloodlines (Admin)

    private void admin(CommandSender s, String[] a) {
        if (!s.hasPermission("bloodlines.admin")) {
            Msg.err(s, "Keine Berechtigung.");
            return;
        }
        if (a.length == 0) {
            Msg.info(s, "/bloodlines <reload|save|info <spieler>|setstage <spieler> <stufe>|revive <spieler>|setfamily <spieler> <familie>>");
            return;
        }
        switch (a[0].toLowerCase()) {
            case "reload" -> {
                mgr.reload();
                Msg.ok(s, "Config neu geladen.");
            }
            case "save" -> {
                mgr.data().save();
                Msg.ok(s, "Gespeichert.");
            }
            case "info" -> {
                Profile t = a.length < 2 ? null : mgr.byName(a[1]);
                if (t == null) {
                    Msg.err(s, "Spieler unbekannt.");
                    return;
                }
                Family f = mgr.family(t);
                Msg.info(s, t.name + ": Familie=" + (f == null ? "-" : f.name) + ", Stufe=" + t.stage.label
                        + ", Alter=" + Msg.duration(t.ageSeconds * 1000L) + ", Tode=" + t.deaths
                        + ", Ehepartner=" + nameOrDash(t.spouse)
                        + (t.rebirthAt > 0 ? ", Wiedergeburt in " + Msg.duration(t.rebirthAt - System.currentTimeMillis()) : ""));
            }
            case "setstage" -> {
                Profile t = a.length < 3 ? null : mgr.byName(a[1]);
                Stage st = null;
                if (a.length >= 3) {
                    try {
                        st = Stage.valueOf(a[2].toUpperCase());
                    } catch (IllegalArgumentException ignored) {
                        // bleibt null
                    }
                }
                if (t == null || st == null) {
                    Msg.err(s, "Nutze: /bloodlines setstage <spieler> <baby|child|teen|adult>");
                    return;
                }
                mgr.setStage(t, st);
                mgr.data().save();
                Msg.ok(s, t.name + " ist jetzt: " + st.label);
            }
            case "revive" -> {
                Profile t = a.length < 2 ? null : mgr.byName(a[1]);
                if (t == null || t.rebirthAt == 0) {
                    Msg.err(s, "Spieler unbekannt oder nicht tot.");
                    return;
                }
                t.rebirthAt = 1; // sofort faellig, Wiedergeburt beim naechsten Join
                mgr.data().save();
                Msg.ok(s, t.name + " darf sofort wieder joinen (Wiedergeburt beim Beitritt).");
            }
            case "setfamily" -> {
                Profile t = a.length < 3 ? null : mgr.byName(a[1]);
                Family f = a.length < 3 ? null : mgr.familyByName(a[2]);
                if (t == null || f == null) {
                    Msg.err(s, "Nutze: /bloodlines setfamily <spieler> <familienname>");
                    return;
                }
                Family old = mgr.family(t);
                t.familyId = f.id;
                if (old != null) mgr.ensureHead(old);
                mgr.cleanupFamilies();
                Player tp = Bukkit.getPlayer(t.id);
                if (tp != null) mgr.refresh(tp);
                mgr.data().save();
                Msg.ok(s, t.name + " gehört jetzt zur Familie " + f.name + ".");
            }
            default -> Msg.err(s, "Unbekannter Unterbefehl.");
        }
    }

    // ------------------------------------------------------------------ Tab-Completion

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        List<String> opts = new ArrayList<>();
        String n = c.getName().toLowerCase();
        List<String> online = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) online.add(p.getName());

        if (a.length == 1) {
            switch (n) {
                case "family" -> opts.addAll(Arrays.asList("info", "list", "me", "rename", "color"));
                case "marriage" -> {
                    opts.addAll(Arrays.asList("accept", "deny", "divorce", "info"));
                    opts.addAll(online);
                }
                case "consort" -> {
                    opts.addAll(Arrays.asList("accept", "deny", "remove", "list"));
                    opts.addAll(online);
                }
                case "child" -> {
                    opts.addAll(Arrays.asList("accept", "deny"));
                    opts.addAll(online);
                }
                case "bloodlines" -> opts.addAll(Arrays.asList("reload", "save", "info", "setstage", "revive", "setfamily"));
                default -> {
                }
            }
        } else if (a.length == 2) {
            if (n.equals("family") && a[0].equalsIgnoreCase("color")) {
                for (NamedTextColor x : Manager.PALETTE) opts.add(Msg.colorName(x));
            } else if (n.equals("bloodlines") && !a[0].equalsIgnoreCase("reload") && !a[0].equalsIgnoreCase("save")) {
                for (Profile p : mgr.data().profiles.values()) opts.add(p.name);
            } else if (n.equals("consort") && a[0].equalsIgnoreCase("remove")) {
                opts.addAll(online);
            }
        } else if (a.length == 3 && n.equals("bloodlines")) {
            if (a[0].equalsIgnoreCase("setstage")) opts.addAll(Arrays.asList("baby", "child", "teen", "adult"));
            if (a[0].equalsIgnoreCase("setfamily")) {
                for (Family f : mgr.data().families.values()) opts.add(f.name);
            }
        }

        String prefix = a[a.length - 1].toLowerCase();
        opts.removeIf(o -> !o.toLowerCase().startsWith(prefix));
        return opts;
    }
}
