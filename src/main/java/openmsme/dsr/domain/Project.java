package openmsme.dsr.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * A bill of quantities for one estimate. Holds the project header, the
 * cost-index factor to apply (which is specific to this project's station and
 * date, so it lives here and nowhere global), and the BOQ lines.
 *
 * <p>The cost index is stored as basis points of a percentage: 10000 = 100.00%
 * = the Schedule's base, i.e. no premium. A station index of 112.5% is 11250.
 */
public final class Project {

    public static final int BASE_INDEX_BP = 10000;

    private final String id;
    private String name;
    private String location;
    private int costIndexBasisPoints = BASE_INDEX_BP;
    private String costIndexNote = "";
    private final List<BoqLine> lines = new ArrayList<>();

    public Project(String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("a project needs an id");
        }
        this.id = id;
    }

    public void setHeader(String name, String location, int costIndexBasisPoints, String costIndexNote) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("a project needs a name");
        }
        if (costIndexBasisPoints <= 0) {
            throw new IllegalArgumentException("the cost index must be greater than zero (100% = base)");
        }
        this.name = name.trim();
        this.location = location == null ? "" : location.trim();
        this.costIndexBasisPoints = costIndexBasisPoints;
        this.costIndexNote = costIndexNote == null ? "" : costIndexNote.trim();
    }

    public BoqLine addLine(String itemCode, BigDecimal quantity) {
        BoqLine line = new BoqLine(itemCode, quantity);
        lines.add(line);
        return line;
    }

    public void setLine(int index, String itemCode, BigDecimal quantity) {
        requireLine(index);
        lines.set(index, new BoqLine(itemCode, quantity));
    }

    public void removeLine(int index) {
        requireLine(index);
        lines.remove(index);
    }

    private void requireLine(int index) {
        if (index < 0 || index >= lines.size()) {
            throw new IllegalArgumentException("there is no line " + index + " in this estimate");
        }
    }

    public void restoreLine(BoqLine line) {
        lines.add(line);
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String location() {
        return location;
    }

    public int costIndexBasisPoints() {
        return costIndexBasisPoints;
    }

    public boolean hasCostIndexPremium() {
        return costIndexBasisPoints != BASE_INDEX_BP;
    }

    public String costIndexNote() {
        return costIndexNote;
    }

    public List<BoqLine> lines() {
        return List.copyOf(lines);
    }
}
