package com.auxiliocasamento.users.api;

import java.util.UUID;

/** Nome e avatar de uma conta, sem e-mail (spec {@code users.md} §11). */
public record UserProfile(UUID id, String name, String avatarUrl) {
}
