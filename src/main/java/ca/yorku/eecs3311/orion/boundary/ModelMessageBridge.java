package ca.yorku.eecs3311.orion.boundary;

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.KeyValue;
import io.opentelemetry.api.common.Value;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.context.Context;
import io.opentelemetry.sdk.logs.LogRecordProcessor;
import io.opentelemetry.sdk.logs.ReadWriteLogRecord;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Adds OpenAI SDK message log events to their automatically-created model span. */
final class ModelMessageBridge implements LogRecordProcessor {
    private final Map<String, JSONArray> inputs = new LinkedHashMap<>();

    @Override public synchronized void onEmit(Context context, ReadWriteLogRecord record) {
        if (!record.getInstrumentationScopeInfo().getName().equals("io.opentelemetry.openai-java-1.1")) return;
        Span span = Span.fromContext(context);
        if (!span.isRecording()) return;
        String event = record.getAttribute(AttributeKey.stringKey("event.name"));
        Object converted = convert(record.getBodyValue());
        if (!(converted instanceof JSONObject body) || event == null) return;
        String id = span.getSpanContext().getSpanId();
        if (event.equals("gen_ai.choice")) {
            JSONObject message = body.optJSONObject("message");
            if (message != null && (message.has("content") || message.has("tool_calls"))) {
                span.setAttribute("gen_ai.output.messages", new JSONArray().put(
                        new JSONObject(message.toString()).put("role", "assistant")).toString());
            }
            inputs.remove(id);
            return;
        }
        String role = switch (event) {
            case "gen_ai.system.message" -> body.optString("role", "system");
            case "gen_ai.user.message" -> "user";
            case "gen_ai.assistant.message" -> "assistant";
            case "gen_ai.tool.message" -> "tool";
            default -> null;
        };
        if (role == null || (!body.has("content") && !body.has("tool_calls")) || inputs.size() >= 128) return;
        inputs.computeIfAbsent(id, ignored -> new JSONArray())
                .put(new JSONObject(body.toString()).put("role", role));
        span.setAttribute("gen_ai.input.messages", inputs.get(id).toString());
    }

    private static Object convert(Value<?> value) {
        if (value == null) return JSONObject.NULL;
        return switch (value.getType()) {
            case STRING, BOOLEAN, LONG, DOUBLE -> value.getValue();
            case ARRAY -> {
                JSONArray array = new JSONArray();
                for (Object item : (List<?>) value.getValue()) array.put(convert((Value<?>) item));
                yield array;
            }
            case KEY_VALUE_LIST -> {
                JSONObject object = new JSONObject();
                for (Object item : (List<?>) value.getValue()) {
                    KeyValue field = (KeyValue) item;
                    object.put(field.getKey(), convert(field.getValue()));
                }
                yield object;
            }
            default -> JSONObject.NULL;
        };
    }
}
