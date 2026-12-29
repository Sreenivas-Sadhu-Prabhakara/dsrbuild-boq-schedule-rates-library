package openmsme.dsr.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import openmsme.dsr.domain.Project;
import openmsme.dsr.domain.SorItem;

/** Risk 23: a damaged data file must be refused, and a refused change must not corrupt memory or disk. */
class StoreTest {

    private static SorItem item(String code) {
        SorItem it = new SorItem(code);
        it.setHeader("d", "cum", "", 1800, "", "", null, true);
        it.setDirectRate(45050);
        return it;
    }

    @Test
    void startsEmptyAndPersistsAcrossReopen(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("data.json");
        Store s = Store.open(file);
        assertEquals(0, (int) s.read(b -> b.items().size()));
        s.update(b -> b.addItem(item("A1")));
        Store reopened = Store.open(file);
        assertEquals(1, (int) reopened.read(b -> b.items().size()));
        assertEquals(45050, (long) reopened.read(b -> b.item("A1").directRatePaise()));
    }

    @Test
    void refusesADamagedFile(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("data.json");
        Files.writeString(file, "{ this is not json", StandardCharsets.UTF_8);
        assertThrows(IOException.class, () -> Store.open(file));
    }

    @Test
    void anEmptyFileIsTreatedAsNoDataNotAnError(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("data.json");
        Files.writeString(file, "", StandardCharsets.UTF_8);
        assertEquals(0, (int) Store.open(file).read(b -> b.items().size()));
    }

    @Test
    void aRefusedChangeIsRolledBack(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("data.json");
        Store s = Store.open(file);
        s.update(b -> b.addItem(item("A1")));
        // adding a duplicate throws; the store must roll the book back to one item
        assertThrows(IllegalStateException.class, () -> s.update(b -> b.addItem(item("A1"))));
        assertEquals(1, (int) s.read(b -> b.items().size()));
        // and the file on disk still reads back as one item
        assertEquals(1, (int) Store.open(file).read(b -> b.items().size()));
    }

    @Test
    void projectLinesSurviveAReopen(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("data.json");
        Store s = Store.open(file);
        s.update(b -> {
            b.addItem(item("A1"));
            Project p = b.createProject("Est", "Delhi", 11250, "note");
            b.addLine(p.id(), "A1", new BigDecimal("12.5"));
        });
        Store reopened = Store.open(file);
        assertEquals(new BigDecimal("12.5"),
                reopened.read(b -> b.projects().get(0).lines().get(0).quantity()));
    }
}
