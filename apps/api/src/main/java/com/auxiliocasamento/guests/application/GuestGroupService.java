package com.auxiliocasamento.guests.application;

import com.auxiliocasamento.guests.domain.GuestGroup;
import com.auxiliocasamento.guests.dto.GuestGroupRequest;
import com.auxiliocasamento.guests.dto.GuestGroupResponse;
import com.auxiliocasamento.guests.infrastructure.GuestGroupRepository;
import com.auxiliocasamento.guests.infrastructure.GuestRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Grupos/famílias de convidados (spec {@code guests.md} §4 e §5). */
@Service
public class GuestGroupService {

    private final GuestGroupRepository groupRepository;
    private final GuestRepository guestRepository;
    private final GuestEventAccess access;

    public GuestGroupService(
            GuestGroupRepository groupRepository, GuestRepository guestRepository, GuestEventAccess access) {
        this.groupRepository = groupRepository;
        this.guestRepository = guestRepository;
        this.access = access;
    }

    @Transactional(readOnly = true)
    public List<GuestGroupResponse> list(UUID eventId, UUID userId) {
        access.requireMember(eventId, userId);
        return groupRepository.findAllByEventId(eventId, Sort.by("name", "id")).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public GuestGroupResponse create(UUID eventId, UUID userId, GuestGroupRequest request) {
        access.requireMember(eventId, userId);
        return toResponse(
                groupRepository.save(new GuestGroup(eventId, request.name().strip())));
    }

    @Transactional
    public GuestGroupResponse rename(UUID eventId, UUID groupId, UUID userId, GuestGroupRequest request) {
        GuestGroup group = requireGroup(eventId, groupId, userId);
        group.setName(request.name().strip());
        return toResponse(group);
    }

    @Transactional
    public void delete(UUID eventId, UUID groupId, UUID userId) {
        requireGroup(eventId, groupId, userId);
        guestRepository.clearGroup(groupId);
        groupRepository.deleteById(groupId);
    }

    private GuestGroup requireGroup(UUID eventId, UUID groupId, UUID userId) {
        access.requireMember(eventId, userId);
        return groupRepository.findByEventIdAndId(eventId, groupId).orElseThrow(GuestGroupNotFoundException::new);
    }

    private GuestGroupResponse toResponse(GuestGroup group) {
        return new GuestGroupResponse(group.getId(), group.getName());
    }
}
