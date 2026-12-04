package ca.yorku.eecs3311.orion.boundary;

import ca.yorku.eecs3311.orion.controller.AgentController;
import ca.yorku.eecs3311.orion.database.DatabaseManager;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.Scope;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;

/** Headless KUMA JSON-lines evaluation entry point. */
public final class EvalMain {
    private EvalMain() { }

    public static void main(String[] args) {
        PrintWriter protocolOut = new PrintWriter(System.out, true, StandardCharsets.UTF_8);
        System.setOut(new java.io.PrintStream(System.err, true, StandardCharsets.UTF_8));
        if (args.length != 1 || !"--eval-session".equals(args[0])) {
            System.err.println("Usage: java -jar my-agent.jar --eval-session");
            System.exit(2);
            return;
        }

        DatabaseManager database = null;
        try {
            database = new DatabaseManager();
            AgentController controller = new AgentController(database);
            runSession(System.in, protocolOut, controller);
        } catch (Exception error) {
            System.err.println("Evaluation failed. Check agent execution and trace export.");
            System.exit(1);
        } finally {
            if (database != null) {
                try { database.getConnection().close(); }
                catch (Exception error) { System.err.println("Could not close database connection."); }
            }
        }
    }

    /** Runs the line protocol with an injected controller for isolated integration tests. */
    static void runSession(java.io.InputStream input, PrintWriter protocolOut,
                           AgentController controller) throws Exception {
        BufferedReader in = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
        String line;
        while ((line = in.readLine()) != null) {
            JSONObject request = new JSONObject(line);
            String id = request.getString("id");
            String output;
            boolean telemetryOk = false;
            try (EvalTrace trace = EvalTrace.fromSettings(request.getJSONObject("otlp"))) {
                Span invocation = trace.tracer().spanBuilder("invoke_agent orion").startSpan();
                invocation.setAttribute("gen_ai.operation.name", "invoke_agent");
                try (Scope scope = invocation.makeCurrent()) {
                    output = controller.handleNaturalQuery(request.getString("input"), trace.telemetry());
                    invocation.setStatus(StatusCode.OK);
                } catch (RuntimeException error) {
                    invocation.setStatus(StatusCode.ERROR);
                    throw error;
                } finally {
                    invocation.end();
                }
                try {
                    trace.requireDelivered();
                    telemetryOk = true;
                } catch (RuntimeException exportError) {
                    System.err.println("Trace export incomplete; returning the actual answer.");
                }
            }
            protocolOut.println(new JSONObject().put("id", id).put("output", output)
                    .put("telemetry_export_ok", telemetryOk));
            if (protocolOut.checkError()) throw new IllegalStateException("Response pipe closed");
        }
    }
}
