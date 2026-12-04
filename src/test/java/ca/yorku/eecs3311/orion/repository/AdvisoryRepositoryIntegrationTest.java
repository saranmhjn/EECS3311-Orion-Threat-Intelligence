package ca.yorku.eecs3311.orion.repository;

import ca.yorku.eecs3311.orion.database.DatabaseManager;
import ca.yorku.eecs3311.orion.model.AdvisoryFilter;
import ca.yorku.eecs3311.orion.model.ThreatAdvisory;
import ca.yorku.eecs3311.orion.tool.LogParserTool;
import ca.yorku.eecs3311.orion.util.ReportExporter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class AdvisoryRepositoryIntegrationTest {
    @TempDir Path temp;

    private static ThreatAdvisory advisory(String id, String severity, String description) {
        return new ThreatAdvisory(id, "Title " + id, severity, "Vendor", "Product", "RCE", description, "2026-01-01");
    }

    @Test void storesReplacesLooksUpFiltersAndExportsCorrelatedLogFindings() throws Exception {
        try (DatabaseManager db = new DatabaseManager("jdbc:sqlite::memory:")) {
            AdvisoryRepository repo = new AdvisoryRepository(db.getConnection());
            ThreatAdvisory original = advisory("CVE-2026-0001", "HIGH", "unauthorized access observed");
            repo.saveAll(List.of(original, advisory("CVE-2026-0002", "LOW", "routine issue")));
            repo.saveAll(List.of(advisory("CVE-2026-0001", "CRITICAL", "updated description")));

            assertEquals(2, repo.findAll().size(), "same ID replaces, rather than duplicates, a row");
            assertEquals("updated description", repo.findById("CVE-2026-0001").getDescription());
            assertNull(repo.findById("not-a-cve"));
            AdvisoryFilter filter = new AdvisoryFilter();
            filter.setSeverityThreshold("CRITICAL");
            List<ThreatAdvisory> filtered = repo.findByCriteria(filter);
            assertEquals(1, filtered.size());
            assertEquals("2026-01-01", filtered.get(0).getPublishedDate());
            assertTrue(repo.findByCriteria(new AdvisoryFilter()).size() == 2);
            assertThrows(IllegalArgumentException.class, () -> repo.findByCriteria(null));
        }
    }

    @Test void endToEndStoresCorrelatesAndCreatesMarkdownBriefing() throws Exception {
        Path log = temp.resolve("events.log");
        Files.writeString(log, "CVE-2026-0003: failed login from 203.0.113.8\nnormal login\n");
        try (DatabaseManager db = new DatabaseManager("jdbc:sqlite::memory:")) {
            AdvisoryRepository repo = new AdvisoryRepository(db.getConnection());
            ThreatAdvisory item = advisory("CVE-2026-0003", "HIGH", "failed login campaign from 203.0.113.8");
            repo.saveAll(List.of(item));
            ThreatAdvisory stored = repo.findById("CVE-2026-0003");
            assertNotNull(stored);
            @SuppressWarnings("unchecked")
            List<String> anomalies = (List<String>) new LogParserTool().execute(Map.of("filePath", log.toString()));
            assertEquals(1, anomalies.size());
            Path report = temp.resolve("briefing.md");
            assertTrue(new ReportExporter().exportToMarkdown(List.of(stored), report.toString()));
            String markdown = Files.readString(report);
            assertTrue(markdown.contains("Total Advisories Included: 1"));
            assertTrue(markdown.contains("CVE-2026-0003"));
            assertTrue(markdown.contains("failed login campaign"));
        }
    }

    @Test void validatesNullInputsAndHandlesEmptyCollectionsAndBadReportPath() throws Exception {
        try (DatabaseManager db = new DatabaseManager("jdbc:sqlite::memory:")) {
            AdvisoryRepository repo = new AdvisoryRepository(db.getConnection());
            repo.saveAll(List.of());
            assertTrue(repo.findAll().isEmpty());
            assertThrows(IllegalArgumentException.class, () -> repo.saveAll(null));
            assertThrows(IllegalArgumentException.class, () -> repo.findByCriteria(null));
        }
        ReportExporter exporter = new ReportExporter();
        assertThrows(IllegalArgumentException.class, () -> exporter.exportToMarkdown(null, "x.md"));
        assertThrows(IllegalArgumentException.class, () -> exporter.exportToMarkdown(List.of(), " "));
        assertFalse(exporter.exportToMarkdown(List.of(), temp.resolve("missing-dir/report.md").toString()));
        Path empty = temp.resolve("empty.md");
        assertTrue(exporter.exportToMarkdown(List.of(), empty.toString()));
        assertTrue(Files.readString(empty).contains("Total Advisories Included: 0"));
    }
}
