package devintel.dto.response;

import java.util.List;

public record Answer(String interpretation, List<SourceExcerpt> evidence) {}
