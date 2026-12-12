package devintel.ai;

import devintel.exception.Problem;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class LocalModel {
  private final ChatClient chat;
  private final EmbeddingModel encoder;
  private final boolean enabled;

  public LocalModel(
      ChatClient.Builder builder,
      EmbeddingModel encoder,
      @Value("${devintel.embeddings}") boolean enabled) {
    chat = builder.build();
    this.encoder = encoder;
    this.enabled = enabled;
  }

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

  public float[] embed(String text) {
    if (!enabled) return null;
    try {
      return encoder.embed(text.substring(0, Math.min(480, text.length())));
    } catch (RuntimeException e) {
      throw new Problem(
          HttpStatus.SERVICE_UNAVAILABLE,
          "Embedding failed. Start Ollama and pull all-minilm or disable EMBEDDINGS.");
    }
  }
}
