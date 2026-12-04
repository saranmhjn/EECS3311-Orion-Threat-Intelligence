package ca.yorku.eecs3311.orion.boundary;

import ca.yorku.eecs3311.orion.controller.AgentController;
import ca.yorku.eecs3311.orion.database.DatabaseManager;
import ca.yorku.eecs3311.orion.llm.LLMClient;
import com.sun.net.httpserver.HttpServer;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.Span;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class EvalMainTest {
    @Test void processesMultiTurnJsonLinesWithOneControllerAndRequestScopedTraces() throws Exception {
        AtomicInteger exported = new AtomicInteger();
        HttpServer receiver = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        receiver.createContext("/v1/traces", exchange -> {
            exchange.getRequestBody().readAllBytes();
            exported.incrementAndGet();
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        receiver.start();

        List<String> prompts = new ArrayList<>();
        LLMClient fake = new LLMClient() {
            @Override public String generate(String prompt) { throw new AssertionError("network-free telemetry overload expected"); }
            @Override public String generate(String prompt, OpenTelemetry telemetry) {
                prompts.add(prompt);
                Span span = telemetry.getTracer("test-fake-llm").spanBuilder("fake_model_call").startSpan();
                span.end();
                return "response-" + prompts.size();
            }
        };

        try (DatabaseManager db = new DatabaseManager("jdbc:sqlite::memory:")) {
            AgentController controller = new AgentController(db, fake);
            String endpoint = "http://127.0.0.1:" + receiver.getAddress().getPort() + "/v1/traces";
            String otlp = new JSONObject().put("OTEL_EXPORTER_OTLP_TRACES_ENDPOINT", endpoint)
                    .put("OTEL_EXPORTER_OTLP_TRACES_PROTOCOL", "http/protobuf")
                    .put("OTEL_EXPORTER_OTLP_TRACES_HEADERS", "Authorization=Bearer test-token").toString();
            String input = new JSONObject().put("id", "step-1").put("input", "first question")
                    .put("otlp", new JSONObject(otlp)) + "\n"
                    + new JSONObject().put("id", "step-2").put("input", "second question")
                    .put("otlp", new JSONObject(otlp)) + "\n";
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            try (PrintWriter writer = new PrintWriter(output, true, StandardCharsets.UTF_8)) {
                EvalMain.runSession(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)), writer, controller);
            }

            String[] lines = output.toString(StandardCharsets.UTF_8).strip().split("\\R");
            assertEquals(2, lines.length);
            JSONObject first = new JSONObject(lines[0]);
            JSONObject second = new JSONObject(lines[1]);
            assertEquals("step-1", first.getString("id"));
            assertEquals("response-1", first.getString("output"));
            assertTrue(first.getBoolean("telemetry_export_ok"));
            assertEquals("step-2", second.getString("id"));
            assertEquals("response-2", second.getString("output"));
            assertTrue(second.getBoolean("telemetry_export_ok"));
            assertEquals(4, exported.get(), "two spans per request are exported by the simple span processor");
            assertTrue(prompts.get(1).contains("User Query: first question"));
            assertTrue(prompts.get(1).contains("Agent Response: response-1"));
        } finally {
            receiver.stop(0);
        }
    }

    @Test void rejectsMalformedJsonLineWithoutWritingAProtocolResponse() throws Exception {
        try (DatabaseManager db = new DatabaseManager("jdbc:sqlite::memory:")) {
            AgentController controller = new AgentController(db, prompt -> "unused");
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            try (PrintWriter writer = new PrintWriter(output, true, StandardCharsets.UTF_8)) {
                assertThrows(Exception.class, () -> EvalMain.runSession(
                        new ByteArrayInputStream("not-json\n".getBytes(StandardCharsets.UTF_8)), writer, controller));
            }
            assertEquals(0, output.size());
        }
    }
}
