package com.auxiliocasamento.guests.dto;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** Valida o {@link UpdateGuestRequest} (spec {@code guests.md} §3 e §5). */
public class UpdateGuestRequestValidator implements ConstraintValidator<ValidGuestUpdate, UpdateGuestRequest> {

    @Override
    public boolean isValid(UpdateGuestRequest request, ConstraintValidatorContext context) {
        if (request == null || request.name() == null || !request.name().isBlank()) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate("name não pode ficar em branco")
                .addPropertyNode("name")
                .addConstraintViolation();
        return false;
    }
}
