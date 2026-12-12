package io.devintel.aigateway;

import io.devintel.aigateway.analysis.Correlation;
import io.devintel.aigateway.analysis.IncidentAnalyzer;
import io.devintel.aigateway.demo.Replay;
import io.devintel.aigateway.dto.CaseDtos;
import io.devintel.aigateway.dto.IncidentDtos;
import io.devintel.aigateway.repository.CaseStore;


import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.server.ResponseStatusException;
import com.fasterxml.jackson.databind.ObjectMapper;

@EnabledIfEnvironmentVariable(named="TEST_REDIS_PORT",matches="[0-9]+")
class RedisIntegrationTest {
    @Test void racingRetriesPersistOnceAndRejectConflicts() throws Exception {
        var factory=new LettuceConnectionFactory("127.0.0.1",Integer.parseInt(System.getenv("TEST_REDIS_PORT")));
        factory.afterPropertiesSet();
        try(var pool=Executors.newFixedThreadPool(6)){
            var store=new CaseStore(new StringRedisTemplate(factory),new ObjectMapper().findAndRegisterModules());
            var engine=new Correlation(new IncidentAnalyzer());
            var c=Replay.cases(engine).getFirst();
            var id=UUID.randomUUID().toString();
            var incident=engine.evaluate(id,new CaseDtos.Batch(c.investigation().timeline().stream()
                .map(e->new IncidentDtos.Event(e.time(),e.kind(),e.service(),e.message())).toList(),c.links()),false);
            var retries=java.util.stream.IntStream.range(0,12).mapToObj(i->pool.submit(()->store.save(incident))).toList();
            for(var retry:retries)retry.get(10,TimeUnit.SECONDS);
            assertEquals(1,store.recent().stream().filter(v->v.id().equals(id)).count());
            var changed=new CaseDtos.Case(id,true,c.investigation(),c.links(),c.latency(),c.exposed(),c.triggers(),c.severity());
            assertEquals(409,assertThrows(ResponseStatusException.class,()->store.save(changed)).getStatusCode().value());
        } finally {factory.destroy();}
    }
}
