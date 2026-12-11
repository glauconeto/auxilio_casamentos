package com.auxiliocasamento.guests.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Resultado da importação de convidados (spec {@code guests.md} §3). */
@Schema(description = "Linhas importadas e linhas puladas com seus motivos")
public record GuestImportResponse(int imported, int skipped, List<String> errors) {}
