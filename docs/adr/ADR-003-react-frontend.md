# ADR-003 — React 18 como framework front-end

**Data**: 2026-11-30
**Status**: Aceito (substitui decisão inicial de Vue 3)

---

## Contexto

O front-end precisa de um framework JavaScript moderno com suporte a TypeScript, estado de servidor eficiente, animações ricas e um caminho viável para app mobile no futuro.

As opções consideradas foram:

1. **Vue 3** (Composition API) — considerada inicialmente por interesse de aprendizado.
2. **React 18** — framework já utilizado pela equipe no trabalho diário.

## Decisão

Adotar **React 18** com TypeScript.

## Motivação

- A equipe usa React profissionalmente no dia a dia; a curva de aprendizado de Vue durante o desenvolvimento do produto seria um custo desnecessário.
- **Framer Motion** não tem equivalente direto em Vue — é a biblioteca mais madura para animações declarativas, gestos e layout transitions em React.
- **React Native / Expo** permite reaproveitar hooks, services e tipos diretamente do projeto web quando o app mobile for desenvolvido. Vue não tem esse caminho.
- O ecossistema React (TanStack Query, TanStack Router, React Hook Form, shadcn/ui) cobre todas as necessidades do projeto sem lacunas.
- A API REST é completamente agnóstica ao framework do front — a troca não gerou nenhuma mudança no back-end.

## Consequências

- Stack front-end: React 18 + Vite + TypeScript + Zustand + TanStack Query + React Hook Form + Zod + Tailwind CSS + shadcn/ui + Framer Motion.
- Componentes em `PascalCase.tsx`; hooks customizados em `useXxx.ts`.
- Mobile futuro: React Native / Expo, com reaproveitamento de lógica de hooks e tipos de `packages/shared`.
- Vue 3 descartado; a decisão pode ser revisitada apenas se a equipe mudar radicalmente de composição.
