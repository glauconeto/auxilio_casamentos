package com.auxiliocasamento.events.dto;

import java.util.UUID;

/** Local do evento (spec {@code events.md} §3); ainda sem rotas que os criem. */
public record EventLocationResponse(UUID id, String type, String name, String address, String mapsUrl) {
}
