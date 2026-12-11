package com.auxiliocasamento.guests.application;

import com.auxiliocasamento.guests.domain.Guest;
import com.auxiliocasamento.guests.domain.GuestGroup;
import com.auxiliocasamento.guests.domain.InviteStatus;
import com.auxiliocasamento.guests.dto.CreateGuestRequest;
import com.auxiliocasamento.guests.dto.GuestGroupResponse;
import com.auxiliocasamento.guests.dto.GuestResponse;
import com.auxiliocasamento.guests.dto.RsvpResponse;
import com.auxiliocasamento.guests.dto.UpdateGuestRequest;
import com.auxiliocasamento.guests.infrastructure.GuestGroupRepository;
import com.auxiliocasamento.guests.infrastructure.GuestRepository;
import com.auxiliocasamento.guests.infrastructure.GuestRsvpRepository;
import com.auxiliocasamento.shared.api.PageQuery;
import com.auxiliocasamento.shared.dto.PageResponse;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Regras de negócio do núcleo de convidados (spec {@code guests.md} §4 e §5). */
@Service
public class GuestService {

    private final GuestRepository guestRepository;
    private final GuestGroupRepository groupRepository;
    private final GuestRsvpRepository rsvpRepository;
    private final GuestEventAccess access;

    public GuestService(
            GuestRepository guestRepository,
            GuestGroupRepository groupRepository,
            GuestRsvpRepository rsvpRepository,
            GuestEventAccess access) {
        this.guestRepository = guestRepository;
        this.groupRepository = groupRepository;
        this.rsvpRepository = rsvpRepository;
        this.access = access;
    }

    @Transactional
    public GuestResponse create(UUID eventId, UUID userId, CreateGuestRequest request) {
        access.requireMember(eventId, userId);
        requireGroupOfEvent(eventId, request.groupId());
        Guest guest = guestRepository.save(new Guest(
                eventId,
                request.groupId(),
                request.name().strip(),
                request.email(),
                request.phone(),
                request.companionsAllowed(),
                request.dietaryRestrictions(),
                request.notes()));
        return toResponse(guest);
    }

    @Transactional(readOnly = true)
    public PageResponse<GuestResponse> list(
            UUID eventId,
            UUID userId,
            UUID groupId,
            InviteStatus inviteStatus,
            Boolean attending,
            String search,
            PageQuery page) {
        access.requireMember(eventId, userId);
        return PageResponse.of(guestRepository
                .search(eventId, groupId, inviteStatus, attending, search, page.toPageable())
                .map(this::toResponse));
    }

    @Transactional
    public GuestResponse update(UUID guestId, UUID userId, UpdateGuestRequest request) {
        Guest guest = guestRepository.findById(guestId).orElseThrow(GuestNotFoundException::new);
        access.requireMember(guest.getEventId(), userId);

        if (request.name() != null) {
            guest.setName(request.name().strip());
        }
        if (request.email() != null) {
            guest.setEmail(request.email());
        }
        if (request.phone() != null) {
            guest.setPhone(request.phone());
        }
        if (request.groupId() != null) {
            requireGroupOfEvent(guest.getEventId(), request.groupId());
            guest.setGroupId(request.groupId());
        }
        if (request.companionsAllowed() != null) {
            guest.setCompanionsAllowed(request.companionsAllowed());
        }
        if (request.dietaryRestrictions() != null) {
            guest.setDietaryRestrictions(request.dietaryRestrictions());
        }
        if (request.notes() != null) {
            guest.setNotes(request.notes());
        }
        return toResponse(guest);
    }

    @Transactional
    public void delete(UUID guestId, UUID userId) {
        Guest guest = guestRepository.findById(guestId).orElseThrow(GuestNotFoundException::new);
        access.requireMember(guest.getEventId(), userId);
        rsvpRepository.deleteByGuestId(guestId);
        guestRepository.delete(guest);
    }

    private void requireGroupOfEvent(UUID eventId, UUID groupId) {
        if (groupId == null) {
            return;
        }
        if (groupRepository.findByEventIdAndId(eventId, groupId).isEmpty()) {
            throw new GuestGroupNotFoundException();
        }
    }

    private GuestResponse toResponse(Guest guest) {
        GuestGroupResponse group = guest.getGroupId() == null
                ? null
                : groupRepository
                        .findById(guest.getGroupId())
                        .map(this::toResponse)
                        .orElse(null);
        RsvpResponse rsvp = rsvpRepository
                .findByGuestId(guest.getId())
                .map(answer -> new RsvpResponse(
                        answer.isAttending(),
                        answer.getCompanionsCount(),
                        answer.getNotes(),
                        answer.getRespondedAt().toInstant()))
                .orElse(null);
        return new GuestResponse(
                guest.getId(),
                guest.getName(),
                guest.getEmail(),
                guest.getPhone(),
                group,
                guest.getCompanionsAllowed(),
                guest.getDietaryRestrictions(),
                guest.getNotes(),
                guest.getInviteStatus(),
                rsvp,
                guest.getCreatedAt().toInstant());
    }

    private GuestGroupResponse toResponse(GuestGroup group) {
        return new GuestGroupResponse(group.getId(), group.getName());
    }
}
