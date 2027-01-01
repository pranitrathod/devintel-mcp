package devintel.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import devintel.exception.Problem;
import java.util.*;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class LocalModel implements LanguageModel, SourceEmbeddings {
  private final ChatClient chat;
  private final String model;
  private final ObjectMapper mapper;
  private final EmbeddingModel encoder;
  private final boolean enabled;

  public LocalModel(
      ChatClient.Builder builder,
      ObjectMapper mapper,
      @Value("${spring.ai.ollama.chat.options.model}") String model,
      EmbeddingModel encoder,
      @Value("${devintel.embeddings}") boolean enabled) {
    chat = builder.build();
    this.model = model;
    this.mapper = mapper;
    this.encoder = encoder;
    this.enabled = enabled;
  }

  @Override
  public String ask(String instructions, String input) {
    try {
      String answer = chat.prompt().system(instructions).user(input).call().content();
      if (answer == null || answer.isBlank()) throw new IllegalStateException();
      return answer;
    } catch (RuntimeException e) {
      throw new Problem(
          HttpStatus.SERVICE_UNAVAILABLE,
          "No response from local Ollama. Check ollama serve, ollama list and CHAT_MODEL.");
    }
  }

  // Constrain the output locally. The application owns citation rendering.
  @Override
  public Explanation explain(String instructions, String input, int count) {
    var numbers = java.util.stream.IntStream.rangeClosed(1, count).boxed().toList();
    var fields = new LinkedHashMap<String, Object>();
    fields.put("answer", Map.of("type", "string"));
    fields.put(
        "sources",
        Map.of(
            "type",
            "array",
            "minItems",
            1,
            "maxItems",
            6,
            "items",
            Map.of("type", "integer", "enum", numbers)));
    var schema =
        Map.of("type", "object", "required", List.copyOf(fields.keySet()), "properties", fields);
    String json;
    try {
      var options =
          OllamaChatOptions.builder()
              .model(model)
              .format(schema)
              .temperature(0.0)
              .numPredict(360)
              .build();
      json = chat.prompt().options(options).system(instructions).user(input).call().content();
    } catch (RuntimeException unavailable) {
      throw new Problem(
          HttpStatus.SERVICE_UNAVAILABLE,
          "No response from local Ollama. Check ollama serve, ollama list and CHAT_MODEL.");
    }
    try {
      var result = mapper.readValue(json, Explanation.class);
      if (result == null
          || result.answer() == null
          || result.answer().isBlank()
          || result.sources() == null
          || result.sources().isEmpty()
          || !numbers.containsAll(result.sources())) throw new IllegalArgumentException();
      return result;
    } catch (Exception invalid) {
      throw new Problem("The local model did not return a supported answer.");
    }
  }

  @Override
  public float[] embed(String text) {
    return enabled ? embedBatch(List.of(text)).getFirst() : null;
  }

  @Override
  public List<float[]> embedBatch(List<String> texts) {
    if (!enabled || texts.isEmpty()) return List.of();
    try {
      var inputs =
          texts.stream().map(text -> text.substring(0, Math.min(480, text.length()))).toList();
      var vectors = encoder.embed(inputs);
      if (vectors.size() != inputs.size()
          || vectors.stream().anyMatch(v -> v == null || v.length == 0))
        throw new IllegalStateException("Incomplete embedding response");
      return vectors;
    } catch (RuntimeException e) {
      throw new Problem(
          HttpStatus.SERVICE_UNAVAILABLE,
          "Embedding failed. Start Ollama and pull all-minilm or disable EMBEDDINGS.");
    }
  }
}
