package devintel;

import static org.junit.jupiter.api.Assertions.*;

import devintel.config.Target;
import devintel.repository.SourceRepository;
import devintel.service.BuildGuide;
import devintel.service.impl.ProjectChatImpl;
import devintel.util.*;
import java.lang.reflect.Proxy;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

class BuildGuideTest {
  private final BuildGuide guide = new BuildGuide(new JavaAnalyzer(), "configured-model");

  @Test
  void buildReferencesBelongToThisBuildEvenWhenAnotherProjectIsLoaded() throws Exception {
    var imported = new JavaAnalyzer().parse(Map.of("Other.java", "class Other { void run(){} }"));
    SourceRepository repository =
        (SourceRepository)
            Proxy.newProxyInstance(
                SourceRepository.class.getClassLoader(),
                new Class<?>[] {SourceRepository.class},
                (proxy, method, args) -> {
                  if (method.getName().equals("revision")) return 0L;
                  if (method.getName().equals("findAll")) return imported;
                  throw new AssertionError(method);
                });
    var target = new Target("localhost", 5432, "assets", "inventory", "reader", "", Set.of());
    var chat =
        new ProjectChatImpl(
            repository, new EvidenceSearch(), null, null, null, target, null, null, guide);
    var session = new MockHttpSession();
    assertEquals(2, chat.workspace().declarations());
    for (String q :
        List.of(
            "how was devIntell was built",
            "How was DevIntel built?",
            "How does it work?",
            "What is your tech stack?")) {
      var reply = chat.ask(q, session);
      assertTrue(reply.answer().contains("Spring Boot"), q);
      assertTrue(reply.answer().contains("configured-model"));
      assertNull(reply.data());
      assertFalse(reply.evidence().isEmpty());
      for (var ref : reply.evidence()) {
        assertNotEquals("Other.java", ref.path);
        String file = Files.readString(Path.of(ref.path));
        assertTrue(file.contains(ref.body), ref.symbol);
        assertTrue(ref.firstLine > 0 && ref.lastLine <= file.lines().count());
      }
    }
    assertTrue(chat.ask("How does it handle SQL?", session).answer().contains("100 rows"));
    assertTrue(chat.ask("How does it monitor incidents?", session).answer().contains("HTTP"));
    assertTrue(chat.ask("Which model does it use?", session).answer().contains("configured-model"));
    assertTrue(chat.ask("How does it index source?", session).answer().contains("Embeddings"));
    assertEquals(2, chat.workspace().declarations());
  }

  @Test
  void unsupportedClaimsAndTopicSwitches() {
    for (String q :
        List.of(
            "Who built DevIntel?",
            "How much revenue does DevIntel make?",
            "Does DevIntel use Kafka?",
            "How was DevIntel built using Redis?"))
      assertTrue(guide.answer(q).answer().contains("can't verify"), q);
    for (String q :
        List.of(
            "How does this project work?",
            "Code: explain DevIntel",
            "How is the weather?",
            "Which services failed?",
            "General: what is DevIntel?",
            "DevIntel, explain this project")) assertFalse(BuildGuide.matches(q, true), q);
    assertFalse(BuildGuide.matches("How does it work?", false));
  }
}
