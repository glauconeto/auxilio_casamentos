package com.auxiliocasamento.tasks.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** Responsável resumido (spec {@code tasks.md} §3). */
@Schema(description = "Responsável pela tarefa")
public record AssigneeSummary(UUID id, String name, String avatarUrl) {}
