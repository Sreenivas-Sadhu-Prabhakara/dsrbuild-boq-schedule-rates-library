package openmsme.dsr.domain;

/** Small builders for tests. */
final class Fixtures {

    private Fixtures() {
    }

    static SorItem item(String code, String unit, long ratePaise, int gstBp, boolean confirmed) {
        SorItem it = new SorItem(code);
        it.setHeader("desc " + code, unit, "9954", gstBp, confirmed ? "Notn 15/2025" : "", "DSR 2023", null, confirmed);
        it.setDirectRate(ratePaise);
        return it;
    }
}
