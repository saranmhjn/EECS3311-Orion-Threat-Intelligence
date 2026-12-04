package ca.yorku.eecs3311.orion.boundary;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.exporter.otlp.http.trace.OtlpHttpSpanExporter;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.logs.SdkLoggerProvider;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import org.json.JSONObject;

import java.time.Duration;
import java.util.Collection;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;

/** Request-scoped OTLP trace exporter for one evaluation input. */
final class EvalTrace implements AutoCloseable {
    private final CheckedExporter exporter;
    private final SdkTracerProvider provider;
    private final SdkLoggerProvider logs;
    private final OpenTelemetrySdk telemetry;

    private EvalTrace(CheckedExporter exporter) {
        this.exporter = exporter;
        this.provider = SdkTracerProvider.builder()
                .addSpanProcessor(SimpleSpanProcessor.create(exporter)).build();
        this.logs = SdkLoggerProvider.builder()
                .addLogRecordProcessor(new ModelMessageBridge()).build();
        this.telemetry = OpenTelemetrySdk.builder().setTracerProvider(provider)
                .setLoggerProvider(logs).build();
    }

    static EvalTrace fromSettings(JSONObject settings) {
        String endpoint = settings.getString("OTEL_EXPORTER_OTLP_TRACES_ENDPOINT");
        String protocol = settings.getString("OTEL_EXPORTER_OTLP_TRACES_PROTOCOL");
        String headers = settings.getString("OTEL_EXPORTER_OTLP_TRACES_HEADERS");
        String prefix = "Authorization=";
        if (!"http/protobuf".equals(protocol) || !headers.startsWith(prefix + "Bearer ")) {
            throw new IllegalArgumentException("Invalid course OTLP settings");
        }
        SpanExporter delegate = OtlpHttpSpanExporter.builder().setEndpoint(endpoint)
                .addHeader("Authorization", headers.substring(prefix.length()))
                .setTimeout(Duration.ofSeconds(3)).build();
        return new EvalTrace(new CheckedExporter(delegate));
    }

    Tracer tracer() { return provider.get("orion.eval-session"); }
    OpenTelemetry telemetry() { return telemetry; }

    void requireDelivered() {
        boolean flushed = provider.forceFlush().join(4, TimeUnit.SECONDS).isSuccess();
        boolean delivered = !exporter.exports.isEmpty()
                && CompletableResultCode.ofAll(exporter.exports).join(4, TimeUnit.SECONDS).isSuccess();
        if (!flushed || !delivered) throw new IllegalStateException("Trace export failed");
    }

    @Override public void close() { provider.close(); logs.close(); }

    private static final class CheckedExporter implements SpanExporter {
        private final SpanExporter delegate;
        private final Collection<CompletableResultCode> exports = new ConcurrentLinkedQueue<>();
        CheckedExporter(SpanExporter delegate) { this.delegate = delegate; }
        @Override public CompletableResultCode export(Collection<SpanData> spans) {
            CompletableResultCode result = delegate.export(spans);
            exports.add(result);
            return result;
        }
        @Override public CompletableResultCode flush() { return delegate.flush(); }
        @Override public CompletableResultCode shutdown() { return delegate.shutdown(); }
    }
}
