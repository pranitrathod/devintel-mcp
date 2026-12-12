package io.devintel.aigateway.service;

import io.devintel.aigateway.dto.IncidentDtos.Event;
import io.devintel.aigateway.dto.IncidentDtos.Investigation;
import java.util.List;

public interface IncidentService {
    Investigation investigate(List<Event> events);
}
