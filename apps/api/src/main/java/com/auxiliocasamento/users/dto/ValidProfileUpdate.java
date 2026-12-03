package com.auxiliocasamento.users.dto;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/**
 * Restrição de <strong>classe</strong> do {@link UpdateProfileRequest}
 * (spec {@code users.md} §3): a validação precisa do objeto já preenchido
 * para distinguir campo ausente de {@code null} explícito — Bean Validation
 * nos campos não faz essa distinção. As violações apontam a propriedade
 * {@code name} ou {@code avatarUrl}, que o handler global devolve em
 * {@code error.details} (422 {@code VALIDATION_ERROR}).
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = UpdateProfileRequestValidator.class)
public @interface ValidProfileUpdate {

    String message() default "Dados de perfil inválidos";

    Class<?>[] groups() default {};

    Class<?>[] payload() default {};
}
