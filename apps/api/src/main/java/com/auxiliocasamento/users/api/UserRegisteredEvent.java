package com.auxiliocasamento.users.api;

/**
 * Evento de domínio: um novo usuário foi registrado.
 *
 * <p>Publicado pelo módulo {@code auth} (que orquestra o registro) e consumido
 * por {@code UserRegisteredEventListener}, neste módulo, que cria a linha em
 * {@code users} (spec {@code users.md} §5.1/§6).
 *
 * <p><strong>Por que a classe vive em {@code users/api}</strong>: o ciclo
 * {@code auth → users} (o {@code auth} precisa ler credenciais para o login)
 * exigiria o sentido inverso {@code users → auth} se o evento fosse declarado
 * lá — e o Spring Modulith reprova dependências circulares entre módulos
 * fechados. Declarar o evento no módulo dono do agregado (DDD: o evento
 * descreve a criação de um {@code User}) mantém uma única direção:
 * {@code auth → users}. Ver spec {@code auth.md} §11.
 *
 * @param email         e-mail já normalizado (minúsculo, sem espaços)
 * @param name          nome já aparado
 * @param passwordHash  hash BCrypt da senha — preenchido pelo fluxo {@code auth};
 *                      o módulo {@code users} apenas persiste (spec {@code users.md} §2)
 */
public record UserRegisteredEvent(
        String email,
        String name,
        String passwordHash
) {
}
