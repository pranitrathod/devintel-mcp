package devintel;

import static org.junit.jupiter.api.Assertions.*;

import devintel.config.Target;
import devintel.repository.SourceRepository;
import devintel.service.BuildGuide;
import devintel.service.ChatSession;
import devintel.service.ProjectIndex;
import devintel.service.WorkspaceService;
import devintel.service.impl.ProjectChatImpl;
import devintel.service.impl.QuestionRouter;
import devintel.util.*;
import java.lang.reflect.Proxy;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;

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
                  if (method.getName().equals("findByOwnerOrderById")) return imported;
                  throw new AssertionError(method);
                });
    var target = new Target("localhost", 5432, "assets", "inventory", "reader", "", Set.of());
    var index = new ProjectIndex(repository, () -> "test");
    var workspace = new WorkspaceService(index, () -> "test", target);
    var router = new QuestionRouter(() -> "Pranit", target, null);
    var chat = new ChatSession(new ProjectChatImpl(index, null, router, guide, null, null));
    assertEquals(2, workspace.current().declarations());
    for (String q :
        List.of(
            "how was devIntell was built",
            "How was DevIntel built?",
            "How does it work?",
            "What is your tech stack?")) {
      var reply = chat.ask(q);
      assertTrue(reply.answer().contains("Spring Boot"), q);
      assertTrue(reply.answer().contains("configured-model"));
      assertNull(reply.data());
      assertFalse(reply.evidence().isEmpty());
      for (var ref : reply.evidence()) {
        assertNotEquals("Other.java", ref.path());
        String file = Files.readString(Path.of(ref.path()));
        assertTrue(file.contains(ref.body()), ref.symbol());
        assertTrue(ref.firstLine() > 0 && ref.lastLine() <= file.lines().count());
      }
    }
    assertTrue(chat.ask("How does it handle SQL?").answer().contains("100 rows"));
    assertTrue(chat.ask("How does it monitor incidents?").answer().contains("HTTP"));
    assertTrue(chat.ask("Which model does it use?").answer().contains("configured-model"));
    assertTrue(chat.ask("How does it index source?").answer().contains("Embeddings"));
    assertEquals(2, workspace.current().declarations());
  }

  @Test
  void answersFromProfileEvenWithoutOllamaOrAnIndex() {
    var router = new QuestionRouter(() -> "Asha", null, null);
    var chat = new ChatSession(new ProjectChatImpl(null, null, router, guide, null, null));
    for (String q :
        List.of(
            "Whats my name?",
            "What's my name?",
            "WHAT’S MY NAME??",
            "Who am I?",
            "General: tell me my name",
            "DevIntell, what is my name?",
            "Do you remember my name?",
            "what   is my name")) {
      assertEquals("Your name is Asha.", chat.ask(q).answer(), q);
    }
    assertEquals(
        "I only have your display name, Asha.", chat.ask("What is my full name?").answer());
  }

  @Test
  void unsupportedClaimsAndTopicSwitches() {
    var credit = guide.answer("Who built DevIntel?");
    assertTrue(credit.answer().contains("Pranit Rathod"));
    assertEquals("pom.xml", credit.evidence().getFirst().path());
    for (String q :
        List.of(
            "Who funded DevIntel?",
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
