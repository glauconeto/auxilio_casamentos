package com.auxiliocasamento.users.dto;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.net.URI;
import java.net.URISyntaxException;

/**
 * Valida o {@link UpdateProfileRequest} por inteiro, depois de o desserializador
 * já ter preenchido os campos (spec {@code users.md} §3 e §5, regras 4 e 7).
 *
 * <p>Campo ausente não é validado; as violações apontam a propriedade para o
 * envelope {@code {error:{code,message,details}}} com 422.
 */
public class UpdateProfileRequestValidator implements ConstraintValidator<ValidProfileUpdate, UpdateProfileRequest> {

    /** Comprimento máximo da coluna `avatar_url` (users.md §2). */
    static final int MAX_AVATAR_LENGTH = 500;

    static final int MIN_NAME_LENGTH = 2;
    static final int MAX_NAME_LENGTH = 255;

    @Override
    public boolean isValid(UpdateProfileRequest request, ConstraintValidatorContext context) {
        context.disableDefaultConstraintViolation();
        boolean valid = true;

        if (request.isNameSet()) {
            if (request.getName() == null) {
                violation(context, "name", "não pode ser nulo");
                valid = false;
            } else {
                String trimmed = request.getName().trim();
                if (trimmed.isBlank() || trimmed.length() < MIN_NAME_LENGTH || trimmed.length() > MAX_NAME_LENGTH) {
                    violation(
                            context,
                            "name",
                            "deve ter de " + MIN_NAME_LENGTH + " a " + MAX_NAME_LENGTH
                                    + " caracteres após remover os espaços das pontas");
                    valid = false;
                }
            }
        }

        if (request.isAvatarUrlSet() && request.getAvatarUrl() != null && !isValidAvatarUrl(request.getAvatarUrl())) {
            violation(
                    context,
                    "avatarUrl",
                    "deve ser uma URL https válida, com host, e no máximo " + MAX_AVATAR_LENGTH + " caracteres");
            valid = false;
        }

        return valid;
    }

    /** URI parseável, esquema `https`, host não vazio, até 500 caracteres (users.md §5, regra 4). */
    static boolean isValidAvatarUrl(String url) {
        if (url.isBlank() || url.length() > MAX_AVATAR_LENGTH) {
            return false;
        }
        try {
            URI uri = new URI(url);
            return "https".equalsIgnoreCase(uri.getScheme())
                    && uri.getHost() != null
                    && !uri.getHost().isEmpty();
        } catch (URISyntaxException e) {
            return false;
        }
    }

    private static void violation(ConstraintValidatorContext context, String field, String message) {
        context.buildConstraintViolationWithTemplate(message)
                .addPropertyNode(field)
                .addConstraintViolation();
    }
}
