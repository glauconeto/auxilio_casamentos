package com.auxiliocasamento.events.dto;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * Valida o {@link UpdateEventRequest} já preenchido (spec {@code events.md} §3):
 * campo ausente não é validado; violações apontam a propriedade para o 422.
 */
public class UpdateEventRequestValidator implements ConstraintValidator<ValidEventUpdate, UpdateEventRequest> {

    static final int MAX_TITLE_LENGTH = 255;
    static final int MAX_DESCRIPTION_LENGTH = 1000;

    @Override
    public boolean isValid(UpdateEventRequest request, ConstraintValidatorContext context) {
        context.disableDefaultConstraintViolation();
        boolean valid = true;

        if (request.isTitleSet()) {
            String title = request.getTitle();
            if (title == null) {
                violation(context, "title", "não pode ser nulo");
                valid = false;
            } else if (title.isBlank() || title.length() > MAX_TITLE_LENGTH) {
                violation(
                        context,
                        "title",
                        "deve ter de 1 a " + MAX_TITLE_LENGTH + " caracteres após remover os espaços das pontas");
                valid = false;
            }
        }

        if (request.isDescriptionSet()
                && request.getDescription() != null
                && request.getDescription().length() > MAX_DESCRIPTION_LENGTH) {
            violation(context, "description", "deve ter no máximo " + MAX_DESCRIPTION_LENGTH + " caracteres");
            valid = false;
        }

        return valid;
    }

    private static void violation(ConstraintValidatorContext context, String field, String message) {
        context.buildConstraintViolationWithTemplate(message)
                .addPropertyNode(field)
                .addConstraintViolation();
    }
}
