package com.auxiliocasamento.users.api;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Nome e avatar para outros módulos ({@code events}, {@code tasks}; spec
 * {@code users.md} §11).
 */
public interface UserPublicApi {

    /** Perfis das contas existentes entre os ids dados; ids sem conta ficam fora. */
    List<UserProfile> findProfiles(Collection<UUID> ids);
}
