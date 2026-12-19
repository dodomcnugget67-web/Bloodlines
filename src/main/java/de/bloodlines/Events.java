package de.bloodlines;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

public final class Events implements Listener {
    private final Bloodlines plugin;
    private final Manager mgr;

    public Events(Bloodlines plugin, Manager mgr) {
        this.plugin = plugin;
        this.mgr = mgr;
    }

    @EventHandler
    public void onPreLogin(AsyncPlayerPreLoginEvent e) {
        Profile pr = mgr.profile(e.getUniqueId());
        if (pr != null && pr.rebirthAt > System.currentTimeMillis()) {
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, mgr.deathKickMessage(pr));
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        mgr.onJoin(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        mgr.familyChatSet().remove(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        mgr.onDeath(e.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            Profile pr = mgr.profile(p.getUniqueId());
            if (pr != null && p.isOnline()) mgr.applyStage(p, pr);
        });
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        Profile pr = mgr.profile(p.getUniqueId());
        if (pr == null) return;
        Family f = mgr.family(pr);

        if (f != null && mgr.familyChatSet().contains(p.getUniqueId())) {
            e.viewers().removeIf(a -> a instanceof Player v && !isSameFamily(v, pr));
            e.renderer((source, name, msg, viewer) ->
                    Component.text("[Familie] ", f.color)
                            .append(name)
                            .append(Component.text(": ", NamedTextColor.GRAY))
                            .append(msg));
            return;
        }
        e.renderer((source, name, msg, viewer) ->
                name.append(Component.text(": ", NamedTextColor.GRAY)).append(msg));
    }

    private boolean isSameFamily(Player v, Profile pr) {
        Profile vp = mgr.profile(v.getUniqueId());
        return vp != null && vp.familyId == pr.familyId;
    }
}
