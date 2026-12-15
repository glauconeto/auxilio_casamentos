package com.auxiliocasamento.budget.application;

import com.auxiliocasamento.events.EventPublicApi;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Autorização das rotas de orçamento: participação no evento (budget.md §5, regra 9). */
@Component
public class BudgetEventAccess {

    private final EventPublicApi eventPublicApi;

    public BudgetEventAccess(EventPublicApi eventPublicApi) {
        this.eventPublicApi = eventPublicApi;
    }

    public void requireMember(UUID eventId, UUID userId) {
        if (!eventPublicApi.isMember(eventId, userId)) {
            throw new EventAccessDeniedException();
        }
    }
}
