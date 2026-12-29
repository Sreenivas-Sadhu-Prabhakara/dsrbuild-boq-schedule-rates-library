package openmsme.dsr.domain;

import java.math.BigDecimal;

/**
 * One line of a bill of quantities: a reference to a library item code and a
 * quantity. The description, unit and rate are read live from the library when
 * the estimate is compiled, so a line never carries a stale copy of a rate. If
 * the item is later removed from the library, the line is reported as an error,
 * never silently dropped or priced at zero.
 */
public final class BoqLine {

    private final String itemCode;
    private final BigDecimal quantity;

    public BoqLine(String itemCode, BigDecimal quantity) {
        if (itemCode == null || itemCode.isBlank()) {
            throw new IllegalArgumentException("a BOQ line needs an item code");
        }
        if (quantity == null || quantity.signum() < 0) {
            throw new IllegalArgumentException("a quantity cannot be negative");
        }
        this.itemCode = itemCode.trim();
        this.quantity = quantity;
    }

    public String itemCode() {
        return itemCode;
    }

    public BigDecimal quantity() {
        return quantity;
    }
}
