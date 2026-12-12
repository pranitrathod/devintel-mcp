package devintel.example;

import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

// Import this test fixture to trace a small order lookup. It is outside the application artifact.
@org.springframework.context.annotation.Profile("source-fixture")
@RestController
class OrderController {
  private final OrderService service;

  OrderController(OrderService service) {
    this.service = service;
  }

  @GetMapping("/orders/{assetId}")
  Map<String, Object> getOrder(@PathVariable long assetId) {
    return service.findOrder(assetId);
  }
}

interface OrderService {
  Map<String, Object> findOrder(long assetId);
}

class DefaultOrderService implements OrderService {
  private final OrderDao dao;

  DefaultOrderService(OrderDao dao) {
    this.dao = dao;
  }

  public Map<String, Object> findOrder(long assetId) {
    if (assetId <= 0) throw new IllegalArgumentException("Positive asset ID required");
    return dao.lookup(assetId);
  }
}

class OrderDao {
  private final JdbcTemplate jdbc;

  OrderDao(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  Map<String, Object> lookup(long assetId) {
    return jdbc.queryForMap(
        """
        SELECT a.asset_name, o.order_id
        FROM inventory.rm_asset_master a
        JOIN inventory.order_details d ON d.detail_id = a.detail_id
        JOIN inventory.order_master o ON o.order_id = d.order_id
        WHERE a.asset_id = ?
        """,
        assetId);
  }
}
