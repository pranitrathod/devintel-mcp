package devintel;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import devintel.entity.Account;
import devintel.entity.SourceUnit;
import devintel.repository.AccountRepository;
import devintel.repository.SourceRepository;
import devintel.service.impl.SourceIndexWriter;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:accounts;MODE=PostgreSQL",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "devintel.reader-password=test",
      "devintel.registration-code=local-test-code",
      "devintel.embeddings=false",
      "devintel.source-root=.",
      "MONITOR_ENDPOINTS="
    })
@AutoConfigureMockMvc
class AccountIntegrationTest {
  private static final String PASSWORD = "only-for-local-tests";
  private static final String EXAMPLE = "src/test/java/devintel/example";
  @Autowired MockMvc mvc;
  @Autowired AccountRepository accounts;
  @Autowired SourceIndexWriter writer;
  @Autowired SourceRepository sources;
  @Autowired JdbcTemplate database;

  @Test
  void failedInsertRollsBackTheDeletionOfThePreviousProject() {
    String owner = "rollback";
    accounts.saveAndFlush(new Account(owner, "disabled"));
    writer.replace(owner, List.of(unit("Original")));
    long revision = sources.revision(owner);
    database.execute(
        "ALTER TABLE source_unit ADD CONSTRAINT reject_bad_source CHECK (symbol <> 'BadSource')");
    try {
      assertThrows(
          DataIntegrityViolationException.class,
          () -> writer.replace(owner, List.of(unit("NewSource"), unit("BadSource"))));
    } finally {
      database.execute("ALTER TABLE source_unit DROP CONSTRAINT reject_bad_source");
    }
    assertEquals(revision, sources.revision(owner));
    assertEquals(List.of("Original"), symbols(owner));
  }

  @Test
  void savedRowsCannotBeReassignedToAnotherAccount() {
    accounts.saveAndFlush(new Account("first-owner", "disabled"));
    accounts.saveAndFlush(new Account("second-owner", "disabled"));
    writer.replace("first-owner", List.of(unit("PrivateFile")));
    var existing = sources.findByOwnerOrderById("first-owner");

    assertThrows(devintel.exception.Problem.class, () -> writer.replace("second-owner", existing));
    assertEquals(List.of("PrivateFile"), symbols("first-owner"));
    assertTrue(symbols("second-owner").isEmpty());
  }

  @Test
  void concurrentFirstImportsLeaveOneCompleteIndex() throws Exception {
    String owner = "concurrent";
    accounts.saveAndFlush(new Account(owner, "disabled"));
    var start = new CountDownLatch(1);
    try (var workers = Executors.newFixedThreadPool(2)) {
      var first =
          workers.submit(
              () -> {
                start.await();
                writer.replace(owner, List.of(unit("Orders"), unit("Items")));
                return true;
              });
      var second =
          workers.submit(
              () -> {
                start.await();
                writer.replace(owner, List.of(unit("Users"), unit("Roles")));
                return true;
              });
      start.countDown();
      first.get(10, TimeUnit.SECONDS);
      second.get(10, TimeUnit.SECONDS);
    }
    var actual = symbols(owner);
    assertTrue(
        actual.equals(List.of("Orders", "Items")) || actual.equals(List.of("Users", "Roles")),
        actual.toString());
  }

  private SourceUnit unit(String name) {
    return new SourceUnit(name, name + ".java", 1, 1, "class " + name + " {}", "class", "");
  }

  private List<String> symbols(String owner) {
    return sources.findByOwnerOrderById(owner).stream().map(unit -> unit.symbol).toList();
  }

  @Test
  void loginIsRequiredForTheWorkspaceAndApis() throws Exception {
    mvc.perform(get("/"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login.html"));
    mvc.perform(get("/login.html")).andExpect(status().isOk());
    mvc.perform(get("/devintel.svg"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith("image/svg+xml"));
    for (String url : new String[] {"/api/chat", "/api/incidents", "/api/schema"}) {
      mvc.perform(get(url)).andExpect(status().isUnauthorized());
    }
    mvc.perform(post("/api/source/import").with(csrf())).andExpect(status().isUnauthorized());
    mvc.perform(post("/auth/register")).andExpect(status().isForbidden());
  }

  @Test
  void signupRequiresACodeAndCannotReplaceAnExistingPassword() throws Exception {
    register("priya", "incorrect", 403);
    assertTrue(accounts.findByUsername("priya").isEmpty());
    register("priya", "local-test-code", 201);
    register("PRIYA", "local-test-code", 409);
    assertNotEquals(PASSWORD, accounts.findByUsername("priya").orElseThrow().passwordHash());
    mvc.perform(
            post("/auth/login").with(csrf()).param("username", "priya").param("password", "wrong"))
        .andExpect(status().isUnauthorized());
    var session = login("PRIYA");
    mvc.perform(delete("/api/chat").session(session)).andExpect(status().isForbidden());
    mvc.perform(delete("/api/chat").session(session).with(csrf())).andExpect(status().isOk());
    mvc.perform(get("/api/chat").session(session))
        .andExpect(jsonPath("$.displayName").value("priya"));
    mvc.perform(post("/auth/logout").session(session).with(csrf()))
        .andExpect(status().isNoContent());
    assertTrue(session.isInvalid());
  }

  @Test
  void switchingAccountsCannotReadOrReplaceAnotherIndex() throws Exception {
    register("alice", "local-test-code", 201);
    register("bruno", "local-test-code", 201);
    var alice = login("alice");
    var bruno = login("bruno");
    importProject(alice, EXAMPLE);
    mvc.perform(get("/api/chat").session(alice))
        .andExpect(jsonPath("$.files[0]").value("OrderController.java"));
    mvc.perform(get("/api/chat").session(bruno)).andExpect(jsonPath("$.declarations").value(0));
    readExample(bruno, 422);
    importProject(bruno, "src/main/java/devintel/entity");
    readExample(bruno, 422);
    readExample(alice, 200);
    mvc.perform(
            post("/api/source/search")
                .session(alice)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"OrderDao.lookup\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].symbol").value("OrderDao.lookup"))
        .andExpect(jsonPath("$[0].owner").doesNotHaveJsonPath())
        .andExpect(jsonPath("$[0].embedding").doesNotHaveJsonPath());
    mvc.perform(get("/api/chat").session(bruno)).andExpect(jsonPath("$.files.length()").value(2));
    mvc.perform(get("/api/chat").session(alice)).andExpect(jsonPath("$.files.length()").value(1));
  }

  private void register(String user, String code, int expected) throws Exception {
    String body =
        """
        {"username":"%s","password":"%s","code":"%s"}
        """
            .formatted(user, PASSWORD, code);
    mvc.perform(
            post("/auth/register")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().is(expected));
  }

  private MockHttpSession login(String user) throws Exception {
    var result =
        mvc.perform(
                post("/auth/login")
                    .with(csrf())
                    .param("username", user)
                    .param("password", PASSWORD))
            .andExpect(status().isNoContent())
            .andReturn();
    return (MockHttpSession) result.getRequest().getSession(false);
  }

  private void importProject(MockHttpSession session, String directory) throws Exception {
    mvc.perform(
            post("/api/source/import")
                .session(session)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"path\":\"" + directory + "\"}"))
        .andExpect(status().isOk());
  }

  private void readExample(MockHttpSession session, int expected) throws Exception {
    mvc.perform(
            post("/api/source/file")
                .session(session)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"path\":\"OrderController.java\"}"))
        .andExpect(status().is(expected));
  }
}
