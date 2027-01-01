package devintel.service.impl;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import devintel.ai.LocalModel;
import devintel.entity.SourceUnit;
import devintel.repository.SourceRepository;
import devintel.service.ProjectIndex;
import devintel.util.EvidenceSearch;
import devintel.util.TextSources;
import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.*;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.ai.ollama.api.OllamaApi;

class SourceIndexTest {
  private final List<SourceUnit> rows = new ArrayList<>();
  private final List<Integer> batches = new CopyOnWriteArrayList<>();
  private int loads;
  private volatile boolean incompleteResponse;
  private HttpServer server;
  private SourceSearchImpl source;
  private DeclarationEmbeddings embeddings;

  @BeforeEach
  void start() throws Exception {
    var mapper = new ObjectMapper();
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/api/embed",
        exchange -> {
          try (exchange) {
            int size = mapper.readTree(exchange.getRequestBody()).get("input").size();
            batches.add(size);
            var vectors =
                Collections.nCopies(incompleteResponse && size == 1 ? 0 : size, List.of(1.0, 0.0));
            var body = mapper.writeValueAsBytes(Map.of("model", "test", "embeddings", vectors));
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
          }
        });
    server.start();
    var api =
        OllamaApi.builder().baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).build();
    var encoder = OllamaEmbeddingModel.builder().ollamaApi(api).build();
    var chat =
        ChatClient.builder(
            prompt -> {
              throw new IllegalStateException("offline");
            });
    var model = new LocalModel(chat, mapper, "test", encoder, true);
    var repository =
        (SourceRepository)
            Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[] {SourceRepository.class},
                (proxy, method, args) ->
                    switch (method.getName()) {
                      case "revision" -> rows.getLast().id;
                      case "findByOwnerOrderById" -> {
                        loads++;
                        yield rows;
                      }
                      default -> throw new AssertionError(method);
                    });
    embeddings = new DeclarationEmbeddings(model);
    source =
        new SourceSearchImpl(
            new ProjectIndex(repository, () -> "test"),
            repository,
            model,
            new EvidenceSearch(),
            () -> "test",
            new SourceAnswerService(model));
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  private void addMethod(long id) {
    var unit =
        new SourceUnit("OrderDao.lookup", "OrderDao.java", 1, 1, "void lookup() {}", "method", "");
    unit.id = id;
    rows.add(unit);
  }

  @Test
  void batchesJavaAndSkipsText() {
    for (int i = 1; i <= 65; i++) addMethod(i);
    TextSources.chunk("index.html", "<title>Menu</title>", rows);
    assertTrue(embeddings.embedDeclarations(rows));
    assertEquals(List.of(32, 32, 1), batches);
    assertEquals("[1.0, 0.0]", rows.get(64).embedding);
    assertNull(rows.getLast().embedding);
  }

  @Test
  void noVectorsMeansNoModelLookupAndOneLoadUntilReimport() {
    addMethod(1);
    assertEquals("OrderDao.lookup", source.search("OrderDao.lookup").getFirst().symbol());
    assertTrue(source.answer("OrderDao.lookup").interpretation().contains("Static matches"));
    assertTrue(batches.isEmpty());
    assertEquals(1, loads);
    rows.clear();
    TextSources.chunk("index.html", "<title>Menu</title>", rows);
    rows.getFirst().id = 2L;
    assertEquals("index.html", source.search("Menu").getFirst().path());
    assertEquals(2, loads);
  }

  @Test
  void incompleteSecondBatchDiscardsEarlierVectors() {
    incompleteResponse = true;
    for (int i = 1; i <= 33; i++) addMethod(i);
    assertFalse(embeddings.embedDeclarations(rows));
    assertEquals(List.of(32, 1), batches);
    assertTrue(rows.stream().allMatch(unit -> unit.embedding == null));
  }

  @Test
  void serverLostAfterIndexingStillReturnsSource() {
    addMethod(1);
    assertTrue(embeddings.embedDeclarations(rows));
    server.stop(0);
    assertEquals("OrderDao.lookup", source.search("OrderDao.lookup").getFirst().symbol());
  }
}
