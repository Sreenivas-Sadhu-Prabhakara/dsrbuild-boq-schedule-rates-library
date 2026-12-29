package openmsme.dsr.domain;

import java.math.BigDecimal;

/**
 * One line of an analysis of rates: a quantity (the coefficient) of some
 * material, labour or machinery at a basic rate, per unit of finished work.
 * The amount is the coefficient times the basic rate, rounded to paise.
 */
public final class RateComponent {

    private final ComponentKind kind;
    private final String description;
    private final String unit;
    private final BigDecimal coefficient;
    private final long basicRatePaise;

    public RateComponent(ComponentKind kind, String description, String unit,
                         BigDecimal coefficient, long basicRatePaise) {
        if (kind == null) {
            throw new IllegalArgumentException("a component needs a kind");
        }
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("a component needs a description");
        }
        if (coefficient == null || coefficient.signum() < 0) {
            throw new IllegalArgumentException("a component coefficient cannot be negative");
        }
        if (basicRatePaise < 0) {
            throw new IllegalArgumentException("a basic rate cannot be negative");
        }
        this.kind = kind;
        this.description = description.trim();
        this.unit = unit == null ? "" : unit.trim();
        this.coefficient = coefficient;
        this.basicRatePaise = basicRatePaise;
    }

    public ComponentKind kind() {
        return kind;
    }

    public String description() {
        return description;
    }

    public String unit() {
        return unit;
    }

    public BigDecimal coefficient() {
        return coefficient;
    }

    public long basicRatePaise() {
        return basicRatePaise;
    }

    /** Coefficient times basic rate, rounded half-up to whole paise. */
    public long amountPaise() {
        return Money.times(basicRatePaise, coefficient);
    }
}
