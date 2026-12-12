package devintel.service;

import devintel.dto.response.QueryResult;

public interface SqlService {
  QueryResult query(String question);
}
