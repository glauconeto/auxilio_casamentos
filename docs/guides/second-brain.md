# Fluxo do second brain

Este guia define como pessoas e agentes usam a documentação para planejar, executar e registrar trabalho neste repositório. O [status do projeto](../status.md) é a porta de entrada; ele não substitui inspeção do código, testes e histórico relevante.

## Antes de começar uma tarefa

1. Leia [`AGENTS.md`](../../AGENTS.md) para as convenções do repositório.
2. Leia o [status](../status.md) para entender prioridades, andamento declarado e bloqueios.
3. Identifique a spec do módulo e os ADRs relacionados. Para trabalho de feature, leia também seu documento em `docs/features/`.
4. Confira o estado real no código, nas migrações e nos testes. Status e specs podem estar desatualizados; confirme antes de tratá-los como fato.
5. Se a tarefa ainda não tiver plano, crie um a partir do [`FEATURE_TEMPLATE.md`](../features/FEATURE_TEMPLATE.md) antes de implementar mudanças que alterem comportamento.

## Preparar uma feature

O plano deve deixar explícitos:

- problema, resultado esperado e limites do escopo;
- documentos e código que dão contexto;
- critérios de aceite verificáveis;
- contrato de API, persistência, permissões, privacidade e dependências entre módulos;
- cenários de teste ligados aos critérios por identificadores estáveis;
- decisões em aberto e evidências esperadas ao concluir.

Não declarar feature pronta para implementação se uma decisão em aberto impede definir comportamento ou testes. Decisões arquiteturais duráveis pertencem a ADRs; decisões locais de contrato ficam na spec da feature/módulo.

## Durante a implementação

- Trate o código e os testes existentes como evidência do comportamento atual; specs e planos descrevem o comportamento esperado.
- Se encontrar divergência, não a esconda: atualize a fonte afetada ou registre a pendência no plano/status.
- Preserve os limites modulares e as regras de segurança do projeto.
- Execute os testes relevantes conforme o [guia de testes](testing.md). Registre comandos e resultados reais; não marque cenários como cobertos apenas por estarem planejados.

## Ao concluir ou interromper

1. Atualize o plano da feature: critérios concluídos, IDs de testes, resultado e evidências (arquivos, migrações ou PR quando houver).
2. Atualize a spec do módulo se o contrato ou comportamento planejado mudou.
3. Atualize ADR apenas quando uma decisão arquitetural precisar ser registrada.
4. Atualize o [status](../status.md) se a prioridade, o estado da área ou os bloqueios mudaram.
5. Ao reportar o trabalho, informe o que mudou, o que foi verificado, o que ficou pendente e o próximo passo registrado.

## Fontes de verdade

| Informação | Fonte principal |
|---|---|
| Visão, escopo de produto e roadmap | [`DOCUMENTACAO.md`](../DOCUMENTACAO.md) |
| Comportamento esperado por módulo | `docs/specs/<modulo>.md` |
| Decisões arquiteturais e motivos | `docs/adr/` |
| Critérios, estado e evidências de uma feature | `docs/features/<feature>.md` |
| Estado resumido e próxima prioridade | [`status.md`](../status.md) |
| Comportamento implementado | Código, migrações e testes correspondentes |

Se fontes divergirem, não deduza silenciosamente qual está correta: confirme a implementação, determine se o contrato esperado mudou e atualize a fonte documental apropriada.
