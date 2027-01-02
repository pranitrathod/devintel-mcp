package devintel.service;

import devintel.dto.response.Catalog;
import devintel.dto.response.QueryResult;

public interface SqlService {
  Catalog catalog();

  QueryResult query(String question);

  QueryResult query(String question, Catalog catalog);
}
