package com.auxiliocasamento.guests.application;

import com.auxiliocasamento.guests.domain.Guest;
import com.auxiliocasamento.guests.domain.GuestGroup;
import com.auxiliocasamento.guests.dto.GuestImportResponse;
import com.auxiliocasamento.guests.infrastructure.GuestGroupRepository;
import com.auxiliocasamento.guests.infrastructure.GuestRepository;
import com.auxiliocasamento.shared.web.NullCharacters;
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

    /** Limites do {@code CreateGuestRequest} (guests.md §3), que também são os das colunas. */
    static final int MAX_NAME_LENGTH = 255;

    static final int MAX_EMAIL_LENGTH = 255;
    static final int MAX_PHONE_LENGTH = 30;
    static final int MAX_DIETARY_LENGTH = 500;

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
            String reason = validate(row);
            UUID groupId = null;
            String groupName = blankToNull(cell(row, 3));
            if (reason == null && groupName != null) {
                List<GuestGroup> sameName = groupRepository.findAllByEventIdAndNameIgnoreCase(eventId, groupName);
                Optional<GuestGroup> group = pickGroup(sameName, groupName);
                if (group.isPresent()) {
                    groupId = group.get().getId();
                } else {
                    reason = sameName.isEmpty() ? "grupo inexistente" : "grupo ambíguo";
                }
            }
            if (reason != null) {
                errors.add("linha " + (i + 1) + ": " + reason);
                continue;
            }
            String companions = blankToNull(cell(row, 4));
            valid.add(new Guest(
                    eventId,
                    groupId,
                    cell(row, 0).strip(),
                    blankToNull(cell(row, 1)),
                    blankToNull(cell(row, 2)),
                    companions == null ? 0 : Integer.parseInt(companions),
                    blankToNull(cell(row, 5)),
                    null));
        }
        guestRepository.saveAll(valid);
        return new GuestImportResponse(valid.size(), errors.size(), errors);
    }

    /**
     * Motivo pelo qual a linha é inválida, ou {@code null}. Os limites são os do
     * {@code CreateGuestRequest} (guests.md §3): sem eles, uma linha maior que a coluna derrubaria
     * a gravação do arquivo inteiro.
     */
    private static String validate(List<String> row) {
        if (row.stream().anyMatch(NullCharacters::in)) {
            return "caractere nulo não é aceito";
        }
        String name = blankToNull(cell(row, 0));
        if (name == null) {
            return "nome em branco";
        }
        if (name.length() > MAX_NAME_LENGTH) {
            return "nome acima de " + MAX_NAME_LENGTH + " caracteres";
        }
        String email = blankToNull(cell(row, 1));
        if (email != null && !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            return "e-mail inválido";
        }
        if (email != null && email.length() > MAX_EMAIL_LENGTH) {
            return "e-mail acima de " + MAX_EMAIL_LENGTH + " caracteres";
        }
        String phone = blankToNull(cell(row, 2));
        if (phone != null && phone.length() > MAX_PHONE_LENGTH) {
            return "telefone acima de " + MAX_PHONE_LENGTH + " caracteres";
        }
        String companions = blankToNull(cell(row, 4));
        if (companions != null) {
            int value;
            try {
                value = Integer.parseInt(companions);
            } catch (NumberFormatException e) {
                return "companions_allowed deve ser inteiro";
            }
            if (value < 0 || value > 10) {
                return "companions_allowed fora de 0..10";
            }
        }
        String dietary = blankToNull(cell(row, 5));
        if (dietary != null && dietary.length() > MAX_DIETARY_LENGTH) {
            return "restrições alimentares acima de " + MAX_DIETARY_LENGTH + " caracteres";
        }
        return null;
    }

    /**
     * Grupo citado na linha (guests.md §5, regra 6): se um só casa sem diferenciar maiúsculas, é
     * ele; se mais de um casa, vale o de grafia idêntica, desde que seja único. Vazio quando
     * nenhum casa ou quando a escolha é ambígua.
     */
    private static Optional<GuestGroup> pickGroup(List<GuestGroup> sameName, String name) {
        if (sameName.size() == 1) {
            return Optional.of(sameName.get(0));
        }
        List<GuestGroup> identical =
                sameName.stream().filter(group -> group.getName().equals(name)).toList();
        return identical.size() == 1 ? Optional.of(identical.get(0)) : Optional.empty();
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
