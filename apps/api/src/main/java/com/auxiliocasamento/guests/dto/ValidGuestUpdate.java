package com.auxiliocasamento.guests.dto;

import jakarta.validation.Constraint;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Restrição de classe do {@link UpdateGuestRequest}: `null` preserva, mas nome em branco é inválido. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = UpdateGuestRequestValidator.class)
public @interface ValidGuestUpdate {

    String message() default "Dados do convidado inválidos";

    Class<?>[] groups() default {};

    Class<?>[] payload() default {};
}
