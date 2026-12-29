package openmsme.dsr.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Risk 5: look-alike item codes must not become two entries, and a removal must not quietly break an estimate. */
class BookTest {

    @Test
    void refusesADuplicateCode() {
        Book b = new Book();
        b.addItem(Fixtures.item("2.5.1", "cum", 100, 1800, true));
        assertThrows(IllegalStateException.class,
                () -> b.addItem(Fixtures.item("2.5.1", "cum", 200, 1800, true)));
    }

    @Test
    void refusesACodeDifferingOnlyInCaseOrSpaces() {
        Book b = new Book();
        b.addItem(Fixtures.item("RA 4.1", "cum", 100, 1800, true));
        assertThrows(IllegalStateException.class,
                () -> b.addItem(Fixtures.item("ra4.1", "cum", 200, 1800, true)));
        assertThrows(IllegalStateException.class,
                () -> b.addItem(Fixtures.item(" RA 4.1 ", "cum", 200, 1800, true)));
    }

    @Test
    void keepsGenuinelyDifferentCodesApart() {
        Book b = new Book();
        b.addItem(Fixtures.item("2.5.1", "cum", 100, 1800, true));
        b.addItem(Fixtures.item("2.51", "cum", 200, 1800, true)); // a different item, not a look-alike
        assertEquals(2, b.items().size());
    }

    @Test
    void renamingOntoAnotherCodeIsRefused() {
        Book b = new Book();
        b.addItem(Fixtures.item("A", "cum", 100, 1800, true));
        b.addItem(Fixtures.item("B", "cum", 200, 1800, true));
        SorItem renamed = Fixtures.item("a", "cum", 100, 1800, true); // collides with A, not B
        assertThrows(IllegalStateException.class, () -> b.updateItem("B", renamed));
    }

    @Test
    void namesTheEstimatesUsingAnItem() {
        Book b = new Book();
        b.addItem(Fixtures.item("A", "cum", 100, 1800, true));
        Project p = b.createProject("Hospital", "Delhi", Project.BASE_INDEX_BP, "");
        b.addLine(p.id(), "A", new BigDecimal("1"));
        List<String> using = b.projectsUsing("a"); // look-alike lookup
        assertTrue(using.contains("Hospital"));
    }

    @Test
    void loadingTwoItemsWithTheSameCodeIsRefused() {
        Book b = new Book();
        assertThrows(IllegalArgumentException.class, () -> b.restore(
                List.of(Fixtures.item("X", "cum", 1, 0, true), Fixtures.item("x", "cum", 2, 0, true)),
                List.of(), 1));
    }
}
