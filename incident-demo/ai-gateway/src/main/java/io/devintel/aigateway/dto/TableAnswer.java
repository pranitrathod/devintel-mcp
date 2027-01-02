package io.devintel.aigateway.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record TableAnswer(String table, String source, Instant readAt,
                          List<Map<String,Object>> rows, boolean hasMore, String message) {}
