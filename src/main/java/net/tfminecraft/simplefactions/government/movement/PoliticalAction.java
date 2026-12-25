package net.tfminecraft.simplefactions.government.movement;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.tfminecraft.simplefactions.messages.MenuText;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;

import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;

public class PoliticalAction {
    private Action action;
    /** Null for the shared wording of the action. */
    private String name;
    private String icon;
    /** Null for the shared wording of the action. */
    private List<String> description = new ArrayList<>();
    private List<String> pools = new ArrayList<>();

    public PoliticalAction(String key, ConfigurationSection config) {
        try {
            action = Action.valueOf(key.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid political action key: " + key);
        }
        this.icon = config.getString("icon", "v.paper");
        this.name = StringFormatter.formatHex(config.getString("name", key));
        for (String line : config.getStringList("description")) {
            description.add(StringFormatter.formatHex(line));
        }
        for (String pool : config.getStringList("pools")) {
            pools.add(pool);
        }
    }

    public PoliticalAction(Action action) {
        this.action = action;
        this.icon = "v.paper";
        this.description = null;
        // Only a vassal can take its overlord's title; everything else is open to all pools.
        this.pools = action == Action.USURP
                ? List.of("vassals")
                : Arrays.asList("citizens", "guilds", "factions");
    }
 
    public Action getAction() {
        return action;
    }

    public String getName() {
        return name == null ? action.getDisplay() : name;
    }

    public String getIconString() {
        return icon;
    }

    public ItemStack getIcon() {
        return TLibs.getItemAPI().getCreator().getItemFromPath(icon);
    }

    public List<String> getDescription() {
        if (description != null) return description;
        return action == Action.USURP ? MenuText.lines("menu.action.usurp-lore") : new ArrayList<>();
    }

    public List<String> getPools() {
        return pools;
    }

    public boolean allowCitizens() {
        return pools.contains("citizens");
    }

    public boolean allowGuilds() {
        return pools.contains("guilds");
    }

    public boolean allowFactions() {
        return pools.contains("factions") || pools.contains("vassals");
    }
}
