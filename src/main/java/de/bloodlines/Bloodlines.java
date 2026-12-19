package de.bloodlines;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class Bloodlines extends JavaPlugin {
    private Data data;
    private Manager manager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        data = new Data(this);
        data.load();
        manager = new Manager(this, data);

        Commands cmds = new Commands(manager);
        for (String name : new String[]{"family", "marriage", "consort", "child", "age", "fc", "bloodlines"}) {
            PluginCommand pc = getCommand(name);
            if (pc != null) {
                pc.setExecutor(cmds);
                pc.setTabCompleter(cmds);
            }
        }
        getServer().getPluginManager().registerEvents(new Events(this, manager), this);

        manager.cleanupTeams();
        Bukkit.getOnlinePlayers().forEach(manager::onJoin);
        manager.startTasks();
        getLogger().info("Bloodlines aktiv: " + data.families.size() + " Familien, "
                + data.profiles.size() + " Spieler.");
    }

    @Override
    public void onDisable() {
        if (data != null) data.save();
    }
}
