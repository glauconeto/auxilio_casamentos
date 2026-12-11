package com.auxiliocasamento.guests.application;

import com.auxiliocasamento.guests.domain.Guest;
import com.auxiliocasamento.guests.domain.GuestGroup;
import com.auxiliocasamento.guests.dto.GuestImportResponse;
import com.auxiliocasamento.guests.infrastructure.GuestGroupRepository;
import com.auxiliocasamento.guests.infrastructure.GuestRepository;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Importação tolerante a linhas inválidas (spec {@code guests.md} §1 e §5, regra 6). */
@Service
public class GuestImportService {

    private final GuestRepository guestRepository;
    private final GuestGroupRepository groupRepository;
    private final GuestEventAccess access;

    public GuestImportService(
            GuestRepository guestRepository, GuestGroupRepository groupRepository, GuestEventAccess access) {
        this.guestRepository = guestRepository;
        this.groupRepository = groupRepository;
        this.access = access;
    }

    @Transactional
    public GuestImportResponse importCsv(UUID eventId, UUID userId, InputStream input) {
        access.requireMember(eventId, userId);
        String content;
        try {
            content = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Falha ao ler o arquivo CSV", e);
        }

        List<List<String>> rows = parse(content);
        if (rows.isEmpty()
                || cell(rows.get(0), 0).isEmpty()
                || !"name".equalsIgnoreCase(cell(rows.get(0), 0).strip())) {
            return new GuestImportResponse(0, 0, List.of("CSV deve ter a coluna name no cabeçalho"));
        }

        List<Guest> valid = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (int i = 1; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            String reason = validate(eventId, row);
            if (reason != null) {
                errors.add("linha " + (i + 1) + ": " + reason);
                continue;
            }
            String groupName = blankToNull(cell(row, 3));
            Optional<GuestGroup> group = groupName == null
                    ? Optional.empty()
                    : groupRepository.findByEventIdAndNameIgnoreCase(eventId, groupName);
            String companions = blankToNull(cell(row, 4));
            valid.add(new Guest(
                    eventId,
                    group.map(GuestGroup::getId).orElse(null),
                    cell(row, 0).strip(),
                    blankToNull(cell(row, 1)),
                    blankToNull(cell(row, 2)),
                    companions == null ? 0 : Integer.parseInt(companions.strip()),
                    blankToNull(cell(row, 5)),
                    null));
        }
        guestRepository.saveAll(valid);
        return new GuestImportResponse(valid.size(), errors.size(), errors);
    }

    private String validate(UUID eventId, List<String> row) {
        if (blank(cell(row, 0))) {
            return "nome em branco";
        }
        String email = blankToNull(cell(row, 1));
        if (email != null && !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            return "e-mail inválido";
        }
        String companions = blankToNull(cell(row, 4));
        if (companions != null) {
            int value;
            try {
                value = Integer.parseInt(companions.strip());
            } catch (NumberFormatException e) {
                return "companions_allowed deve ser inteiro";
            }
            if (value < 0 || value > 10) {
                return "companions_allowed fora de 0..10";
            }
        }
        String groupName = blankToNull(cell(row, 3));
        if (groupName != null
                && groupRepository
                        .findByEventIdAndNameIgnoreCase(eventId, groupName)
                        .isEmpty()) {
            return "grupo inexistente";
        }
        return null;
    }

    /** Parser CSV simples: vírgulas dentro de aspas e aspas duplicadas escapadas. */
    private static List<List<String>> parse(String content) {
        List<List<String>> rows = new ArrayList<>();
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < content.length(); i++) {
            char c = content.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < content.length() && content.charAt(i + 1) == '"') {
                    field.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (c == ',' && !quoted) {
                fields.add(field.toString());
                field.setLength(0);
            } else if ((c == '\n' || c == '\r') && !quoted) {
                if (c == '\r' && i + 1 < content.length() && content.charAt(i + 1) == '\n') {
                    i++;
                }
                fields.add(field.toString());
                rows.add(fields);
                fields = new ArrayList<>();
                field.setLength(0);
            } else {
                field.append(c);
            }
        }
        if (!field.isEmpty() || !fields.isEmpty()) {
            fields.add(field.toString());
            rows.add(fields);
        }
        return rows;
    }

    private static String cell(List<String> row, int index) {
        return index < row.size() ? row.get(index) : "";
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String blankToNull(String value) {
        return blank(value) ? null : value.strip();
    }
}
