package io.devintel.aigateway;

import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import static io.devintel.aigateway.Correlation.*;

@Repository
class CaseStore {
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private static final String INDEX="devintel:recent";
    // One atomic operation protects both the deduplication key and the bounded index.
    private static final DefaultRedisScript<Long> WRITE=new DefaultRedisScript<>("""
        local old=redis.call('GET',KEYS[1])
        if old then
          if old==ARGV[1] then return 0 else return -1 end
        end
        redis.call('SET',KEYS[1],ARGV[1],'EX',86400)
        redis.call('LPUSH',KEYS[2],KEYS[1])
        redis.call('LTRIM',KEYS[2],0,29)
        return 1
        """,Long.class);
    CaseStore(StringRedisTemplate redis,ObjectMapper mapper){this.redis=redis;this.mapper=mapper;}
    void save(Case value) {
        try {
            var status=redis.execute(WRITE,List.of("devintel:incident:"+value.id(),INDEX),mapper.writeValueAsString(value));
            if(Long.valueOf(-1).equals(status)) throw new ResponseStatusException(HttpStatus.CONFLICT);
        } catch(com.fasterxml.jackson.core.JsonProcessingException ex){throw new IllegalStateException(ex);}
    }
    List<Case> recent(){
        var keys=redis.opsForList().range(INDEX,0,29);
        if(keys==null || keys.isEmpty()) return List.of();
        var result=new ArrayList<Case>();
        for(String json:Objects.requireNonNull(redis.opsForValue().multiGet(keys.stream().distinct().toList()))) {
            if(json!=null) try {result.add(mapper.readValue(json,Case.class));}
            catch(com.fasterxml.jackson.core.JsonProcessingException ex){throw new IllegalStateException(ex);}
        }
        return result;
    }
}
