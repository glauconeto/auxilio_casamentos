# Spec — Front-end (Vue 3)

> Diretório: `apps/web`
> Stack: Vue 3 (Composition API + `<script setup>`) · TypeScript · Vite · Pinia · Vue Router 4 · Tailwind CSS · Axios

---

## 1. Estrutura de diretórios

```
apps/web/
  src/
    assets/           # imagens, fontes, ícones estáticos
    components/       # componentes reutilizáveis
      ui/             # componentes base (Button, Input, Badge, Modal…)
      layout/         # AppShell, Sidebar, Navbar, PageHeader
      domain/         # componentes de domínio (GuestCard, BudgetBar…)
    composables/      # useXxx.ts — lógica reutilizável
    layouts/          # layouts de página (DefaultLayout, AuthLayout, PublicLayout)
    pages/            # uma pasta por rota principal
      auth/
      events/
      guests/
      registry/
      vendors/
      budget/
      tasks/
      public/         # RSVP e lista pública
    router/
      index.ts
      guards.ts
    services/         # chamadas HTTP centralizadas (nunca Axios direto em componente)
      auth.service.ts
      events.service.ts
      guests.service.ts
      registry.service.ts
      vendors.service.ts
      budget.service.ts
      tasks.service.ts
    stores/           # Pinia, um por domínio
      useAuthStore.ts
      useEventsStore.ts
      useGuestsStore.ts
      useRegistryStore.ts
      useBudgetStore.ts
      useTasksStore.ts
    types/            # tipos TypeScript (gerados via OpenAPI ou escritos à mão)
      api.ts          # tipos de request/response da API
      domain.ts       # tipos de domínio front-end
    utils/
      format.ts       # formatação de datas, moeda, telefone
      validators.ts   # validações Zod compartilháveis
    http/
      client.ts       # instância Axios configurada
      interceptors.ts # JWT attach + refresh + erro global
    App.vue
    main.ts
  public/
  index.html
  vite.config.ts
  tailwind.config.ts
  tsconfig.json
```

---

## 2. Configuração do cliente HTTP

### `src/http/client.ts`

```ts
import axios from 'axios'

export const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? '/api/v1',
  headers: { 'Content-Type': 'application/json' },
})
```

### `src/http/interceptors.ts`

**Request interceptor**: anexa `Authorization: Bearer <accessToken>` e `X-Request-Id` (UUID gerado).

**Response interceptor**:
- 401 com access token expirado → chama `POST /auth/refresh` automaticamente → repete a requisição original.
- Se refresh também falhar → logout e redireciona para `/login`.
- Outros erros → extrai `error.code` e `error.message` e relança como `ApiError`.

```ts
class ApiError extends Error {
  constructor(
    public code: string,
    message: string,
    public status: number,
    public details?: unknown
  ) { super(message) }
}
```

---

## 3. Stores Pinia

Cada store é responsável por **estado + cache** de um domínio. Chamadas HTTP ficam nos `services/`.

### Padrão de store

```ts
// stores/useEventsStore.ts
export const useEventsStore = defineStore('events', () => {
  const events = ref<Event[]>([])
  const current = ref<Event | null>(null)

  async function fetchAll() { ... }
  async function fetchById(id: string) { ... }
  async function create(data: CreateEventRequest) { ... }

  return { events, current, fetchAll, fetchById, create }
})
```

### Stores e seus domínios

| Store | Estado principal |
|-------|----------------|
| `useAuthStore` | `user`, `accessToken`; métodos `login`, `logout`, `refresh` |
| `useEventsStore` | lista de eventos, evento atual, dashboard |
| `useGuestsStore` | lista de convidados, métricas, grupos |
| `useRegistryStore` | itens da lista de desejos |
| `useBudgetStore` | categorias, despesas, resumo |
| `useTasksStore` | tarefas, métricas |

**Token persistence**: `accessToken` em memória (store Pinia). `refreshToken` em `localStorage` com chave `rt`. Nunca armazenar `accessToken` em `localStorage`.

---

## 4. Roteamento

### Rotas principais

```ts
// router/index.ts
const routes = [
  // Auth
  { path: '/login',    component: () => import('@/pages/auth/LoginPage.vue'),    meta: { layout: 'auth' } },
  { path: '/register', component: () => import('@/pages/auth/RegisterPage.vue'), meta: { layout: 'auth' } },

  // App (requer autenticação)
  { path: '/',         redirect: '/events' },
  { path: '/events',   component: () => import('@/pages/events/EventsPage.vue') },
  {
    path: '/events/:id',
    component: () => import('@/pages/events/EventLayout.vue'),
    children: [
      { path: '',         component: () => import('@/pages/events/DashboardPage.vue') },
      { path: 'guests',   component: () => import('@/pages/guests/GuestsPage.vue') },
      { path: 'registry', component: () => import('@/pages/registry/RegistryPage.vue') },
      { path: 'vendors',  component: () => import('@/pages/vendors/VendorsPage.vue') },
      { path: 'budget',   component: () => import('@/pages/budget/BudgetPage.vue') },
      { path: 'tasks',    component: () => import('@/pages/tasks/TasksPage.vue') },
    ]
  },

  // Público (sem autenticação)
  { path: '/rsvp/:token',      component: () => import('@/pages/public/RsvpPage.vue'),      meta: { layout: 'public' } },
  { path: '/registry/:token',  component: () => import('@/pages/public/PublicRegistryPage.vue'), meta: { layout: 'public' } },
]
```

### Navigation guards (`src/router/guards.ts`)

- Rotas sem `meta.layout: 'auth' | 'public'` exigem autenticação.
- Se não autenticado → redireciona para `/login?redirect=<rota original>`.
- Após login bem-sucedido → redireciona para `redirect` ou `/events`.

---

## 5. Páginas e componentes por módulo

### Auth
- `LoginPage.vue` — form email + senha; link para registro
- `RegisterPage.vue` — form nome + email + senha

### Events
- `EventsPage.vue` — lista de eventos do usuário; botão "Novo evento"
- `EventLayout.vue` — layout com sidebar de navegação do evento
- `DashboardPage.vue` — métricas agregadas: convidados, orçamento, tarefas próximas, alertas

### Guests
- `GuestsPage.vue` — tabela paginada com filtros; ações em linha (editar, enviar convite, ver RSVP)
- `GuestFormModal.vue` — modal de criação/edição
- `ImportGuestsModal.vue` — upload CSV
- `RsvpStatusBadge.vue` — badge de status (PENDING / SENT / VIEWED / RESPONDED)

### Registry
- `RegistryPage.vue` — grid de cards com filtros por status/categoria
- `RegistryItemCard.vue` — card com imagem, preço, status, botão de ação
- `RegistryItemFormModal.vue` — criação/edição de item
- `PublicRegistryPage.vue` — página pública via token; botão "Reservar"

### Vendors
- `VendorsPage.vue` — lista de fornecedores por categoria
- `VendorCard.vue` — card com contratos vinculados
- `VendorFormModal.vue`
- `ContractFormModal.vue`

### Budget
- `BudgetPage.vue` — resumo total + lista de categorias com barra de progresso; aba de despesas
- `BudgetCategoryBar.vue` — barra planejado × realizado com alerta visual se over-budget
- `ExpenseFormModal.vue`
- `ExpenseTable.vue` — tabela paginada com filtros

### Tasks
- `TasksPage.vue` — lista de tarefas com filtros de status/prioridade; kanban simples (TODO / IN_PROGRESS / DONE)
- `TaskCard.vue` — card com prioridade, responsável, data de vencimento, indicador de atraso
- `TaskFormModal.vue`

### RSVP público
- `RsvpPage.vue` — formulário de confirmação de presença (nome, attending, acompanhantes, observações)

---

## 6. Formulários

- **Biblioteca**: VeeValidate + Zod
- Schema Zod definido em `utils/validators.ts` (ou inline no componente se simples)
- Validação no submit e feedback em tempo real (`validateOnInput: true`)

```ts
// Exemplo de schema
const loginSchema = z.object({
  email: z.string().email('E-mail inválido'),
  password: z.string().min(8, 'Mínimo 8 caracteres'),
})
```

---

## 7. Convenções de código

| Item | Convenção |
|------|-----------|
| Componentes | `PascalCase.vue` |
| Composables | `useXxx.ts` |
| Stores | `useXxxStore.ts` |
| Services | `xxx.service.ts` |
| Tipos | `PascalCase` para interfaces; `camelCase` para variáveis |
| Props | `camelCase` em TS; `kebab-case` no template |
| Eventos emitidos | `kebab-case` |
| Evitar | `any`; `Options API`; Axios fora de `services/` |

Todos os componentes usam `<script setup lang="ts">`.

---

## 8. Estilização

- **Base**: Tailwind CSS (utility-first)
- **Componentes base**: shadcn-vue (primeira escolha) ou PrimeVue — decisão em aberto
- **Tema**: variáveis CSS em `:root` para cores primárias do sistema
- **Responsividade**: mobile-first; breakpoints `sm` (640px), `md` (768px), `lg` (1024px)
- **Acessibilidade**: WCAG 2.1 AA — uso de `aria-*` em componentes interativos; contraste mínimo 4.5:1

---

## 9. Variáveis de ambiente

```
VITE_API_BASE_URL=http://localhost:8080/api/v1
VITE_APP_NAME=Auxílio ao Casamento
```

Nunca incluir segredos em variáveis `VITE_*` (expostas no bundle).

---

## 10. Testes

| Tipo | Ferramenta | Alvo |
|------|-----------|------|
| Unitário/componente | Vitest + Vue Test Utils | Componentes, composables, utils |
| Integração | Vitest + MSW (mock service worker) | Stores + services com API mockada |
| E2E | Playwright | Fluxos críticos: login, RSVP, cadastro de convidado, registro de despesa |

Cobertura mínima sugerida: 60% nos services e stores.

### Fluxos E2E obrigatórios (Playwright)
1. Registro → login → criação de evento
2. Cadastro de convidado → envio de link → RSVP público
3. Criação de categoria de orçamento → registro de despesa → verificar over-budget
4. Criação de tarefa → mudança de status

---

## 11. PWA

- Plugin: `vite-plugin-pwa`
- Estratégia de cache: `StaleWhileRevalidate` para assets; `NetworkFirst` para chamadas de API
- Manifesto: ícone, `theme_color`, `display: standalone`
- Offline: exibe aviso; não bloqueia uso (a maioria das features requer conectividade)

---

## 12. Build e scripts

```json
// package.json (scripts)
{
  "dev":     "vite",
  "build":   "vue-tsc && vite build",
  "preview": "vite preview",
  "test":    "vitest run",
  "test:e2e":"playwright test",
  "lint":    "eslint src --ext .vue,.ts",
  "typecheck":"vue-tsc --noEmit"
}
```
