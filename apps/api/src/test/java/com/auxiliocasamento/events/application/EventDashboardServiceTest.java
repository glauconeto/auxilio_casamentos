package com.auxiliocasamento.events.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.auxiliocasamento.events.api.BudgetMetricsData;
import com.auxiliocasamento.events.api.BudgetMetricsQuery;
import com.auxiliocasamento.events.api.GuestMetricsData;
import com.auxiliocasamento.events.api.GuestMetricsQuery;
import com.auxiliocasamento.events.api.TaskMetricsData;
import com.auxiliocasamento.events.api.TaskMetricsQuery;
import com.auxiliocasamento.events.api.UpcomingTaskData;
import com.auxiliocasamento.events.api.UpcomingTasksQuery;
import com.auxiliocasamento.events.domain.Event;
import com.auxiliocasamento.events.dto.AlertType;
import com.auxiliocasamento.events.dto.DashboardResponse;
import com.auxiliocasamento.events.infrastructure.EventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

/** Regras do dashboard isoladas (spec events.md §3 e §5, regras 4 e 5). */
class EventDashboardServiceTest {

    private static final UUID USER = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z");

    private EventRepository eventRepository;
    private GuestMetricsQuery guestMetrics;
    private BudgetMetricsQuery budgetMetrics;
    private TaskMetricsQuery taskMetrics;
    private UpcomingTasksQuery upcomingTasks;
    private StringRedisTemplate redis;
    private ValueOperations<String, String> values;
    private EventDashboardService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        eventRepository = mock(EventRepository.class);
        guestMetrics = mock(GuestMetricsQuery.class);
        budgetMetrics = mock(BudgetMetricsQuery.class);
        taskMetrics = mock(TaskMetricsQuery.class);
        upcomingTasks = mock(UpcomingTasksQuery.class);
        redis = mock(StringRedisTemplate.class);
        values = mock(ValueOperations.class);
        lenient().when(redis.opsForValue()).thenReturn(values);
        service = new EventDashboardService(
                eventRepository,
                mock(EventAuthorizationService.class),
                guestMetrics,
                budgetMetrics,
                taskMetrics,
                upcomingTasks,
                redis,
                new ObjectMapper().registerModule(new JavaTimeModule()),
                Clock.fixed(NOW, ZoneOffset.UTC),
                "America/Sao_Paulo",
                60);
    }

    private Event event(UUID id, LocalDate weddingDate) {
        Event event = new Event(USER, "Casamento", null, weddingDate);
        ReflectionTestUtils.setField(event, "id", id);
        return event;
    }

    @Test
    @Tag("events-dashboard.AC-01")
    @Tag("events-dashboard.AV-01")
    @DisplayName("dashboard agrega convidados, budget neutro e tarefas vazias")
    void dashboard() {
        UUID eventId = UUID.randomUUID();
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(event(eventId, LocalDate.of(2026, 12, 14))));
        when(guestMetrics.getMetrics(eventId)).thenReturn(new GuestMetricsData(4, 2, 1, 1));
        when(budgetMetrics.getMetrics(eventId))
                .thenReturn(new BudgetMetricsData(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0));
        when(taskMetrics.getMetrics(eventId)).thenReturn(new TaskMetricsData(0, 0, 0, 0, 0));
        when(upcomingTasks.getUpcoming(eventId, 5)).thenReturn(List.of());

        DashboardResponse response = service.get(eventId, USER);

        assertThat(response.eventId()).isEqualTo(eventId);
        assertThat(response.daysUntilWedding()).isEqualTo(3);
        assertThat(response.guests().total()).isEqualTo(4);
        assertThat(response.guests().confirmed()).isEqualTo(2);
        assertThat(response.guests().pending()).isEqualTo(1);
        assertThat(response.guests().declined()).isEqualTo(1);
        assertThat(response.budget().planned()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(response.upcomingTasks()).isEmpty();
        assertThat(response.alerts()).extracting(alert -> alert.type()).containsExactly(AlertType.RSVP_PENDING);
    }

    @Test
    @Tag("events-dashboard.AC-02")
    @Tag("events-dashboard.AV-03")
    @DisplayName("daysUntilWedding: futuro, hoje, passado e sem data")
    void daysUntilWedding() {
        stubNeutralPorts();
        prepare(null);
        assertThat(service.get(lastEvent.getId(), USER).daysUntilWedding()).isNull();
        prepare(LocalDate.of(2026, 12, 12));
        assertThat(service.get(lastEvent.getId(), USER).daysUntilWedding()).isEqualTo(1);
        prepare(LocalDate.of(2026, 12, 11));
        assertThat(service.get(lastEvent.getId(), USER).daysUntilWedding()).isZero();
        prepare(LocalDate.of(2026, 12, 10));
        assertThat(service.get(lastEvent.getId(), USER).daysUntilWedding()).isEqualTo(-1);
        verify(guestMetrics, times(4)).getMetrics(any());
    }

    private Event lastEvent;

    private void prepare(LocalDate weddingDate) {
        lastEvent = event(UUID.randomUUID(), weddingDate);
        when(eventRepository.findById(lastEvent.getId())).thenReturn(Optional.of(lastEvent));
    }

    private void stubNeutralPorts() {
        when(guestMetrics.getMetrics(any())).thenReturn(new GuestMetricsData(0, 0, 0, 0));
        when(budgetMetrics.getMetrics(any()))
                .thenReturn(new BudgetMetricsData(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0));
        when(taskMetrics.getMetrics(any())).thenReturn(new TaskMetricsData(0, 0, 0, 0, 0));
        when(upcomingTasks.getUpcoming(any(), eq(5))).thenReturn(List.of());
    }

    @Test
    @Tag("events-dashboard.AC-05")
    @Tag("events-dashboard.AV-06")
    @DisplayName("alertas por condição maior que zero e ausência quando não há condição")
    void alerts() {
        UUID overspent = UUID.randomUUID();
        when(eventRepository.findById(overspent)).thenReturn(Optional.of(event(overspent, null)));
        when(guestMetrics.getMetrics(overspent)).thenReturn(new GuestMetricsData(10, 0, 0, 3));
        when(budgetMetrics.getMetrics(overspent))
                .thenReturn(new BudgetMetricsData(
                        BigDecimal.valueOf(100), BigDecimal.valueOf(120), BigDecimal.valueOf(-20), 120));
        when(taskMetrics.getMetrics(overspent)).thenReturn(new TaskMetricsData(5, 0, 0, 5, 2));
        when(upcomingTasks.getUpcoming(overspent, 5))
                .thenReturn(List.of(
                        new UpcomingTaskData(UUID.randomUUID(), "Reservar buffet", LocalDate.of(2026, 12, 20), "Ana")));

        DashboardResponse withAlerts = service.get(overspent, USER);
        assertThat(withAlerts.alerts())
                .extracting(alert -> alert.type())
                .containsExactly(AlertType.BUDGET_EXCEEDED, AlertType.RSVP_PENDING, AlertType.TASK_OVERDUE);
        assertThat(withAlerts.alerts().get(0).message()).contains("20");
        assertThat(withAlerts.alerts().get(1).message()).contains("3");
        assertThat(withAlerts.alerts().get(2).message()).contains("2");
        assertThat(withAlerts.upcomingTasks()).hasSize(1);

        UUID clean = UUID.randomUUID();
        when(eventRepository.findById(clean)).thenReturn(Optional.of(event(clean, null)));
        when(guestMetrics.getMetrics(clean)).thenReturn(new GuestMetricsData(0, 0, 0, 0));
        when(budgetMetrics.getMetrics(clean))
                .thenReturn(
                        new BudgetMetricsData(BigDecimal.valueOf(100), BigDecimal.ZERO, BigDecimal.valueOf(100), 0));
        when(taskMetrics.getMetrics(clean)).thenReturn(new TaskMetricsData(0, 0, 0, 0, 0));
        when(upcomingTasks.getUpcoming(clean, 5)).thenReturn(List.of());

        assertThat(service.get(clean, USER).alerts()).isEmpty();
    }

    @Test
    @Tag("events-dashboard.AC-06")
    @Tag("events-dashboard.AV-07")
    @DisplayName("segunda consulta no mesmo evento usa o cache e não chama as portas")
    void cache() {
        UUID eventId = UUID.randomUUID();
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(event(eventId, null)));
        stubNeutralPorts();
        Map<String, String> store = new HashMap<>();
        when(values.get(anyString())).thenAnswer(invocation -> store.get(invocation.getArgument(0)));
        doAnswer(invocation -> {
                    store.put(invocation.getArgument(0), invocation.getArgument(1));
                    return null;
                })
                .when(values)
                .set(anyString(), anyString(), any(Duration.class));

        service.get(eventId, USER);
        service.get(eventId, USER);

        verify(guestMetrics, times(1)).getMetrics(eventId);
        verify(values).set(eq("dashboard:" + eventId), anyString(), eq(Duration.ofSeconds(60)));
    }
}
