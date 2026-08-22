package pl.hypecode.caseplugin.model;

import org.bukkit.Location;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class CaseModel {
    private final String id;
    private String displayName;
    private final List<CaseReward> rewards = new ArrayList<>();
    private final List<Location> locations = new ArrayList<>();

    public CaseModel(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public List<CaseReward> getRewards() {
        return rewards;
    }

    public List<Location> getLocations() {
        return locations;
    }

    public void addLocation(Location loc) {
        if (!hasLocation(loc)) {
            locations.add(loc);
        }
    }

    public boolean removeLocation(Location loc) {
        return locations.removeIf(l -> l.getWorld() != null && l.getWorld().equals(loc.getWorld()) 
                && l.getBlockX() == loc.getBlockX() 
                && l.getBlockY() == loc.getBlockY() 
                && l.getBlockZ() == loc.getBlockZ());
    }

    public boolean hasLocation(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        for (Location l : locations) {
            if (l.getWorld() != null && l.getWorld().equals(loc.getWorld())
                    && l.getBlockX() == loc.getBlockX()
                    && l.getBlockY() == loc.getBlockY()
                    && l.getBlockZ() == loc.getBlockZ()) {
                return true;
            }
        }
        return false;
    }

    public CaseReward rollReward() {
        if (rewards.isEmpty()) return null;
        double totalWeight = 0.0;
        for (CaseReward r : rewards) {
            totalWeight += r.getChance();
        }
        if (totalWeight <= 0) {
            return rewards.get(ThreadLocalRandom.current().nextInt(rewards.size()));
        }
        double randomVal = ThreadLocalRandom.current().nextDouble(0, totalWeight);
        double current = 0.0;
        for (CaseReward r : rewards) {
            current += r.getChance();
            if (randomVal <= current) {
                return r;
            }
        }
        return rewards.get(rewards.size() - 1);
    }
}
