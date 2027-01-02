package devintel.service;

import devintel.dto.response.ImportResult;
import java.io.InputStream;

public interface SourceService {
  ImportResult index(String path);

  ImportResult indexZip(InputStream input);
}
