# Feature: <nome>

> Estado: proposta
> Tipo: <feature | correção | retroativa>
> Módulos: <módulos>

<!--
Copie para docs/features/open/<slug>.md, crie o link no status e apague os comentários.
Regras completas: docs/guides/second-brain.md. O formato abaixo é lido por scripts/check-docs.sh.
Estados em open/: proposta, pronta, em andamento, bloqueada. Na entrega: "entregue em AAAA-MM-DD".
Os links relativos deste modelo valem a partir de open/ e de delivered/.
-->

## Problema e escopo

<Quem precisa de quê e qual resultado observável se espera.>

### Incluído

- <comportamento desta entrega>

### Fora

- <item deixado de fora>

## Referências

<!-- Só apontar; não copiar o contexto. Outras features são citadas pelo slug, sem link. -->

- Spec: [<modulo>.md](../../specs/<modulo>.md) §<n>
- ADR: <ADR-NNN ou Nenhum>

## Critérios de aceite

<!--
Uma linha por critério, autocontida, com valores observáveis (limites, status, código de erro). Sem checkbox.
Prova manual: a mesma linha leva "manual:", o que fazer e por que não é automatizável.
Mudança de comportamento entregue: na linha do critério substituto, "Revoga: <slug>.AC-nn"
(repita "Revoga:" para cada ID, inclusive cenários). Remoção sem substituto vira critério negativo.
-->

- **AC-01** — <comportamento verificável>
- **AC-02** — <comportamento verificável>

## Cenários

<!-- Sem nome de método. Os testes se ligam por @Tag("<slug>.AC-nn") e @Tag("<slug>.AV-nn"). -->

| ID | Ação | Resultado esperado | AC |
|---|---|---|---|
| AV-01 | <entrada ou ação> | <resultado observável> | AC-01 |
| AV-02 | <entrada ou ação> | <resultado observável> | AC-02 |

## Mudança de contrato

<!--
Escreva "Nenhuma." ou preencha os quatro itens. Sem a linha de aprovação, e sem a spec já alterada
em um commit "docs(spec): ... (feature <slug>)", a feature não fica pronta.
-->

- Antes: <o que a spec diz>
- Depois: <o que passa a dizer>
- Motivo: <por quê>

Aprovado por <responsável> em AAAA-MM-DD

## Questões em aberto

- <questão ou Nenhuma>

## Plano

1. <passo pequeno>
2. <passo pequeno>

## Retomada

<!-- Só em open/. Atualizar a cada parada; remover a seção na entrega. -->

- Branch: <nome>
- Último commit: <sha e assunto>
- AC verdes (comando e resultado): <nenhum>
- Arquivos não commitados: <nenhum>
- Próxima ação: <ação>
- Bloqueio: <nenhum, ou o motivo e o que destrava>

## Evidências

<!-- Preencher na entrega, com resultados reais, após rebase na main atual. -->

- Data: AAAA-MM-DD
- Comando: `mvn -f apps/api/pom.xml test`
- Resultado: Tests run: <N maior que zero>, Failures: <n>, Errors: <n>
- Commit ou PR verificado: <sha ou PR>
- Migrações criadas: <arquivos ou nenhuma>
- Cenários `manual:` executados (desta feature e os não revogados de delivered/): <resultado ou não há>

| Critério | Resultado | Prova |
|---|---|---|
| AC-01 | <resultado> | <tag ou verificação manual> |
| AC-02 | <resultado> | <tag ou verificação manual> |
