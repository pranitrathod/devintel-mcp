package io.devintel.aigateway.service.impl;

import io.devintel.aigateway.analysis.CodeGraph;
import io.devintel.aigateway.client.GitHubArchiveClient;
import io.devintel.aigateway.dto.CodeGraphDtos.Graph;
import io.devintel.aigateway.dto.CodeGraphDtos.Source;
import io.devintel.aigateway.service.RepositoryService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Semaphore;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;

@Service
public class RepositoryServiceImpl implements RepositoryService {
    private final Semaphore importSlots = new Semaphore(2);
    private final CodeGraph analyzer;
    private final GitHubArchiveClient github;
    private final Graph snapshot;

    public RepositoryServiceImpl(CodeGraph analyzer, GitHubArchiveClient github) throws IOException {
        this.analyzer = analyzer;
        this.github = github;
        this.snapshot = analyzer.analyze("pranitrathod/devintel-mcp", loadSnapshot());
    }

    @Override
    public Graph snapshot() {
        return snapshot;
    }

    @Override
    public Graph ingest(String repository) {
        if (!importSlots.tryAcquire()) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        try {
            return analyzer.analyze(repository, github.fetch(repository));
        } finally {
            importSlots.release();
        }
    }

    private List<Source> loadSnapshot() throws IOException {
        List<Source> files = new ArrayList<>();
        var resolver = new PathMatchingResourcePatternResolver();
        for (var resource : resolver.getResources("classpath*:snapshot/**/*.java")) {
            String path = resource.getURL().toString().split("snapshot/")[1];
            files.add(new Source(path, resource.getContentAsString(StandardCharsets.UTF_8)));
        }
        files.sort(Comparator.comparing(Source::path));
        return files;
    }
}
