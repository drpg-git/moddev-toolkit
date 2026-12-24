package dev.moddevtoolkit.core;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CoreTest {
    @TempDir Path dir;

    @Test void slugs() {
        assertEquals("cascade_river_fix", Slug.of(" Cascade river fix! "));
        assertEquals("vodopady_schuka", Slug.of("Водопады: щука"));
        assertEquals("inbox", Slug.of("  "));
        assertEquals("con_tag", Slug.of("CON"));
        assertFalse(Slug.of("../../etc").contains("."));
        assertNotEquals(Slug.of("滝"), Slug.of("川"));
    }

    @Test void reportRoundTrip() throws IOException {
        ReportStore store = new ReportStore(dir.resolve("moddev_toolkit"));
        Report report = new Report();
        report.tag = "Cascade river fix";
        report.note = "Вода висит | в воздухе\nвторая строка \"x\"";
        report.facts.put("dimension", "minecraft:overworld");
        report.facts.put("position", "1 64 -3");
        report.attachText("world/blocks.txt", "blocks", "abc");
        report.attachText("world/chunks/0_0.nbt", "chunk", "x");
        report.attachText("world/chunks/0_1.nbt", "chunk", "x");
        report.attach("bad.bin", "fails", p -> { throw new IOException("disk"); });
        Path first = store.save(report);
        Path second = store.save(report);
        assertNotEquals(first, second);

        List<ReportStore.Entry> all = store.reports();
        assertEquals(2, all.size());
        assertEquals("open", all.get(0).get("status"));
        assertEquals("minecraft:overworld", all.get(0).get("dimension"));
        assertEquals(report.note, all.get(0).note);
        String md = ReportStore.readText(first.resolve("report.md"));
        assertTrue(md.contains("`bad.bin` was not written"));
        assertFalse(md.contains("[bad.bin]"));
        assertTrue(md.contains("NBT of 2 chunks"));
        assertFalse(md.contains("0_0.nbt"));
        assertTrue(md.contains("\nstatus: open\n"));

        store.setStatus(first, "fixed");
        assertEquals(md.replace("status: open", "status: fixed"), ReportStore.readText(first.resolve("report.md")));
        assertTrue(ReportStore.readText(store.root.resolve("INDEX.md")).contains("| fixed | [cascade_river_fix/"));
        assertEquals("Cascade river fix", store.tags().get(0).title);
        try (java.util.stream.Stream<Path> files = Files.walk(store.root)) {
            assertTrue(files.noneMatch(p -> p.getFileName().toString().startsWith(".writing") || p.toString().endsWith(".tmp")));
        }
    }

    @Test void guideKeepsPeoplesText() throws IOException {
        ReportStore store = new ReportStore(dir.resolve("f"));
        store.prepare();
        Path guide = store.root.resolve("AGENTS.md");
        String fresh = ReportStore.readText(guide);
        ReportStore.writeText(guide, "Before\n" + fresh.replace("## Rules", "## Old rules") + "After\n");
        store.prepare();
        assertEquals("Before\n" + fresh + "After\n", ReportStore.readText(guide));
    }

    @Test void blocksAsText() {
        BlockArea area = new BlockArea(-1, 10, 5, 3, 2, 2);
        for (int x = -1; x < 2; x++) for (int z = 5; z < 7; z++) {
            area.set(x, 10, z, "minecraft:stone");
            area.set(x, 11, z, "minecraft:air");
        }
        area.set(0, 10, 6, "minecraft:water[level=8]");
        area.set(1, 10, 6, "minecraft:water[level=0]");
        String text = area.toText();
        assertTrue(text.contains("y=11 all .\ny=10\nz=5 |###\nz=6 |#80\n"), text);
        assertEquals(6, area.stateCounts().get("minecraft:air"));
    }

    @Test void manyBlocksFallBackToCoordinates() {
        BlockArea area = new BlockArea(0, 0, 0, 200, 1, 1);
        for (int x = 0; x < 200; x++) area.set(x, 0, 0, "m:b" + (1000 + x) + "[lit=true]");
        assertTrue(area.toText().contains("\n199 0 0 m:b1199[lit=true]\n"));
    }

    @Test void logKeepsRecentLinesAndOldErrors() {
        LogBuffer log = new LogBuffer(1000);
        log.add(new LogBuffer.Line(0, "ERROR", "mod", "main", "boom", "java.lang.X\n\tat y"));
        log.add(new LogBuffer.Line(5000, "INFO", "mod", "main", "ok", null));
        assertEquals(1, log.since(0).size());
        assertEquals(1, log.problemsSinceLaunch().get("mod: boom | java.lang.X"));
    }
}
