package com.auxiliocasamento.events.dto;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Restrição de classe do {@link UpdateEventRequest}: a validação precisa
 * distinguir campo ausente de {@code null} explícito (spec {@code events.md} §3).
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = UpdateEventRequestValidator.class)
public @interface ValidEventUpdate {

    String message() default "Dados do evento inválidos";

    Class<?>[] groups() default {};

    Class<?>[] payload() default {};
}
