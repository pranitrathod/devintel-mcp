package io.devintel.aigateway.telemetry.web;

import io.devintel.aigateway.telemetry.model.RequestSample;
import io.devintel.aigateway.telemetry.service.TelemetryService;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class RequestMetricsFilter extends OncePerRequestFilter {
    private static final Map<String, String> ROUTES = Map.of(
        "GET /api/ai/code", "Code index",
        "GET /api/ai/cases", "Incident feed",
        "POST /api/ai/incidents/investigate", "Log analysis",
        "POST /api/ai/cases", "Incident intake",
        "POST /api/ai/code", "Repository import",
        "POST /api/ai/chat", "Runbook search",
        "POST /api/ai/code/explain", "Code explanation"
    );
    private final TelemetryService service;
    private final MeterRegistry registry;

    public RequestMetricsFilter(TelemetryService service, MeterRegistry registry) {
        this.service = service;
        this.registry = registry;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws IOException, ServletException {
        String operation = ROUTES.get(request.getMethod() + " " + request.getRequestURI());
        if (operation == null) {
            chain.doFilter(request, response);
            return;
        }
        long start = System.nanoTime();
        int status = 500;
        try {
            chain.doFilter(request, response);
            status = response.getStatus();
        } finally {
            try {
                service.record(new RequestSample(System.currentTimeMillis(), operation,
                    status, (System.nanoTime() - start) / 1000));
            } catch (DataAccessException ex) {
                registry.counter("telemetry.samples.dropped").increment();
            }
        }
    }
}
