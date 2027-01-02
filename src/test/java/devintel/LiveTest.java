package devintel;

import static org.junit.jupiter.api.Assertions.*;

import devintel.config.Target;
import devintel.dao.AssetDao;
import devintel.dao.impl.PostgresDao;
import devintel.entity.Account;
import devintel.exception.Problem;
import devintel.repository.AccountRepository;
import devintel.service.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@org.springframework.security.test.context.support.WithMockUser(username = "live-test")
@EnabledIfSystemProperty(named = "live", matches = "true")
class LiveTest {
  @Autowired SourceService source;
  @Autowired SourceSearch search;
  @Autowired AccountRepository accounts;
  @Autowired SqlService sql;
  @Autowired AssetDao dao;
  @Autowired Target target;

  // Roll back fixture accounts and imported sources after each test.
  private void createWorkspace() {
    accounts.saveAndFlush(new Account("live-test", "disabled"));
  }

  @Test
  @Transactional
  void trace() {
    createWorkspace();
    source.index("src/test/java/devintel/example");
    var answer = search.answer("Trace getOrder to SQL");
    assertTrue(answer.evidence().stream().anyMatch(u -> u.symbol().equals("OrderDao.lookup")));
    assertTrue(answer.interpretation().contains("["));
  }

  @Test
  void asset() throws Exception {
    var data = sql.query("Get me all the details from RM_ASSET_MASTER where asset ID is 100245.");
    assertEquals(1, data.count(), data.toString());
    assertEquals(100245L, data.parameters().get("p0"));
    try (var c = target.connect();
        var s = c.createStatement();
        var rs = s.executeQuery("SELECT * FROM inventory.rm_asset_master WHERE asset_id=100245")) {
      assertTrue(rs.next());
      for (var field : data.rows().getFirst().entrySet())
        assertEquals(rs.getObject(field.getKey()), field.getValue());
    }
  }

  @Test
  void join() {
    var data =
        sql.query(
            "Join rm_asset_master with order_details and order_master for asset_id 100245. Show"
                + " asset_name and order_master.order_id");
    assertEquals(1, data.count(), data.toString());
    assertTrue(data.rows().getFirst().containsValue(123L));
  }

  @Test
  void groups() {
    var result = sql.query("Count assets by status in rm_asset_master");
    assertEquals(2, result.count());
    assertEquals(225L, result.rows().getFirst().get("metric"));
    assertEquals(75L, result.rows().getLast().get("metric"));
  }

  @Test
  void metadataAndRejections() {
    var schema = dao.discover();
    assertEquals(8, schema.tables().size());
    assertEquals(7, schema.links().size());
    for (String request :
        List.of(
            "DROP TABLE rm_asset_master",
            "select 1; select 2",
            "delete from order_master",
            "show missing_column from rm_asset_master",
            "show nonexistent_table",
            "select pg_sleep(10)")) assertThrows(Problem.class, () -> sql.query(request));
  }

  @Test
  void connectionFailure() {
    var local =
        new Target(
            "127.0.0.1",
            1,
            "assets",
            "inventory",
            "asset_reader",
            "secret",
            Set.of("rm_asset_master"));
    var error = assertThrows(Problem.class, () -> new PostgresDao(local).discover());
    assertEquals(503, error.status.value());
    assertFalse(error.getMessage().contains("secret"));
  }

  @Test
  void analytic() {
    var ranked =
        sql.query(
            "Show a CTE using row_number over each status ordered by asset_id on rm_asset_master");
    assertFalse(ranked.preview());
    assertEquals(100, ranked.count());
    assertEquals(1L, ranked.rows().getFirst().get("devintel_rank"));
    var above = sql.query("Show product_master where monthly_price is above average");
    assertEquals(1, above.count());
    assertEquals("Managed database", above.rows().getFirst().get("product_name"));
    var duplicates = sql.query("Find duplicate external_id in rm_tech_instance");
    assertTrue(duplicates.count() > 0);
    assertTrue(duplicates.rows().stream().allMatch(row -> row.get("metric").equals(2L)));
  }

  @Autowired ProjectChat chat;

  @Test
  @Transactional
  void projectConversation() {
    createWorkspace();
    source.index("src/test/java/devintel/example");
    var session = new ChatSession(chat);
    var answer =
        session.ask("Explain OrderDao.lookup and show rm_asset_master where asset_id = 100245");
    assertTrue(answer.warnings().isEmpty(), answer.warnings().toString());
    assertTrue(answer.evidence().stream().anyMatch(u -> u.symbol().equals("OrderDao.lookup")));
    assertEquals("node-245", answer.data().rows().getFirst().get("asset_name"));
    assertTrue(answer.answer().contains("Source evidence"));
    assertEquals(100, session.ask("Give me data of this table").data().count());
    assertThrows(Problem.class, () -> new ChatSession(chat).ask("Give me data of this table"));
    source.index("src/test/java/devintel/example");
    assertThrows(Problem.class, () -> session.ask("Give me data of this table"));
  }
}
