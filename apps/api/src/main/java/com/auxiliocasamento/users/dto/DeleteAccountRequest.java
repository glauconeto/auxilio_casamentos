package com.auxiliocasamento.users.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Corpo do {@code DELETE /api/v1/users/me} (spec {@code users.md} §3):
 * confirmação de senha antes de remover a conta.
 */
public record DeleteAccountRequest(@NotBlank String password) {
}
