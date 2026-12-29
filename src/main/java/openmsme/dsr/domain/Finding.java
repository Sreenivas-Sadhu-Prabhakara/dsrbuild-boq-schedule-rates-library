package openmsme.dsr.domain;

/** A problem with an estimate, loud enough that an empty or wrong result is never mistaken for a good one. */
public record Finding(Severity severity, String where, String message) {

    public enum Severity { BLOCKER, WARNING }

    public static Finding blocker(String where, String message) {
        return new Finding(Severity.BLOCKER, where, message);
    }

    public static Finding warning(String where, String message) {
        return new Finding(Severity.WARNING, where, message);
    }
}
