package devintel.dao;

import devintel.dto.response.*;
import devintel.validation.StatementPlan;

public interface AssetDao {
  Catalog discover();

  QueryResult execute(StatementPlan statement);
}
