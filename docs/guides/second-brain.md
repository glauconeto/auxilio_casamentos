# Fluxo do second brain

Este guia é o **dono único das regras do fluxo** de documentação: como pessoas e agentes encontram, planejam, executam, verificam e registram trabalho neste repositório. Outros documentos apontam para cá em vez de repetir as regras. A porta de entrada para o trabalho em si é o [status do projeto](../status.md).

Convenções de código estão em [`AGENTS.md`](../../AGENTS.md); níveis de teste e comandos, no [guia de testes](testing.md).

## 1. Mapa e classes de documento

```
docs/status.md                      VIVO
docs/features/FEATURE_TEMPLATE.md   ESTÁVEL
docs/features/open/<slug>.md        VIVO
docs/features/delivered/<slug>.md   CONGELADO (só entram arquivos)
docs/specs/*.md                     CONTRATO
docs/adr/*.md                       CONGELADO
docs/guides/*.md                    ESTÁVEL
docs/DOCUMENTACAO.md                ESTÁVEL
AGENTS.md, README.md                ESTÁVEL
infra/compose/README.md             ESTÁVEL
scripts/check-docs.sh               verificação
```

| Classe | Quando muda |
|---|---|
| **VIVO** | Sempre que o estado do trabalho mudar. |
| **CONTRATO** | Somente se o comportamento esperado mudar (seção 6). |
| **CONGELADO** | Não se edita. Registro entregue aceita apenas nota de correção; ADR, apenas o descrito na seção 11. |
| **ESTÁVEL** | Quando o processo, o produto ou a infraestrutura mudarem, com o motivo na mensagem do commit. |

## 2. Um fato, um dono

| Informação | Dono |
|---|---|
| Visão de produto, requisitos, fluxos, privacidade e roadmap (como intenção) | [`DOCUMENTACAO.md`](../DOCUMENTACAO.md) |
| Comportamento esperado | `docs/specs/` |
| Motivo de uma decisão | `docs/adr/` |
| Estado, prioridade e divergências | [`status.md`](../status.md) |
| Progresso, próxima ação e bloqueio de um trabalho | a feature aberta em `docs/features/open/` |
| Prova do que foi entregue | o registro em `docs/features/delivered/` |
| Schema do banco | migrações Flyway |
| Comportamento real | código e testes |
| Regras deste fluxo | este guia |

Os demais arquivos apenas linkam. Se duas fontes divergirem, não deduza em silêncio qual está certa: confirme no código e nos testes e trate conforme a seção 6.

## 3. Antes de começar ou retomar

Para uma tarefa nova:

1. Leia [`AGENTS.md`](../../AGENTS.md) e o [status](../status.md).
2. Se houver feature aberta sobre o assunto, leia-a.
3. Leia as seções de spec e os ADRs que ela referencia.
4. Consulte em `docs/features/delivered/` o que já foi provado. Antes de tratar um registro como vigente, verifique se algo dele foi revogado: `grep -r "Revoga: <slug>" docs/features/delivered`.
5. Confira o comportamento real no código, nas migrações e nos testes.

**Retomada de trabalho interrompido** (inclusive por um agente novo), passo zero:

1. `git status`
2. `git branch --no-merged`
3. Seção **Retomada** da feature aberta.

## 4. Escrever specs e documentos estáveis

- Specs, ADRs, `DOCUMENTACAO.md`, `AGENTS.md` e `README.md` **não registram andamento**: nada de etapas, marcas de "implementado", "estado atual", "feito" ou "pendente" como progresso, contagem de testes ou árvore de arquivos anotada com progresso. "Pendente" como termo de domínio (por exemplo, status de convite) é permitido.
- A spec é o **alvo, escrito no presente**. Entregar o que ela já descreve não a edita.
- Uma seção de spec que nunca foi coberta por um critério de aceite de um registro entregue é **rascunho**: a primeira feature que a tocar a revisa.
- Specs não citam nome nem número de migração e não linkam para features.
- O modelo de dados é descrito por **campos, restrições e efeitos observáveis** (inclusive cascata). Para tabelas já migradas, a spec não traz SQL completo, anotações JPA nem árvore de arquivos. Para módulos não implementados, o DDL pode ficar como rascunho, sem número de migração.
- Nenhum prefixo de módulo é exigido em nomes de tabela; cada spec declara as tabelas que possui.
- A **numeração e a ordem das seções** das specs são preservadas, porque o código as cita. Uma seção removida mantém o título, com uma linha curta.
- Ao remover uma nota que descreve a implementação, transforme antes em texto normativo todo fato de contrato que só exista nela.

## 5. Feature: formato

Todo trabalho que altere comportamento tem um arquivo próprio, criado a partir do [`FEATURE_TEMPLATE.md`](../features/FEATURE_TEMPLATE.md) em `docs/features/open/<slug>.md`, exceto a correção de bug resolvida direto em um commit (seção 10). O **slug** é único e permanente, em minúsculas e com hífens: ele identifica os testes.

Cabeçalho:

```
# Feature: <nome>

> Estado: pronta
> Tipo: feature | correção | retroativa
> Módulos: users
```

Seções: **Problema e escopo** (Incluído / Fora); **Referências** (seções de spec e ADRs, sem copiar o contexto); **Critérios de aceite**; **Cenários**; **Mudança de contrato**; **Questões em aberto**; **Plano**; **Retomada**; **Evidências**.

- **Critério**: uma linha iniciada por `- **AC-01** —`, com texto autocontido e valores observáveis (limites, status, código de erro). Sem checkbox.
- **Cenário**: uma linha de tabela iniciada por `| AV-01 |`, com as colunas ID, Ação, Resultado esperado e AC. Sem nome de método.
- Todo critério e cenário é ligado a um teste por `@Tag` (ver [guia de testes](testing.md)). Quando só puder ser provado manualmente, a própria linha leva `manual:` seguido do que fazer, com a justificativa.
- `manual:` e `Revoga:` precisam estar **na mesma linha** do critério ou cenário.

Os critérios e cenários são autocontidos porque o registro fica congelado enquanto a spec pode evoluir.

## 6. Contrato: mudança e divergência

O contrato muda quando é preciso acrescentar ou alterar API, dados, regra, permissão, status ou erro em relação ao texto da spec. Nesse caso:

1. A feature descreve em **Mudança de contrato** o antes, o depois e o motivo. Sem mudança, a seção diz `Nenhuma`.
2. O responsável pelo projeto aprova, e a feature registra `Aprovado por <responsável> em AAAA-MM-DD`.
3. A spec é editada no lugar, sem narrar o histórico, em um commit `docs(spec): <resumo> (feature <slug>)`, **antes** de a feature ficar `pronta`.
4. Se a decisão pedir registro de motivo, crie um ADR (seção 11).

Reabrir o contrato (por exemplo, um erro descoberto durante a implementação) devolve a feature a `proposta`, e o rito se repete.

Quando o **código diverge de uma spec correta**, corrige-se o código; até lá, a divergência fica registrada no status. A spec nunca é ajustada em silêncio para coincidir com o código. Não decida por conta própria o que não foi decidido: registre em **Questões em aberto**.

## 7. Ciclo de feature

`proposta` -> `pronta` -> `em andamento` -> `entregue`, com o estado lateral `bloqueada`.

| Estado | Pasta | Condição |
|---|---|---|
| `proposta` | `open/` | Arquivo criado e linkado no status. |
| `pronta` | `open/` | Nenhuma questão aberta impede implementar ou testar; todo AC é verificável e tem cenário ou `manual:` justificado; mudança de contrato aprovada e já aplicada na spec. |
| `em andamento` | `open/` | Implementação iniciada. |
| `bloqueada` | `open/` | Registra o motivo e o que destrava. |
| `entregue` | `delivered/` | Verificada e registrada (seções 8 e 9). |

Progresso, desvios, próxima ação e bloqueio ficam **somente na feature**. A cada parada, atualize a seção **Retomada**: branch, último commit, critérios já verdes (com comando e resultado), arquivos não commitados, próxima ação e bloqueio.

**Cancelar** uma feature é um único commit que reverte os commits `docs(spec): ... (feature <slug>)` dela (localizáveis com `git log --grep "(feature <slug>)"`), remove ou retagueia os testes, apaga o arquivo e retira o link do status. O motivo vai na mensagem do commit.

## 8. Implementar e verificar

- Os testes recebem as tags dos critérios e cenários que provam.
- Preserve os limites modulares e as regras de segurança de [`AGENTS.md`](../../AGENTS.md).

Para verificar:

1. Commite o código.
2. Suba o Compose.
3. Rode a suíte completa: `mvn -f apps/api/pom.xml test`. Ela é a regressão de tudo o que já foi entregue.
4. Execute também **todos os cenários `manual:` não revogados** dos registros em `docs/features/delivered/`, além dos da própria feature, com a stack completa de pé (ver [guia de testes](testing.md)).

Registre comandos e resultados reais. Teste planejado ou não executado não conta como cobertura.

## 9. Entregar

1. Faça rebase na `main` atual e reexecute a verificação da seção 8. Renumere antes a migração ainda não integrada, se houver colisão (seção 12).
2. Preencha **Evidências**: comando, `Tests run: N` com N maior que zero, commit ou PR verificado, data, resultado por critério e migrações criadas.
3. Remova a seção **Retomada** e troque o cabeçalho para `> Estado: entregue em AAAA-MM-DD`.
4. Mova o arquivo para `docs/features/delivered/` e atualize o status (link em aberto, prioridades, áreas e divergências resolvidas) **no mesmo commit**.
5. Rode `scripts/check-docs.sh`.

- **Sem execução registrada não há entrega.**
- **Sem autorização para commitar**, a feature continua `em andamento`, com a próxima ação anotada na Retomada.
- **Entrega parcial**: o registro entregue contém só os critérios verificados; o restante vira outra feature.
- **Registro retroativo** (`Tipo: retroativa`) segue as mesmas regras: testes tagueados, suíte executada e seção de evidências. Não há isenção.

### Registros entregues

O registro em `delivered/` não é editado, renomeado nem apagado. A única alteração permitida é **acrescentar no fim** uma seção `## Nota de correção (AAAA-MM-DD)`, para erro de registro. Documentos congelados citam features **só pelo slug, nunca por link**.

O índice de entregas é o próprio diretório `delivered/`.

### Mudar comportamento já entregue

- Abra uma **nova feature**.
- A revogação é declarada **na própria linha do critério substituto**: `- **AC-02** — <novo comportamento>. Revoga: <slug>.AC-04`. Para revogar mais de um ID, repita `Revoga: <slug>.<ID>` na mesma linha, inclusive para cenários (`AV-nn`) cuja asserção deixa de valer.
- Remoção sem substituto vira um **critério negativo** (o que deixa de acontecer, de forma observável).
- Asserção que muda de sentido recebe **tag nova**; não reaproveite a tag antiga.
- Se o critério substituto não for entregue, a revogação sai junto com ele.

## 10. Bugs e refatorações

O critério para decidir:

- Se **uma frase já existente da spec justifica a asserção** do teste, é correção: commit `fix:` com teste de regressão, levando a `@Tag` do critério violado, quando houver. Remova a linha de divergência do status, se existir.
- Se é preciso **acrescentar ou alterar** status, erro ou regra, é mudança de contrato, com feature (seção 6).
- Se a correção não terminar na sessão ou exigir migração, abra `docs/features/open/<slug>.md` com `Tipo: correção`.
- **Refatoração sem efeito observável**: só o commit.

## 11. ADRs

- Crie um ADR quando uma decisão de arquitetura precisar de registro do motivo. **Um ADR por decisão reversível.**
- ADR aceito **não é reescrito**. Decisão nova é um ADR novo.
- Só são permitidas duas alterações em um ADR aceito: mudar a linha Status para `Substituído por ADR-NNN` e acrescentar **no fim** uma seção `## Nota de correção (AAAA-MM-DD)`.
- Números de ADR não se repetem.
- ADRs citam features só pelo slug, nunca por link.

## 12. Migrações e trabalho em paralelo

- O número de uma migração Flyway **não é reservado** em spec nem escolhido antecipadamente em plano: decide-se na implementação, olhando `apps/api/src/main/resources/db/migration/`.
- Migração **congelada** é a presente na `main`. A ainda não integrada deve ser renumerada antes do merge, se houver colisão.
- Branches ou worktrees paralelos usam um **banco próprio** (`DB_NAME`); o comando está no [guia de testes](testing.md).

## 13. O status

[`status.md`](../status.md) é curto (cerca de 60 linhas), sem linha de "atualizado em", sem SHA e sem tabela de entregas. Seções:

| Seção | Conteúdo |
|---|---|
| `## Agora` | Prioridades em ordem, só com links. |
| `## Áreas` | Tabela Área, Código (`ausente`, `parcial` ou `completo`) e Spec. |
| `## Em aberto` | Só o link de cada arquivo em `features/open/`. Estado, próxima ação e bloqueio têm dono único na feature. |
| `## Divergências e dívidas conhecidas` | Tabela com ID (slug), o que o código faz e o que a spec diz (ou "sem teste"), fonte e quem resolve. A linha sai quando resolvida. |
| `## Entradas` | Links para este guia, o guia de testes, specs, ADRs, `DOCUMENTACAO.md` e `features/delivered/`. |

## 14. Verificação automática

Antes de concluir qualquer tarefa, rode:

```bash
scripts/check-docs.sh [ref-base]
```

A base de comparação padrão é `git merge-base HEAD main` (ou `HEAD`, se a branch `main` não existir). O script sai com código 0 quando não há falhas, 1 quando há e 2 em erro de uso.

| Falha | O que verifica |
|---|---|
| 1 | Marcadores de andamento em `AGENTS.md`, `README.md`, `DOCUMENTACAO.md`, specs e ADRs; nas specs, também nome de migração e link para features. Os guias ficam fora. |
| 2 | Registro em `delivered/` removido, renomeado ou modificado, salvo nota de correção no fim. Vale em relação à base e em cada commit desde a introdução do script. |
| 3 | Feature de `open/` sem link no status; estado do cabeçalho incompatível com a pasta. |
| 4 | Registro entregue sem `## Evidências` ou sem nenhum critério no formato; critério ou cenário sem `@Tag` em `apps/*/src/test`, salvo `manual:` na linha ou revogação em outro registro entregue. Revogação ainda em `open/` gera apenas aviso. |
| 5 | Tag `<slug>.AC-nn` ou `<slug>.AV-nn` cujo slug não existe em `open/` nem em `delivered/`. |
| 6 | Versão de migração Flyway duplicada; número de ADR duplicado. |

**Avisos** não reprovam, mas pedem resposta: alteração em specs, ADRs ou arquivos estáveis (informe o motivo); teste alterado que carrega tag de registro entregue; linhas de critério fora do formato; `Revoga:` ignorado ou sem alvo; tag com ID que a feature não define.

Como o histórico é verificado, uma violação em `delivered/` já commitada continua sendo apontada mesmo depois de revertida: rode o script antes de commitar.

O CI executa o script em todo PR para a `main` (base: o merge-base com a `main`) e em todo push na `main` (base: o commit anterior ao push); execução vermelha não entra na `main`. Rodá-lo localmente antes de commitar continua valendo.

O script confere forma e rastreio. Ele **não** diz se os testes passam, se são bons ou se a spec corresponde ao código: a prova de execução é a seção Evidências.

## 15. Ao concluir ou interromper

1. Deixe a feature aberta (seção Retomada) ou o registro entregue em dia.
2. Atualize o status se prioridade, área, links em aberto ou divergências mudaram.
3. Rode `scripts/check-docs.sh`.
4. Ao reportar, informe o que mudou, o que foi verificado, o que ficou pendente e a próxima ação.
