package ca.yorku.eecs3311.orion.llm;

import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.models.chat.completions.ChatCompletion;
import com.openai.models.chat.completions.ChatCompletionCreateParams;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.openai.v1_1.OpenAITelemetry;

/**
 * Concrete implementation of LLMClient for Groq's LLaMA 3 70B model.
 * Serves as the high-speed, reliable fallback.
 */
public class GroqLLMClient implements LLMClient {

    private final String apiKey;
    private final OpenAIClient rawClient;
    private static final String API_BASE_URL = "https://api.groq.com/openai/v1";

    public GroqLLMClient() {
        String envKey = System.getenv("GROQ_API_KEY");
        if (envKey == null || envKey.isEmpty()) {
            try {
                java.util.List<String> lines = java.nio.file.Files.readAllLines(java.nio.file.Paths.get(".env"));
                for (String line : lines) {
                    if (line.startsWith("GROQ_API_KEY=")) {
                        envKey = line.substring("GROQ_API_KEY=".length()).trim();
                        break;
                    }
                }
            } catch (Exception e) {
                // File not found, handled below
            }
        }
        
        this.apiKey = (envKey != null && !envKey.isEmpty()) ? envKey.trim() : null;
        this.rawClient = this.apiKey == null ? null : OpenAIOkHttpClient.builder()
                .apiKey(this.apiKey).baseUrl(API_BASE_URL).build();
    }

    @Override
    public String generate(String prompt) {
        return generateWithClient(prompt, null);
    }

    @Override
    public String generate(String prompt, OpenTelemetry telemetry) {
        return generateWithClient(prompt, telemetry);
    }

    private String generateWithClient(String prompt, OpenTelemetry telemetry) {
        if (this.rawClient == null) {
            return "[Offline Simulation] Groq API Key missing. Please check your .env file.";
        }
        try {
            OpenAIClient client = telemetry == null ? rawClient : OpenAITelemetry.builder(telemetry)
                    .setCaptureMessageContent(true).build().wrap(rawClient);
            ChatCompletionCreateParams params = ChatCompletionCreateParams.builder()
                    .model("openai/gpt-oss-120b")
                    .addUserMessage(prompt).build();
            ChatCompletion reply = client.chat().completions().create(params);
            return reply.choices().get(0).message().content().orElse("Warning: AI returned an empty response.");
        } catch (Exception e) {
            return "LLM API Error: " + e.getMessage();
        }
    }
}
