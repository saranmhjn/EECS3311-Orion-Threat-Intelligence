package ca.yorku.eecs3311.orion.util;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class IocExtractorTest {
    private final IocExtractor extractor = new IocExtractor();

    @Test void extractsBoundaryIpv4AndBothSupportedHashLengthsInStableOrder() {
        String md5 = "0123456789abcdef0123456789abcdef";
        String sha256 = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        assertEquals(List.of("IP: 0.0.0.0", "IP: 255.255.255.255", "Hash: " + md5, "Hash: " + sha256),
                extractor.extractIocs("0.0.0.0 255.255.255.255 " + md5 + " " + sha256));
    }

    @Test void rejectsInvalidIpv4AndDeduplicatesExactIndicators() {
        String hash = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        assertEquals(List.of("IP: 1.2.3.4", "Hash: " + hash),
                extractor.extractIocs("1.2.3.4 1.2.3.4 256.1.1.1 " + hash + " " + hash));
    }

    @Test void extractsCompleteUrlsIncludingIpPathsAndDeduplicatesThem() {
        String text = "https://example.com/a?q=1 http://192.0.2.55/payload.ps1 " +
                "https://example.com/a?q=1 http://192.0.2.55/payload.ps1.";
        assertEquals(List.of(
                "URL: https://example.com/a?q=1",
                "URL: http://192.0.2.55/payload.ps1",
                "IP: 192.0.2.55"), extractor.extractIocs(text));
    }

    @Test void nullAndEmptyTextReturnEmptyLists() {
        assertTrue(extractor.extractIocs(null).isEmpty());
        assertTrue(extractor.extractIocs("").isEmpty());
    }
}
