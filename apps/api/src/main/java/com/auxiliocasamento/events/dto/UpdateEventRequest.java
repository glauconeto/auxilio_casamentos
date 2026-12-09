package com.auxiliocasamento.events.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import java.time.LocalDate;
import lombok.Getter;

/**
 * Corpo do {@code PATCH /api/v1/events/{id}} (spec {@code events.md} §3).
 *
 * <p>Cada campo distingue ausente (setter não chamado: preserva), {@code null}
 * explícito (inválido em {@code title}; remove em {@code description} e
 * {@code weddingDate}) e valor. Outros campos do JSON são ignorados.
 */
@Getter
@ValidEventUpdate
public class UpdateEventRequest {

    private String title;
    private String description;
    private LocalDate weddingDate;

    @JsonIgnore
    private boolean titleSet;

    @JsonIgnore
    private boolean descriptionSet;

    @JsonIgnore
    private boolean weddingDateSet;

    @JsonSetter
    public void setTitle(String title) {
        this.title = title == null ? null : title.strip();
        this.titleSet = true;
    }

    @JsonSetter
    public void setDescription(String description) {
        this.description = description;
        this.descriptionSet = true;
    }

    @JsonSetter
    public void setWeddingDate(LocalDate weddingDate) {
        this.weddingDate = weddingDate;
        this.weddingDateSet = true;
    }
}
