package io.devintel.aigateway;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipInputStream;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static io.devintel.aigateway.CodeGraph.*;

@RestController
@RequestMapping("/api/ai/code")
class RepositoryController {
    private final CodeGraph analyzer;
    private final Graph snapshot;
    RepositoryController(CodeGraph analyzer) throws IOException {
        this.analyzer=analyzer;
        var files = new ArrayList<Source>();
        for(var resource:new PathMatchingResourcePatternResolver().getResources("classpath*:snapshot/**/*.java")) {
            String path=resource.getURL().toString().split("snapshot/")[1];
            files.add(new Source(path,resource.getContentAsString(StandardCharsets.UTF_8)));
        }
        files.sort(Comparator.comparing(Source::path));
        snapshot=analyzer.analyze("pranitrathod/devintel-mcp",files);
    }

    @GetMapping Graph snapshot() { return snapshot; }

    @PostMapping synchronized Graph ingest(@RequestParam String repo) {
        if(!repo.matches("[A-Za-z0-9_-]{1,39}/[A-Za-z0-9_-][A-Za-z0-9_.-]{0,99}"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Use owner/repository");
        try {
            var connection=(HttpURLConnection)URI.create("https://codeload.github.com/"+repo+"/zip/HEAD").toURL().openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(10000);
            try {
                if(connection.getResponseCode()!=200) throw new IOException();
                try(var stream=connection.getInputStream()) {
                    byte[] bytes=stream.readNBytes(5000001);
                    if(bytes.length>5000000) throw tooLarge();
                    return analyzer.analyze(repo,read(new ZipInputStream(new ByteArrayInputStream(bytes))));
                }
            } finally {connection.disconnect();}
        } catch(IOException e) {throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"GitHub archive unavailable");}
    }

    List<Source> read(ZipInputStream stream) throws IOException {
        var files=new ArrayList<Source>();
        int remaining=16000000,entries=0;
        for(var entry=stream.getNextEntry();entry!=null;entry=stream.getNextEntry()) {
            if(++entries>4000) throw tooLarge();
            String name=entry.getName();
            byte[] content=stream.readNBytes(Math.min(remaining,1000000)+1);
            remaining-=content.length;
            if(remaining<0 || content.length>1000000) throw tooLarge();
            if(!name.endsWith(".java")||name.contains("/src/test/")) continue;
            if(files.size()>=150 || content.length>150000) throw tooLarge();
            files.add(new Source(name.substring(name.indexOf('/')+1),new String(content,StandardCharsets.UTF_8)));
        }
        return files;
    }
    private ResponseStatusException tooLarge(){return new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);}
}
