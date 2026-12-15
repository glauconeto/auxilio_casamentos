package com.auxiliocasamento.guests.application;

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
import com.auxiliocasamento.shared.infrastructure.RateLimiter;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Emissão de convites e fluxo público de RSVP (spec {@code guests.md} §4 e §5). */
@Service
public class RsvpService {

    private final GuestRepository guestRepository;
    private final GuestRsvpRepository rsvpRepository;
    private final EventPublicApi eventPublicApi;
    private final GuestEventAccess access;
    private final RateLimiter rateLimiter;
    private final Clock clock;
    private final SecureRandom secureRandom;
    private final ZoneId timeZone;
    private final long rsvpTtlDays;

    public RsvpService(
            GuestRepository guestRepository,
            GuestRsvpRepository rsvpRepository,
            EventPublicApi eventPublicApi,
            GuestEventAccess access,
            RateLimiter rateLimiter,
            Clock clock,
            @Value("${app.events.time-zone:America/Sao_Paulo}") String timeZone,
            @Value("${app.guests.rsvp-ttl-days:7}") long rsvpTtlDays) {
        this.guestRepository = guestRepository;
        this.rsvpRepository = rsvpRepository;
        this.eventPublicApi = eventPublicApi;
        this.access = access;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
        this.secureRandom = new SecureRandom();
        this.timeZone = ZoneId.of(timeZone);
        this.rsvpTtlDays = rsvpTtlDays;
    }

    /** Gera o link para um convidado; o token não é segredo crítico (guests.md §5, regra 1). */
    @Transactional
    public GuestInviteResponse issue(UUID guestId, UUID userId) {
        Guest guest = guestRepository.findById(guestId).orElseThrow(GuestNotFoundException::new);
        access.requireMember(guest.getEventId(), userId);

        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String token = HexFormat.of().formatHex(bytes);
        OffsetDateTime expiresAt = eventPublicApi
                .getWeddingDate(guest.getEventId())
                .map(date -> date.plusDays(7).atStartOfDay(timeZone).toOffsetDateTime())
                .orElseGet(() -> OffsetDateTime.now(clock).plusDays(rsvpTtlDays));

        guest.setRsvpToken(token);
        guest.setRsvpTokenExpiresAt(expiresAt);
        guest.setInviteStatus(InviteStatus.SENT);
        return new GuestInviteResponse(token, expiresAt.toInstant());
    }

    /** Prévia pública: só dados necessários ao formulário; `SENT`/`PENDING` passam a `VIEWED`. */
    @Transactional
    public RsvpPreviewResponse preview(String token) {
        Guest guest = requireValid(guestRepository.findByRsvpToken(token));
        if (guest.getInviteStatus() == InviteStatus.SENT || guest.getInviteStatus() == InviteStatus.PENDING) {
            guest.setInviteStatus(InviteStatus.VIEWED);
        }
        return new RsvpPreviewResponse(
                guest.getName(),
                guest.getCompanionsAllowed(),
                eventPublicApi.getWeddingDate(guest.getEventId()).orElse(null));
    }

    /**
     * Submissão pública: o limite por IP é consumido antes de qualquer validação do token.
     *
     * <p>O convidado é carregado com bloqueio de escrita: sem ele, duas primeiras submissões
     * simultâneas (duplo clique) tentariam inserir a resposta e a segunda violaria a unicidade
     * de {@code guest_rsvps.guest_id}, em vez de atualizar a mesma linha (regra 2).
     */
    @Transactional
    public RsvpResponse submit(String token, RsvpSubmitRequest request, String ip) {
        rateLimiter.check("rsvp", ip);
        Guest guest = requireValid(guestRepository.findByRsvpTokenForUpdate(token));
        if (request.companionsCount() > guest.getCompanionsAllowed()) {
            throw new CompanionsExceededException();
        }

        GuestRsvp answer = rsvpRepository
                .findByGuestId(guest.getId())
                .orElseGet(() ->
                        new GuestRsvp(guest.getId(), request.attending(), request.companionsCount(), request.notes()));
        answer.setAttending(request.attending());
        answer.setCompanionsCount(request.companionsCount());
        answer.setNotes(request.notes());
        answer.setRespondedAt(OffsetDateTime.now(clock).truncatedTo(java.time.temporal.ChronoUnit.MICROS));
        answer = rsvpRepository.save(answer);

        guest.setInviteStatus(InviteStatus.RESPONDED);
        return new RsvpResponse(
                answer.isAttending(),
                answer.getCompanionsCount(),
                answer.getNotes(),
                answer.getRespondedAt().toInstant());
    }

    private Guest requireValid(Optional<Guest> found) {
        Guest guest = found.orElseThrow(InvalidRsvpTokenException::new);
        if (guest.getRsvpTokenExpiresAt() == null
                || guest.getRsvpTokenExpiresAt().isBefore(OffsetDateTime.now(clock))) {
            throw new InvalidRsvpTokenException();
        }
        return guest;
    }
}
