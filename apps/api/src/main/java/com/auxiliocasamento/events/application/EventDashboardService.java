package com.auxiliocasamento.events.application;

import com.auxiliocasamento.events.api.BudgetMetricsQuery;
import com.auxiliocasamento.events.api.GuestMetricsQuery;
import com.auxiliocasamento.events.api.TaskMetricsQuery;
import com.auxiliocasamento.events.api.UpcomingTasksQuery;
import com.auxiliocasamento.events.domain.Event;
import com.auxiliocasamento.events.dto.Alert;
import com.auxiliocasamento.events.dto.AlertType;
import com.auxiliocasamento.events.dto.BudgetMetrics;
import com.auxiliocasamento.events.dto.DashboardResponse;
import com.auxiliocasamento.events.dto.GuestMetrics;
import com.auxiliocasamento.events.dto.UpcomingTask;
import com.auxiliocasamento.events.infrastructure.EventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Dashboard do evento (spec {@code events.md} §3, §4 e §5, regras 4 e 5). */
@Service
public class EventDashboardService {

    private static final Logger log = LoggerFactory.getLogger(EventDashboardService.class);
    private static final String CACHE_PREFIX = "dashboard:";

    private final EventRepository eventRepository;
    private final EventAuthorizationService authorization;
    private final GuestMetricsQuery guestMetricsQuery;
    private final BudgetMetricsQuery budgetMetricsQuery;
    private final TaskMetricsQuery taskMetricsQuery;
    private final UpcomingTasksQuery upcomingTasksQuery;
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final ZoneId zone;
    private final Duration cacheTtl;

    public EventDashboardService(
            EventRepository eventRepository,
            EventAuthorizationService authorization,
            GuestMetricsQuery guestMetricsQuery,
            BudgetMetricsQuery budgetMetricsQuery,
            TaskMetricsQuery taskMetricsQuery,
            UpcomingTasksQuery upcomingTasksQuery,
            StringRedisTemplate redis,
            ObjectMapper objectMapper,
            Clock clock,
            @Value("${app.events.time-zone:America/Sao_Paulo}") String timeZone,
            @Value("${app.dashboard.cache-ttl-seconds:60}") long cacheTtlSeconds) {
        this.eventRepository = eventRepository;
        this.authorization = authorization;
        this.guestMetricsQuery = guestMetricsQuery;
        this.budgetMetricsQuery = budgetMetricsQuery;
        this.taskMetricsQuery = taskMetricsQuery;
        this.upcomingTasksQuery = upcomingTasksQuery;
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.zone = ZoneId.of(timeZone);
        this.cacheTtl = Duration.ofSeconds(cacheTtlSeconds);
    }

    @Transactional(readOnly = true)
    public DashboardResponse get(UUID eventId, UUID userId) {
        authorization.requireMember(eventId, userId);
        String key = CACHE_PREFIX + eventId;
        String cached = redis.opsForValue().get(key);
        if (cached != null) {
            try {
                return objectMapper.readValue(cached, DashboardResponse.class);
            } catch (JsonProcessingException e) {
                log.warn("Cache de dashboard inválido para o evento {}; recalculando", eventId);
                redis.delete(key);
            }
        }

        Event event = eventRepository.findById(eventId).orElseThrow(EventNotFoundException::new);
        DashboardResponse response = build(event);
        try {
            redis.opsForValue().set(key, objectMapper.writeValueAsString(response), cacheTtl);
        } catch (JsonProcessingException e) {
            log.warn("Não foi possível cachear o dashboard do evento {}", eventId);
        }
        return response;
    }

    private DashboardResponse build(Event event) {
        UUID eventId = event.getId();
        var guests = guestMetricsQuery.getMetrics(eventId);
        var budget = budgetMetricsQuery.getMetrics(eventId);
        var tasks = taskMetricsQuery.getMetrics(eventId);
        var upcoming = upcomingTasksQuery.getUpcoming(eventId, 5);

        List<Alert> alerts = new ArrayList<>();
        if (budget.spent().compareTo(budget.planned()) > 0) {
            alerts.add(new Alert(
                    AlertType.BUDGET_EXCEEDED,
                    "Orçamento excedido em "
                            + budget.spent().subtract(budget.planned()).toPlainString()));
        }
        if (guests.pending() > 0) {
            alerts.add(new Alert(AlertType.RSVP_PENDING, "Convites pendentes: " + guests.pending()));
        }
        if (tasks.overdue() > 0) {
            alerts.add(new Alert(AlertType.TASK_OVERDUE, "Tarefas atrasadas: " + tasks.overdue()));
        }

        return new DashboardResponse(
                eventId,
                event.getWeddingDate(),
                daysUntil(event.getWeddingDate()),
                new GuestMetrics(guests.total(), guests.confirmed(), guests.pending(), guests.declined()),
                new BudgetMetrics(budget.planned(), budget.spent(), budget.remaining(), budget.percentUsed()),
                upcoming.stream()
                        .map(task -> new UpcomingTask(task.id(), task.title(), task.dueDate(), task.assignee()))
                        .toList(),
                alerts);
    }

    /** Dias entre hoje, no fuso configurado, e a data; {@code null} sem data (regra 5). */
    private Integer daysUntil(LocalDate weddingDate) {
        if (weddingDate == null) {
            return null;
        }
        return Math.toIntExact(ChronoUnit.DAYS.between(LocalDate.now(clock.withZone(zone)), weddingDate));
    }
}
