package com.auxiliocasamento.tasks.infrastructure;

import com.auxiliocasamento.tasks.domain.Task;
import com.auxiliocasamento.tasks.domain.TaskPriority;
import com.auxiliocasamento.tasks.domain.TaskStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Consultas de tarefas (spec {@code tasks.md} §4). */
public interface TaskRepository extends JpaRepository<Task, UUID> {

    Optional<Task> findByEventIdAndId(UUID eventId, UUID id);

    List<Task> findAllByEventId(UUID eventId);

    List<Task> findTop5ByEventIdAndStatusNotInAndDueDateGreaterThanEqualOrderByDueDateAscIdAsc(
            UUID eventId, List<TaskStatus> statuses, LocalDate today);

    @Query(value = """
            select t from Task t
            where t.eventId = :eventId
              and (:status is null or t.status = :status)
              and (:priority is null or t.priority = :priority)
              and (:assigneeId is null or t.assigneeId = :assigneeId)
              and (:overdue is null or (:overdue = true and t.dueDate is not null
                    and t.dueDate < :today and t.status <> com.auxiliocasamento.tasks.domain.TaskStatus.DONE
                    and t.status <> com.auxiliocasamento.tasks.domain.TaskStatus.CANCELLED)
                    or (:overdue = false and (t.dueDate is null or t.dueDate >= :today
                        or t.status = com.auxiliocasamento.tasks.domain.TaskStatus.DONE
                        or t.status = com.auxiliocasamento.tasks.domain.TaskStatus.CANCELLED)))
            """, countQuery = """
            select count(t) from Task t
            where t.eventId = :eventId
              and (:status is null or t.status = :status)
              and (:priority is null or t.priority = :priority)
              and (:assigneeId is null or t.assigneeId = :assigneeId)
              and (:overdue is null or (:overdue = true and t.dueDate is not null
                    and t.dueDate < :today and t.status <> com.auxiliocasamento.tasks.domain.TaskStatus.DONE
                    and t.status <> com.auxiliocasamento.tasks.domain.TaskStatus.CANCELLED)
                    or (:overdue = false and (t.dueDate is null or t.dueDate >= :today
                        or t.status = com.auxiliocasamento.tasks.domain.TaskStatus.DONE
                        or t.status = com.auxiliocasamento.tasks.domain.TaskStatus.CANCELLED)))
            """)
    Page<Task> search(
            @Param("eventId") UUID eventId,
            @Param("status") TaskStatus status,
            @Param("priority") TaskPriority priority,
            @Param("assigneeId") UUID assigneeId,
            @Param("overdue") Boolean overdue,
            @Param("today") LocalDate today,
            Pageable pageable);
}
