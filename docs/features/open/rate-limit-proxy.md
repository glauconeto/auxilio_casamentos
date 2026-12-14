# Feature: IP do cliente só por proxy confiável

> Estado: em andamento
> Tipo: correção
> Módulos: shared, auth, guests

## Problema e escopo

O IP usado no rate limit vinha do primeiro valor de `X-Forwarded-For`, que o próprio cliente escreve. Trocando o valor a cada requisição, o limite de login, registro e RSVP não era aplicado.

### Incluído

- Lista de proxies confiáveis (`TRUSTED_PROXIES`), vazia por padrão.
- Nova precedência do IP no rate limit e no refresh token.

### Fora

- Corte do IP maior que 64 caracteres (dívida `ip-longo`): agora só chega à API por um proxy confiável.

## Referências

- Spec: [auth.md](../../specs/auth.md) §5
- ADR: Nenhum

## Critérios de aceite

- **AC-01** — Conexão fora da lista de confiáveis, inclusive com a lista vazia, usa o endereço remoto e ignora `X-Forwarded-For` e `X-Real-IP`.
- **AC-02** — Conexão de proxy confiável usa o primeiro endereço não confiável de `X-Forwarded-For`, da direita para a esquerda, considerando todas as linhas do header.
- **AC-03** — Via proxy confiável, sem `X-Forwarded-For` vale `X-Real-IP` e, sem ambos, o remoto; com a cadeia toda confiável, vale o primeiro da lista.
- **AC-04** — Entrada da lista que não é IP nem CIDR impede a aplicação de subir.
- **AC-05** — Em conexão direta, a 11ª tentativa de login no minuto responde 429 mesmo com `X-Forwarded-For` diferente em cada uma.

## Cenários

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | Headers forjados em conexão direta | IP remoto | AC-01 |
| AV-02 | Cadeia com valor forjado à esquerda, via proxy | IP do cliente | AC-02 |
| AV-03 | Duas linhas de `X-Forwarded-For`, via proxy | Vale a última | AC-02 |
| AV-04 | Via proxy, só `X-Real-IP` ou nenhum header | `X-Real-IP`; senão o remoto | AC-03 |
| AV-05 | Cadeia só com endereços confiáveis | Primeiro da lista | AC-03 |
| AV-06 | Lista com um nome de host | Falha na criação | AC-04 |
| AV-07 | 11 logins diretos variando o header | Dez 401 e um 429 | AC-05 |

## Mudança de contrato

- Antes: o IP era o primeiro endereço de `X-Forwarded-For`, depois `X-Real-IP`, depois o remoto.
- Depois: os headers só valem em conexão de proxy confiável, como descrito em `auth.md` §5.
- Motivo: o cliente podia forjar o header e escapar do rate limit.

Aprovado por Glauco em 2026-12-14

## Questões em aberto

- Nenhuma

## Plano

1. Commitar a spec (`docs(spec): ... (feature rate-limit-proxy)`).
2. Commitar código e testes, rodar a verificação e entregar.

## Retomada

- Branch: main
- Último commit: nenhum desta feature
- AC verdes (comando e resultado): AC-01 a AC-05; `mvn -f apps/api/pom.xml test spotless:check`, 231 testes, 0 falhas (antes dos commits)
- Arquivos não commitados: todos os desta feature
- Próxima ação: commits, verificação e entrega
- Bloqueio: nenhum

## Evidências

Preenchidas na entrega.
