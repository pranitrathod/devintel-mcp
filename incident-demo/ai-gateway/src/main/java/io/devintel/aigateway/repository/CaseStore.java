package io.devintel.aigateway.repository;

import io.devintel.aigateway.dto.CaseDtos.Case;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

@Repository
public class CaseStore implements CaseRepository {
    private static final String RECENT_CASES_KEY = "devintel:recent";
    private static final String CASE_KEY_PREFIX = "devintel:incident:";

    // Store the case and recent index atomically. Identical payloads are safe replays.
    private static final DefaultRedisScript<Long> SAVE_CASE = new DefaultRedisScript<>("""
        local old=redis.call('GET',KEYS[1])
        if old then
          if old==ARGV[1] then return 0 else return -1 end
        end
        redis.call('SET',KEYS[1],ARGV[1],'EX',86400)
        redis.call('LPUSH',KEYS[2],KEYS[1])
        redis.call('LTRIM',KEYS[2],0,29)
        return 1
        """, Long.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;

    public CaseStore(StringRedisTemplate redis, ObjectMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    @Override
    public void save(Case incident) {
        try {
            Long result = redis.execute(SAVE_CASE,
                List.of(CASE_KEY_PREFIX + incident.id(), RECENT_CASES_KEY),
                mapper.writeValueAsString(incident));
            if (Long.valueOf(-1).equals(result)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT);
            }
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize case", exception);
        }
    }

    @Override
    public List<Case> recent() {
        List<String> keys = redis.opsForList().range(RECENT_CASES_KEY, 0, 29);
        if (keys == null || keys.isEmpty()) {
            return List.of();
        }
        List<Case> cases = new ArrayList<>();
        List<String> values = Objects.requireNonNull(
            redis.opsForValue().multiGet(keys.stream().distinct().toList()));
        for (String json : values) {
            if (json == null) {
                continue; // A case may expire before its index entry is evicted.
            }
            try {
                cases.add(mapper.readValue(json, Case.class));
            } catch (JsonProcessingException exception) {
                throw new IllegalStateException("Unable to deserialize case", exception);
            }
        }
        return cases;
    }
}
