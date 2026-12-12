package devintel.config;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

// Keep the single-user workspace accessible only through its local host names.
@Component
public class LocalAccess extends OncePerRequestFilter {
  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String host = request.getServerName();
    String origin = request.getHeader("Origin");
    if (!Set.of("127.0.0.1", "localhost").contains(host)
        || (origin != null && !origin.equals("http://" + host + ":" + request.getServerPort()))) {
      response.sendError(403);
      return;
    }
    response.setHeader(
        "Content-Security-Policy", "default-src 'self'; frame-ancestors 'none'; base-uri 'none'");
    response.setHeader("Cache-Control", "no-store");
    chain.doFilter(request, response);
  }
}
