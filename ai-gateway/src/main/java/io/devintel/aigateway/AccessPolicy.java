package io.devintel.aigateway;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
class AccessPolicy extends OncePerRequestFilter {
    private final String token;
    final boolean demo;
    AccessPolicy(@Value("${devintel.token:}") String token,@Value("${devintel.demo:false}") boolean demo){
        this.token=token; this.demo=demo;
    }
    @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
        throws IOException,ServletException {
        res.setHeader("X-Content-Type-Options","nosniff");
        res.setHeader("X-Frame-Options","DENY");
        res.setHeader("Referrer-Policy","no-referrer");
        res.setHeader("Content-Security-Policy","default-src 'self'; style-src 'self' 'unsafe-inline'; object-src 'none'; frame-ancestors 'none'; base-uri 'self'");
        String path=req.getRequestURI();
        boolean read=req.getMethod().equals("GET") || req.getMethod().equals("HEAD");
        if(demo && (!read || !(path.matches("/(|index.html|[a-zA-Z0-9.-]+\\.(js|css)|actuator/health|api/ai/(code|cases))")))){
            res.sendError(403);return;
        }
        if(!read && !path.equals("/api/ai/incidents/investigate") && !path.equals("/api/ai/chat")){
            if(token.length()<24 || !MessageDigest.isEqual(("Bearer "+token).getBytes(StandardCharsets.UTF_8),
                    String.valueOf(req.getHeader("Authorization")).getBytes(StandardCharsets.UTF_8))){
                res.sendError(403);return;
            }
        }
        chain.doFilter(req,res);
    }
}
