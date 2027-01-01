package devintel;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import devintel.repository.AccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:accounts;MODE=PostgreSQL",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "devintel.password=test",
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

  @Test
  void loginIsRequiredForTheWorkspaceAndApis() throws Exception {
    mvc.perform(get("/"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login.html"));
    mvc.perform(get("/login.html")).andExpect(status().isOk());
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
