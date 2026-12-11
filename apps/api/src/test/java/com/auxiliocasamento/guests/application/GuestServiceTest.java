package com.auxiliocasamento.guests.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.auxiliocasamento.guests.domain.Guest;
import com.auxiliocasamento.guests.domain.InviteStatus;
import com.auxiliocasamento.guests.dto.CreateGuestRequest;
import com.auxiliocasamento.guests.dto.GuestResponse;
import com.auxiliocasamento.guests.dto.UpdateGuestRequest;
import com.auxiliocasamento.guests.infrastructure.GuestGroupRepository;
import com.auxiliocasamento.guests.infrastructure.GuestRepository;
import com.auxiliocasamento.guests.infrastructure.GuestRsvpRepository;
import com.auxiliocasamento.shared.api.PageQuery;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/** Regras isoladas do núcleo de convidados (spec {@code guests.md} §3 a §5). */
@ExtendWith(MockitoExtension.class)
class GuestServiceTest {

    @Mock
    private GuestRepository guestRepository;

    @Mock
    private GuestGroupRepository groupRepository;

    @Mock
    private GuestRsvpRepository rsvpRepository;

    @Mock
    private GuestEventAccess access;

    @InjectMocks
    private GuestService service;

    private static final UUID EVENT = UUID.randomUUID();
    private static final UUID USER = UUID.randomUUID();

    @Test
    @Tag("guests-core.AC-02")
    @Tag("guests-core.AV-02")
    @DisplayName("criar convidado preenche PENDING, sem RSVP, e apara o nome")
    void create() {
        CreateGuestRequest request =
                new CreateGuestRequest("  Ana Silva  ", "ana@example.com", null, null, 2, null, "sem cebola");
        when(guestRepository.save(any(Guest.class))).thenAnswer(invocation -> {
            Guest guest = invocation.getArgument(0);
            guest.setId(UUID.randomUUID());
            guest.setCreatedAt(OffsetDateTime.now());
            return guest;
        });
        when(rsvpRepository.findByGuestId(any())).thenReturn(Optional.empty());

        GuestResponse response = service.create(EVENT, USER, request);

        assertThat(response.name()).isEqualTo("Ana Silva");
        assertThat(response.inviteStatus()).isEqualTo(InviteStatus.PENDING);
        assertThat(response.rsvp()).isNull();
        assertThat(response.companionsAllowed()).isEqualTo(2);
        verify(access).requireMember(EVENT, USER);
    }

    @Test
    @Tag("guests-core.AC-03")
    @Tag("guests-core.AV-06")
    @DisplayName("listar repassa todos os filtros e a paginação ao repositório")
    void listFilters() {
        UUID groupId = UUID.randomUUID();
        PageQuery page = PageQuery.parse("1", "2", List.of("name,desc"), java.util.Set.of("name"), "name,asc");
        when(guestRepository.search(any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(1, 2, Sort.by("name")), 3));

        assertThat(service.list(EVENT, USER, groupId, InviteStatus.PENDING, true, "ana", page)
                        .meta()
                        .total())
                .isEqualTo(3);
        verify(guestRepository).search(EVENT, groupId, InviteStatus.PENDING, true, "ana", page.toPageable());
        verify(access).requireMember(EVENT, USER);
    }

    @Test
    @Tag("guests-core.AC-04")
    @Tag("guests-core.AV-07")
    @DisplayName("PATCH aplica só campos não nulos e preserva os demais")
    void updateOnlyPresentFields() {
        Guest guest = new Guest(EVENT, null, "Ana", "ana@example.com", null, 0, null, "origem");
        guest.setId(UUID.randomUUID());
        guest.setCreatedAt(OffsetDateTime.now());
        when(guestRepository.findById(guest.getId())).thenReturn(Optional.of(guest));
        when(rsvpRepository.findByGuestId(any())).thenReturn(Optional.empty());

        GuestResponse response = service.update(
                guest.getId(), USER, new UpdateGuestRequest(null, null, null, null, null, null, "novo notes"));

        assertThat(response.notes()).isEqualTo("novo notes");
        assertThat(response.name()).isEqualTo("Ana");
        assertThat(response.email()).isEqualTo("ana@example.com");
    }

    @Test
    @Tag("guests-core.AC-05")
    @Tag("guests-core.AV-08")
    @DisplayName("excluir convidado também apaga a resposta de RSVP")
    void deleteRemovesRsvp() {
        Guest guest = new Guest(EVENT, null, "Ana", null, null, 0, null, null);
        UUID id = UUID.randomUUID();
        guest.setId(id);
        when(guestRepository.findById(id)).thenReturn(Optional.of(guest));

        service.delete(id, USER);

        verify(rsvpRepository).deleteByGuestId(id);
        verify(guestRepository).delete(guest);
        verify(access).requireMember(EVENT, USER);
    }

    @Test
    @Tag("guests-core.AC-07")
    @Tag("guests-core.AV-11")
    @DisplayName("sem participação no evento, nenhuma escrita é feita")
    void accessDenied() {
        UUID id = UUID.randomUUID();
        doThrow(new EventAccessDeniedException()).when(access).requireMember(EVENT, USER);
        when(guestRepository.findById(id))
                .thenReturn(Optional.of(new Guest(EVENT, null, "Ana", null, null, 0, null, null)));

        assertThatThrownBy(() -> service.delete(id, USER)).isInstanceOf(EventAccessDeniedException.class);
        verify(guestRepository, never()).delete(any());
    }
}
