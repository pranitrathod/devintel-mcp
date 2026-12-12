package devintel.dto.response;

import devintel.entity.SourceUnit;
import java.util.List;

public record Answer(String interpretation, List<SourceUnit> evidence) {}
