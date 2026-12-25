package net.tfminecraft.simplefactions.tiers;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.entity.Player;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.loaders.TitleLoader;
import net.tfminecraft.simplefactions.managers.TitleManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.messages.Texts;

public class Title {
	private Tier tier;
	private String id;
	private String name;
	private String rgb;
	private boolean titleComplete = false;
	
	private boolean composite = false;
	private List<Integer> provinces = new ArrayList<>();
	
	private List<String> titles = new ArrayList<>();
	
	public Title(Tier tier, String id, JsonObject json) {
		this.tier = tier;
	    this.id = id; // Use the key from the JSON map

	    if (json.has("name")) this.name = json.get("name").getAsString();
	    if (json.has("rgb")) this.rgb = json.get("rgb").getAsString();

	    if (json.has("provinces")) {
	        JsonArray provinceArray = json.getAsJsonArray("provinces");
	        for (JsonElement el : provinceArray) {
	            this.provinces.add(el.getAsInt());
	        }
	        this.composite = false;
	    }

	    if (json.has("titles")) {
	        JsonArray titleArray = json.getAsJsonArray("titles");
	        for (JsonElement el : titleArray) {
	            this.titles.add(el.getAsString());
	        }
	        this.composite = true;
	    }
	    
	    if (json.has("title-complete")) this.titleComplete = Boolean.parseBoolean(json.get("title-complete").getAsString());

	}
	
	public Tier getTier() {
		return tier;
	}

	public String getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public String getRgb() {
		return rgb;
	}
	
	public boolean isTitleComplete() {
		return titleComplete;
	}

	public boolean isComposite() {
		return composite;
	}

	public List<Integer> getProvinces() {
		return provinces;
	}

	public List<String> getTitles() {
		return titles;
	}

	public void setName(String name) {
		this.name = name;
	}

	public void setRgb(String rgb) {
		this.rgb = rgb;
	}

	public void setTitleComplete(boolean titleComplete) {
		this.titleComplete = titleComplete;
	}

	public boolean canGrant(Faction f) {
		return f.getTitles(tier).size() >= 2;
	}
	
	public void destroy(Faction f, List<Integer> ownedProvinces, List<Title> ownedTitles) {
		if(!ownedTitles.contains(this)) return;
		if(canBeHeld(f, ownedProvinces, ownedTitles)) return;
		Title parent = TitleManager.getParent(this);
		ownedTitles.remove(this);
		f.removeTitle(this);
		Player p = Members.player(f.getLeader());
		if(p != null && p.isOnline()) {
			Texts.send(p, "title.lost", "title", Texts.name(name));
		}
		if(parent != null) parent.destroy(f, ownedProvinces, ownedTitles);
	}
	
	public boolean canBeHeld(Faction f) {
		List<Integer> ownedProvinces = TitleManager.getProvinces(f);
		List<Title> ownedTitles = TitleManager.getTitles(f);
		return canBeHeld(f, ownedProvinces, ownedTitles);
	}
	
	public boolean canBeHeld(Faction f, List<Integer> ownedProvinces, List<Title> ownedTitles) {
		int current = getCurrentAmount(f, ownedProvinces, ownedTitles);
		return current > 0;
	}
	
	public boolean canBeCreatedBy(Faction f, List<Integer> ownedProvinces, List<Title> ownedTitles, double deJure) {
	    int titleCount = getCurrentAmount(f, ownedProvinces, ownedTitles);
	    int requiredTitles = getDeJureNeeded(deJure);
	    int ownedNestedProvinces = nestedProvinceCheck(ownedProvinces, TitleManager.getProvinces(this));
	    int requiredProvinces = compositeNeeded(deJure);
	    if (!composite) {
	        if(titleComplete) return titleCount >= provinces.size();
	        return titleCount >= getDeJureNeeded(deJure);
	    }
	    if (titleComplete) {
	        return titleCount >= titles.size() && ownedNestedProvinces >= requiredProvinces;
	    }

	    return titleCount >= requiredTitles && ownedNestedProvinces >= requiredProvinces;
	}
	
	public int getDeJureNeeded(double deJure) {
		deJure = deJure/100.0;
		int amount = composite ? titles.size() : provinces.size();
		amount = (int) (amount > 2 ? Math.round(amount*deJure) : Math.ceil(amount*deJure));
		if(amount < 1) amount = 1;
		return amount;
	}
	
	public int compositeNeeded(double deJure) {
		deJure = deJure/100.0;
		int amount = composite ? TitleManager.getProvinces(this).size() : provinces.size();
		amount = (int) (amount > 2 ? Math.round(amount*deJure) : Math.ceil(amount*deJure));
		if(amount < 1) amount = 1;
		return amount;
	}
	
	public void getGUIString(Faction f, List<Integer> ownedProvinces, List<Title> ownedTitles, double deJure, List<String> lore) {
	    int needed = getNeededAmount();
	    int deJureNeeded = getDeJureNeeded(deJure);
	    int current = getCurrentAmount(f, ownedProvinces, ownedTitles);
	    int compositeNeeded = compositeNeeded(deJure);
	    
	    List<Integer> nestedProvinces = TitleManager.getProvinces(this);
	    int ownedProvincesCount = nestedProvinceCheck(ownedProvinces, nestedProvinces);

	    if (!composite) {
	        MenuText.add(lore, "menu.title.provinces-needed", "needed", deJureNeeded, "total", needed, "percent", deJure);
	        if (current > 0) {
	            int percent = (int) Math.round((current * 1.0) / (needed * 1.0) * 100);
	            MenuText.add(lore, "menu.title.provinces-held", "held", current, "total", needed, "percent", percent);
	        }
	    } else {
	        MenuText.add(lore, "menu.title.required-header");
	        if(titleComplete) MenuText.add(lore, "menu.title.all-titles", "needed", needed);
	        else MenuText.add(lore, "menu.title.some-titles", "needed", deJureNeeded, "percent", deJure);
	        for (String requiredId : titles) {
	            Title req = TitleLoader.getById(requiredId);
	            boolean has = ownedTitles.stream().anyMatch(owned -> owned.getId().equalsIgnoreCase(requiredId));
	            MenuText.add(lore, has ? "menu.title.held" : "menu.title.missing", "title", MenuText.coloured(req.getName()), "tier", MenuText.coloured(req.getTier().getName()));
	        }
	        lore.add(""); // spacer
	        int percent = (int) Math.round((ownedProvincesCount * 1.0) / (nestedProvinces.size() * 1.0) * 100);
	        MenuText.add(lore, "menu.title.more-header");
	        MenuText.add(lore, "menu.title.control-needed", "needed", compositeNeeded, "total", nestedProvinces.size(), "percent", deJure);
	        MenuText.add(lore, "menu.title.control-held", "held", ownedProvincesCount, "percent", percent);
	    }
	}

	public int getNeededAmount() {
	    return composite ? titles.size() : provinces.size();
	}

	public int getCurrentAmount(Faction f, List<Integer> ownedProvinces, List<Title> ownedTitles) {
	    if (composite) {
	        int count = 0;
	        for (String requiredId : titles) {
	            for (Title ownedTitle : ownedTitles) {
	                if (ownedTitle.getId().equalsIgnoreCase(requiredId)) {
	                    count++;
	                    break;
	                }
	            }
	        }
	        return count;
	    } else {
	        int count = 0;
	        for (Integer provinceId : provinces) {
	            if (ownedProvinces.contains(provinceId)) {
	                count++;
	            }
	        }
	        return count;
	    }
	}
	
	public int nestedProvinceCheck(List<Integer> ownedProvinces, List<Integer> provinces) {
		int count = 0;
        for (Integer provinceId : provinces) {
            if (ownedProvinces.contains(provinceId)) {
                count++;
            }
        }
        return count;
	}
}
