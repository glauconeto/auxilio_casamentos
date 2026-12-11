package com.auxiliocasamento.guests.application;

import com.auxiliocasamento.guests.domain.Guest;
import com.auxiliocasamento.guests.domain.GuestGroup;
import com.auxiliocasamento.guests.infrastructure.GuestGroupRepository;
import com.auxiliocasamento.guests.infrastructure.GuestRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.dataformat.csv.CsvMapper;
import com.fasterxml.jackson.dataformat.csv.CsvSchema;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Exportação CSV da lista de convidados (spec {@code guests.md} §1 e §4). */
@Service
public class GuestExportService {

    private static final CsvSchema SCHEMA = CsvSchema.builder()
            .addColumn("name")
            .addColumn("email")
            .addColumn("phone")
            .addColumn("group")
            .addColumn("companions_allowed")
            .addColumn("dietary_restrictions")
            .setUseHeader(true)
            .build();

    private final GuestRepository guestRepository;
    private final GuestGroupRepository groupRepository;
    private final GuestEventAccess access;

    public GuestExportService(
            GuestRepository guestRepository, GuestGroupRepository groupRepository, GuestEventAccess access) {
        this.guestRepository = guestRepository;
        this.groupRepository = groupRepository;
        this.access = access;
    }

    @Transactional(readOnly = true)
    public String exportCsv(UUID eventId, UUID userId) {
        access.requireMember(eventId, userId);
        Map<UUID, String> groups = groupRepository.findAllByEventId(eventId, Sort.by("name")).stream()
                .collect(Collectors.toMap(GuestGroup::getId, GuestGroup::getName, (a, b) -> a, HashMap::new));
        List<Map<String, String>> rows = guestRepository.findAllByEventId(eventId).stream()
                .map(guest -> row(guest, groups))
                .toList();
        try {
            return new CsvMapper().writer(SCHEMA).writeValueAsString(rows);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Falha ao gerar o CSV", e);
        }
    }

    private Map<String, String> row(Guest guest, Map<UUID, String> groups) {
        Map<String, String> row = new HashMap<>();
        row.put("name", guest.getName());
        row.put("email", guest.getEmail() == null ? "" : guest.getEmail());
        row.put("phone", guest.getPhone() == null ? "" : guest.getPhone());
        row.put("group", guest.getGroupId() == null ? "" : groups.getOrDefault(guest.getGroupId(), ""));
        row.put("companions_allowed", String.valueOf(guest.getCompanionsAllowed()));
        row.put("dietary_restrictions", guest.getDietaryRestrictions() == null ? "" : guest.getDietaryRestrictions());
        return row;
    }
}
