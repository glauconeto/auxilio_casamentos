package com.auxiliocasamento.guests.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.auxiliocasamento.events.EventPublicApi;
import com.auxiliocasamento.guests.domain.Guest;
import com.auxiliocasamento.guests.domain.GuestRsvp;
import com.auxiliocasamento.guests.domain.InviteStatus;
import com.auxiliocasamento.guests.dto.GuestInviteResponse;
import com.auxiliocasamento.guests.dto.RsvpPreviewResponse;
import com.auxiliocasamento.guests.dto.RsvpResponse;
import com.auxiliocasamento.guests.dto.RsvpSubmitRequest;
import com.auxiliocasamento.guests.infrastructure.GuestRepository;
import com.auxiliocasamento.guests.infrastructure.GuestRsvpRepository;
import com.auxiliocasamento.shared.api.RateLimitExceededException;
import com.auxiliocasamento.shared.infrastructure.RateLimiter;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Regras de convite e RSVP isoladas (spec guests.md §5). */
class RsvpServiceTest {

    private static final UUID EVENT = UUID.randomUUID();
    private static final UUID USER = UUID.randomUUID();
    private static final UUID GUEST_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z");

    private GuestRepository guestRepository;
    private GuestRsvpRepository rsvpRepository;
    private EventPublicApi eventPublicApi;
    private GuestEventAccess access;
    private RateLimiter rateLimiter;
    private RsvpService service;
    private Guest guest;

    @BeforeEach
    void setUp() {
        guestRepository = mock(GuestRepository.class);
        rsvpRepository = mock(GuestRsvpRepository.class);
        eventPublicApi = mock(EventPublicApi.class);
        access = mock(GuestEventAccess.class);
        rateLimiter = mock(RateLimiter.class);
        service = new RsvpService(
                guestRepository,
                rsvpRepository,
                eventPublicApi,
                access,
                rateLimiter,
                Clock.fixed(NOW, ZoneOffset.UTC),
                "America/Sao_Paulo",
                7);
        guest = new Guest(EVENT, null, "Ana", null, null, 2, null, null);
        guest.setId(GUEST_ID);
    }

    @Test
    @Tag("guests-rsvp.AC-01")
    @Tag("guests-rsvp.AV-01")
    @DisplayName("convite com data de casamento expira 7 dias depois da data")
    void issueWithWeddingDate() {
        when(guestRepository.findById(GUEST_ID)).thenReturn(Optional.of(guest));
        when(eventPublicApi.getWeddingDate(EVENT)).thenReturn(Optional.of(LocalDate.of(2027, 6, 14)));

        GuestInviteResponse response = service.issue(GUEST_ID, USER);

        assertThat(response.token()).matches("[0-9a-f]{64}");
        assertThat(response.expiresAt())
                .isEqualTo(LocalDate.of(2027, 6, 21)
                        .atStartOfDay(java.time.ZoneId.of("America/Sao_Paulo"))
                        .toInstant());
        assertThat(guest.getInviteStatus()).isEqualTo(InviteStatus.SENT);
        assertThat(guest.getRsvpToken()).isEqualTo(response.token());
        verify(access).requireMember(EVENT, USER);
    }

    @Test
    @Tag("guests-rsvp.AC-01")
    @Tag("guests-rsvp.AV-01")
    @DisplayName("sem data de casamento, a validade é 7 dias a partir da emissão")
    void issueWithoutWeddingDate() {
        when(guestRepository.findById(GUEST_ID)).thenReturn(Optional.of(guest));
        when(eventPublicApi.getWeddingDate(EVENT)).thenReturn(Optional.empty());

        GuestInviteResponse response = service.issue(GUEST_ID, USER);

        assertThat(response.expiresAt()).isEqualTo(NOW.plus(java.time.Duration.ofDays(7)));
    }

    @Test
    @Tag("guests-rsvp.AC-01")
    @Tag("guests-rsvp.AV-02")
    @DisplayName("não membro não recebe token")
    void issueNonMember() {
        when(guestRepository.findById(GUEST_ID)).thenReturn(Optional.of(guest));
        doThrow(new EventAccessDeniedException()).when(access).requireMember(EVENT, USER);

        assertThatThrownBy(() -> service.issue(GUEST_ID, USER)).isInstanceOf(EventAccessDeniedException.class);
        assertThat(guest.getRsvpToken()).isNull();
    }

    @Test
    @Tag("guests-rsvp.AC-02")
    @Tag("guests-rsvp.AV-03")
    @DisplayName("prévia pública muda SENT para VIEWED e expõe só dados do formulário")
    void preview() {
        guest.setRsvpToken("token");
        guest.setRsvpTokenExpiresAt(
                OffsetDateTime.now(Clock.fixed(NOW, ZoneOffset.UTC)).plusDays(1));
        guest.setInviteStatus(InviteStatus.SENT);
        when(guestRepository.findByRsvpToken("token")).thenReturn(Optional.of(guest));
        when(eventPublicApi.getWeddingDate(EVENT)).thenReturn(Optional.of(LocalDate.of(2027, 6, 14)));

        RsvpPreviewResponse response = service.preview("token");

        assertThat(response.guestName()).isEqualTo("Ana");
        assertThat(response.companionsAllowed()).isEqualTo(2);
        assertThat(response.weddingDate()).isEqualTo(LocalDate.of(2027, 6, 14));
        assertThat(guest.getInviteStatus()).isEqualTo(InviteStatus.VIEWED);
    }

    @Test
    @Tag("guests-rsvp.AC-02")
    @Tag("guests-rsvp.AV-04")
    @DisplayName("token desconhecido e vencido são recusados")
    void invalidToken() {
        guest.setRsvpToken("expirado");
        guest.setRsvpTokenExpiresAt(OffsetDateTime.parse("2026-12-10T12:00:00Z"));
        when(guestRepository.findByRsvpToken("inexistente")).thenReturn(Optional.empty());
        when(guestRepository.findByRsvpToken("expirado")).thenReturn(Optional.of(guest));

        assertThatThrownBy(() -> service.preview("inexistente")).isInstanceOf(InvalidRsvpTokenException.class);
        assertThatThrownBy(() -> service.preview("expirado")).isInstanceOf(InvalidRsvpTokenException.class);
    }

    @Test
    @Tag("guests-rsvp.AC-03")
    @Tag("guests-rsvp.AV-05")
    @DisplayName("submissão faz upsert e muda o status para RESPONDED")
    void submitUpsert() {
        guest.setRsvpToken("token");
        guest.setRsvpTokenExpiresAt(OffsetDateTime.parse("2026-12-12T12:00:00Z"));
        when(guestRepository.findByRsvpTokenForUpdate("token")).thenReturn(Optional.of(guest));
        GuestRsvp existing = new GuestRsvp(GUEST_ID, true, 2, "primeira");
        when(rsvpRepository.findByGuestId(GUEST_ID)).thenReturn(Optional.of(existing));
        when(rsvpRepository.save(any(GuestRsvp.class))).thenAnswer(invocation -> invocation.getArgument(0));

        RsvpResponse response = service.submit("token", new RsvpSubmitRequest(false, 0, "segunda"), "ip");

        assertThat(response.attending()).isFalse();
        assertThat(response.companionsCount()).isZero();
        assertThat(response.notes()).isEqualTo("segunda");
        assertThat(guest.getInviteStatus()).isEqualTo(InviteStatus.RESPONDED);
        verify(rsvpRepository).save(existing);
        verify(rateLimiter).check("rsvp", "ip");
    }

    @Test
    @Tag("guests-rsvp.AC-04")
    @Tag("guests-rsvp.AV-06")
    @DisplayName("acompanhantes acima do permitido não gravam resposta")
    void companionsExceeded() {
        guest.setRsvpToken("token");
        guest.setRsvpTokenExpiresAt(OffsetDateTime.parse("2026-12-12T12:00:00Z"));
        when(guestRepository.findByRsvpTokenForUpdate("token")).thenReturn(Optional.of(guest));

        assertThatThrownBy(() -> service.submit("token", new RsvpSubmitRequest(true, 3, null), "ip"))
                .isInstanceOf(CompanionsExceededException.class);
        verify(rsvpRepository, never()).save(any());
    }

    @Test
    @Tag("guests-rsvp.AC-05")
    @Tag("guests-rsvp.AV-07")
    @DisplayName("o limite por IP é consumido antes de consultar o token")
    void rateLimitBeforeToken() {
        doThrow(new RateLimitExceededException(30)).when(rateLimiter).check("rsvp", "ip");

        assertThatThrownBy(() -> service.submit("token", new RsvpSubmitRequest(true, 0, null), "ip"))
                .isInstanceOf(RateLimitExceededException.class);
        verify(guestRepository, never()).findByRsvpTokenForUpdate(any());
    }
}
