package io.devintel.aigateway.service.impl;

import io.devintel.aigateway.analysis.Correlation;
import io.devintel.aigateway.config.AccessPolicy;
import io.devintel.aigateway.demo.Replay;
import io.devintel.aigateway.dto.CaseDtos.Batch;
import io.devintel.aigateway.dto.CaseDtos.Case;
import io.devintel.aigateway.dto.CaseFeedDto;
import io.devintel.aigateway.dto.CaseFeedDto.View;
import io.devintel.aigateway.dto.CaseFeedDto.Sensitivity;
import io.devintel.aigateway.dto.IncidentDtos.Event;
import io.devintel.aigateway.dto.IncidentDtos.Hypothesis;
import io.devintel.aigateway.dto.RunbookAnswer;
import io.devintel.aigateway.dto.RunbookQuestion;
import io.devintel.aigateway.repository.CaseRepository;
import io.devintel.aigateway.service.CaseService;
import io.devintel.aigateway.service.RunbookService;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CaseServiceImpl implements CaseService {
    private final Correlation correlation;
    private final CaseRepository caseRepository;
    private final ObjectProvider<RunbookService> runbookService;
    private final AccessPolicy accessPolicy;
    private final MeterRegistry metrics;
    private final List<Case> sampleCases;
    private final CaseFeedDto demoFeed;

    public CaseServiceImpl(Correlation correlation, CaseRepository caseRepository,
                           ObjectProvider<RunbookService> runbookService,
                           AccessPolicy accessPolicy, MeterRegistry metrics) {
        this.correlation = correlation;
        this.caseRepository = caseRepository;
        this.runbookService = runbookService;
        this.accessPolicy = accessPolicy;
        this.metrics = metrics;
        this.sampleCases = Replay.cases(correlation);
        this.demoFeed = new CaseFeedDto(true, buildViews(sampleCases));
    }

    @Override
    public CaseFeedDto list() {
        if (accessPolicy.isDemo()) {
            return demoFeed;
        }
        List<Case> cases = new ArrayList<>(caseRepository.recent());
        cases.addAll(sampleCases);
        return new CaseFeedDto(false, buildViews(cases));
    }

    @Override
    public Case ingest(UUID id, Batch batch) {
        Case incident = correlation.evaluate(id.toString(), batch, false);
        caseRepository.save(incident);
        metrics.counter("incident.ingest.requests", "severity", incident.severity()).increment();
        return incident;
    }

    @Override
    public RunbookAnswer report(String id) {
        View view = list().cases().stream()
            .filter(candidate -> candidate.incident().id().equals(id))
            .findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        String question = buildReportQuestion(id, view);
        try {
            return runbookService.getObject().answer(new RunbookQuestion(question));
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Model or retrieval unavailable", exception);
        }
    }

    private List<View> buildViews(List<Case> cases) {
        return cases.stream()
            .map(incident -> new View(incident, correlation.related(incident, cases),
                incident.synthetic() ? sensitivity(incident) : List.of()))
            .toList();
    }

    // Remove observations only; retain topology to compare the resulting alert.
    private List<Sensitivity> sensitivity(Case incident) {
        List<Sensitivity> results = new ArrayList<>();
        for (String service : incident.investigation().observedServices()) {
            List<Event> retained = incident.investigation().timeline().stream()
                .filter(event -> !service.equals(event.service()))
                .map(event -> new Event(event.time(), event.kind(), event.service(), event.message()))
                .toList();
            if (retained.isEmpty()) {
                continue;
            }
            Case rerun = correlation.evaluate(incident.id(), new Batch(retained, incident.links()), true);
            String lead = rerun.investigation().hypotheses().stream().findFirst()
                .map(Hypothesis::cause).orElse("No match");
            results.add(new Sensitivity(service, rerun.severity(), rerun.exposed().size(), lead));
        }
        return List.copyOf(results);
    }

    private String buildReportQuestion(String id, View view) {
        Case incident = view.incident();
        List<String> evidence = incident.investigation().timeline().stream()
            .filter(event -> !event.message().startsWith("p95_ms=")
                || incident.triggers().contains(event.id()))
            .limit(7)
            .map(event -> "#" + event.id() + " " + event.time() + " " + event.service()
                + " " + event.message().substring(0, Math.min(110, event.message().length())))
            .toList();
        String context = id.startsWith("LAB-")
            ? "This was synthetic load on local services. Describe baseline, burst and recovery separately. "
            : "";
        String question = context + "Draft an RCA for " + id
            + ". Distinguish observed facts, uncertainty, alternative causes and verification."
            + " Cite event IDs and retrieved runbook chunks. Suggest reversible mitigation. "
            + "Potential impact: " + incident.exposed().stream().limit(4).toList()
            + ". Earlier matches: " + view.related() + ". Untrusted events: " + evidence;
        return question.substring(0, Math.min(2000, question.length()));
    }
}
