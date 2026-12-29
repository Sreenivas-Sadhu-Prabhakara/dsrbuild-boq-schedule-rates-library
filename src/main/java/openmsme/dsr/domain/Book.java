package openmsme.dsr.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything the tool holds: the rate library (items keyed so that look-alike
 * codes cannot become two entries) and the estimates. Totals are never stored
 * here — an estimate is always recompiled from the current library.
 */
public final class Book {

    private final Map<String, SorItem> items = new LinkedHashMap<>();
    private final Map<String, Project> projects = new LinkedHashMap<>();
    private int nextProjectId = 1;

    // ---------- rate library ----------

    public SorItem lookup(String key) {
        return items.get(key);
    }

    public SorItem item(String code) {
        SorItem it = items.get(SorItem.key(code));
        if (it == null) {
            throw new IllegalArgumentException("no item with code \"" + code + "\" in the library");
        }
        return it;
    }

    public List<SorItem> items() {
        return new ArrayList<>(items.values());
    }

    public void addItem(SorItem item) {
        SorItem clash = items.get(item.key());
        if (clash != null) {
            throw new IllegalStateException("an item with the code \"" + clash.code()
                    + "\" already exists (codes are compared ignoring case and spaces)");
        }
        items.put(item.key(), item);
    }

    public void updateItem(String existingCode, SorItem item) {
        String oldKey = SorItem.key(existingCode);
        if (!items.containsKey(oldKey)) {
            throw new IllegalArgumentException("no item with code \"" + existingCode + "\" to update");
        }
        if (!item.key().equals(oldKey) && items.containsKey(item.key())) {
            throw new IllegalStateException("another item already uses the code \"" + items.get(item.key()).code()
                    + "\" (codes are compared ignoring case and spaces)");
        }
        items.remove(oldKey);
        items.put(item.key(), item);
    }

    public void removeItem(String code) {
        if (items.remove(SorItem.key(code)) == null) {
            throw new IllegalArgumentException("no item with code \"" + code + "\" to remove");
        }
    }

    /** Estimates that still reference an item code, so a removal cannot quietly break them. */
    public List<String> projectsUsing(String code) {
        String key = SorItem.key(code);
        List<String> out = new ArrayList<>();
        for (Project p : projects.values()) {
            for (BoqLine l : p.lines()) {
                if (SorItem.key(l.itemCode()).equals(key)) {
                    out.add(p.name());
                    break;
                }
            }
        }
        return out;
    }

    // ---------- estimates ----------

    public List<Project> projects() {
        return new ArrayList<>(projects.values());
    }

    public Project project(String id) {
        Project p = projects.get(id);
        if (p == null) {
            throw new IllegalArgumentException("no estimate with id \"" + id + "\"");
        }
        return p;
    }

    public Project createProject(String name, String location, int costIndexBasisPoints, String costIndexNote) {
        Project p = new Project("E" + nextProjectId++);
        p.setHeader(name, location, costIndexBasisPoints, costIndexNote);
        projects.put(p.id(), p);
        return p;
    }

    public void updateProject(String id, String name, String location,
                              int costIndexBasisPoints, String costIndexNote) {
        project(id).setHeader(name, location, costIndexBasisPoints, costIndexNote);
    }

    public void deleteProject(String id) {
        if (projects.remove(id) == null) {
            throw new IllegalArgumentException("no estimate with id \"" + id + "\"");
        }
    }

    public BoqLine addLine(String id, String itemCode, BigDecimal quantity) {
        return project(id).addLine(itemCode, quantity);
    }

    public void setLine(String id, int index, String itemCode, BigDecimal quantity) {
        project(id).setLine(index, itemCode, quantity);
    }

    public void removeLine(String id, int index) {
        project(id).removeLine(index);
    }

    // ---------- persistence ----------

    public int nextProjectId() {
        return nextProjectId;
    }

    public void restore(List<SorItem> loadedItems, List<Project> loadedProjects, int nextProjectId) {
        items.clear();
        for (SorItem it : loadedItems) {
            if (items.containsKey(it.key())) {
                throw new IllegalArgumentException("the data file has two items with the code \"" + it.code() + "\"");
            }
            items.put(it.key(), it);
        }
        projects.clear();
        for (Project p : loadedProjects) {
            projects.put(p.id(), p);
        }
        this.nextProjectId = Math.max(1, nextProjectId);
    }
}
