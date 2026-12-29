package openmsme.dsr.domain;

/** The heads an analysis of rates is built from. */
public enum ComponentKind {
    MATERIAL("Material"),
    LABOUR("Labour"),
    MACHINERY("Machinery"),
    OTHER("Other");

    private final String label;

    ComponentKind(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static ComponentKind parse(String s) {
        if (s == null || s.isBlank()) {
            throw new IllegalArgumentException("choose a component kind (material, labour, machinery or other)");
        }
        for (ComponentKind k : values()) {
            if (k.name().equalsIgnoreCase(s.trim())) {
                return k;
            }
        }
        throw new IllegalArgumentException("unknown component kind \"" + s + "\"");
    }
}
