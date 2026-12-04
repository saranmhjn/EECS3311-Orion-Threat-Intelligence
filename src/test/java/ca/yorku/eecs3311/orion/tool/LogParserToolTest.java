package ca.yorku.eecs3311.orion.tool;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class LogParserToolTest {
    @TempDir Path temp;

    @Test void matchesSecurityTermsCaseInsensitivelyAndLeavesNormalLinesOut() throws Exception {
        Path log = temp.resolve("audit.log");
        Files.writeString(log, "user login succeeded\nLogin FAILED for admin\nUNAUTHORIZED request\nbulk export\n");
        @SuppressWarnings("unchecked")
        var anomalies = (java.util.List<String>) new LogParserTool().execute(Map.of("filePath", log.toString()));
        assertEquals(3, anomalies.size());
        assertTrue(anomalies.get(0).contains("FAILED"));
        assertTrue(anomalies.get(1).contains("UNAUTHORIZED"));
        assertTrue(anomalies.get(2).contains("bulk"));
    }

    @Test void emptyFileHasNoMatchesAndMissingFileReportsFailure() throws Exception {
        Path empty = temp.resolve("empty.log");
        Files.createFile(empty);
        assertTrue(((java.util.List<?>) new LogParserTool().execute(Map.of("filePath", empty.toString()))).isEmpty());
        Exception error = assertThrows(Exception.class,
                () -> new LogParserTool().execute(Map.of("filePath", temp.resolve("missing.log").toString())));
        assertTrue(error.getMessage().contains("Log parsing failed"));
    }

    @Test void nullOrEmptyPathUsesDocumentedSimulationFallback() throws Exception {
        var tool = new LogParserTool();
        assertEquals(1, ((java.util.List<?>) tool.execute(Map.of())).size());
        assertEquals(1, ((java.util.List<?>) tool.execute(Map.of("filePath", ""))).size());
        assertThrows(IllegalArgumentException.class, () -> tool.execute(null));
    }
}
