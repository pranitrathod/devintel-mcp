package io.devintel.aigateway.config;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class AccessPolicy extends OncePerRequestFilter {
    private final String token;
    private final boolean demo;
    public AccessPolicy(@Value("${devintel.token:}") String token,@Value("${devintel.demo:false}") boolean demo){
        this.token=token; this.demo=demo;
    }
    public boolean isDemo() {
        return demo;
    }

    public boolean authorized(String header) {
        return token.length() >= 24 && MessageDigest.isEqual(
            ("Bearer " + token).getBytes(StandardCharsets.UTF_8), header.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
        throws IOException,ServletException {
        res.setHeader("X-Content-Type-Options","nosniff");
        res.setHeader("X-Frame-Options","DENY");
        res.setHeader("Referrer-Policy","no-referrer");
        res.setHeader("Content-Security-Policy","default-src 'self'; style-src 'self' 'unsafe-inline'; object-src 'none'; frame-ancestors 'none'; base-uri 'self'");
        String path=req.getRequestURI();
        boolean read=req.getMethod().equals("GET") || req.getMethod().equals("HEAD");
        boolean analysis = (path.equals("/api/ai/incidents/investigate") || path.equals("/api/ai/tables/ask")) && requestIsJsonPost(req);
        if (demo && analysis) {
            if (req.getContentLengthLong() < 0 || req.getContentLengthLong() > 32768) {
                reject(res, 413, "PAYLOAD_TOO_LARGE", "The request exceeds the allowed size.");
                return;
            }
            res.setHeader("Cache-Control","no-store");
        }
        if(demo && !analysis && (!read || !(path.equals("/devintel.svg") || path.matches("/(|index.html|[a-zA-Z0-9.-]+\\.(js|css)|actuator/health|api/ai/(code|cases|telemetry/live))")))){
            reject(res, 403, "FORBIDDEN", "This operation is not permitted.");return;
        }
        if(!read && !analysis && !path.equals("/api/ai/incidents/investigate") && !path.equals("/api/ai/chat")){
            if(!authorized(String.valueOf(req.getHeader("Authorization")))) {
                reject(res, 403, "FORBIDDEN", "This operation is not permitted.");return;
            }
        }
        chain.doFilter(req,res);
    }

    // Servlet filters execute before controller advice; write the same safe error contract.
    private void reject(HttpServletResponse response, int status, String code, String detail) throws IOException {
        String requestId = java.util.UUID.randomUUID().toString();
        response.setStatus(status);
        response.setContentType("application/problem+json");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("X-Request-Id", requestId);
        response.setHeader("Cache-Control", "no-store");
        // All strings are fixed server literals, not request data.
        response.getWriter().write("{\"type\":\"about:blank\",\"status\":" + status
            + ",\"code\":\"" + code + "\",\"detail\":\"" + detail
            + "\",\"requestId\":\"" + requestId + "\"}");
    }

    private boolean requestIsJsonPost(HttpServletRequest request) {
        return "POST".equals(request.getMethod()) && request.getContentType() != null &&
            "application/json".equalsIgnoreCase(request.getContentType().split(";")[0].trim()) &&
            !"cross-site".equals(request.getHeader("Sec-Fetch-Site"));
    }
}
