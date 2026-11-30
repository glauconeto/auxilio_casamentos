# Spec — Front-end (React 18)

> Diretório: `apps/web`
> Stack: React 18 · TypeScript · Vite · Zustand · TanStack Query · TanStack Router · Tailwind CSS · shadcn/ui · Framer Motion · Axios

---

## 1. Estrutura de diretórios

```
apps/web/
  src/
    assets/           # imagens, fontes, ícones estáticos
    components/       # componentes reutilizáveis
      ui/             # componentes base (Button, Input, Badge, Modal…) — shadcn/ui
      layout/         # AppShell, Sidebar, Navbar, PageHeader
      domain/         # componentes de domínio (GuestCard, BudgetBar…)
    hooks/            # useXxx.ts — lógica reutilizável (custom hooks)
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
      index.tsx
      guards.tsx
    services/         # chamadas HTTP centralizadas (nunca Axios direto em componente)
      auth.service.ts
      events.service.ts
      guests.service.ts
      registry.service.ts
      vendors.service.ts
      budget.service.ts
      tasks.service.ts
    stores/           # Zustand, um por domínio
      useAuthStore.ts
      useEventsStore.ts
    types/            # tipos TypeScript (gerados via OpenAPI ou escritos à mão)
      api.ts          # tipos de request/response da API
      domain.ts       # tipos de domínio front-end
    utils/
      format.ts       # formatação de datas, moeda, telefone
      validators.ts   # schemas Zod reutilizáveis
    http/
      client.ts       # instância Axios configurada
      interceptors.ts # JWT attach + refresh + erro global
    App.tsx
    main.tsx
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

## 3. Estado

### Zustand — estado global de UI e autenticação

Usado apenas para estado que precisa sobreviver entre navegações e não é "dado do servidor":

```ts
// stores/useAuthStore.ts
interface AuthState {
  user: UserSummary | null
  accessToken: string | null
  setTokens: (access: string, refresh: string) => void
  logout: () => void
}
export const useAuthStore = create<AuthState>()(...)
```

**Token persistence**: `accessToken` em memória (store Zustand). `refreshToken` em `localStorage` com chave `rt`. Nunca armazenar `accessToken` em `localStorage`.

### TanStack Query — estado de servidor

Toda listagem, detalhe e mutação de dados da API passa por TanStack Query. Não duplicar estado do servidor no Zustand.

```ts
// Exemplo de query de convidados
export function useGuests(eventId: string, filters: GuestFilters) {
  return useQuery({
    queryKey: ['guests', eventId, filters],
    queryFn: () => guestsService.list(eventId, filters),
  })
}

// Mutação
export function useCreateGuest(eventId: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (data: CreateGuestRequest) => guestsService.create(eventId, data),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['guests', eventId] }),
  })
}
```

Queries customizadas ficam em `hooks/` por domínio: `useGuests.ts`, `useBudget.ts`, etc.

---

## 4. Roteamento (TanStack Router)

```tsx
// router/index.tsx
const router = createRouter({
  routeTree: rootRoute.addChildren([
    // Auth (sem layout principal)
    loginRoute,
    registerRoute,

    // App (requer autenticação — guard no loader)
    dashboardRoute,           // /events/:id
    guestsRoute,              // /events/:id/guests
    registryRoute,            // /events/:id/registry
    vendorsRoute,             // /events/:id/vendors
    budgetRoute,              // /events/:id/budget
    tasksRoute,               // /events/:id/tasks

    // Público
    rsvpRoute,                // /rsvp/:token
    publicRegistryRoute,      // /registry/:token
  ])
})
```

**Guards**: implementados via `beforeLoad` em cada rota protegida. Se não autenticado → redirect para `/login?redirect=<rota>`.

---

## 5. Animações (Framer Motion)

Padrões de uso:

```tsx
// Entrada de cards em lista
<motion.div
  initial={{ opacity: 0, y: 12 }}
  animate={{ opacity: 1, y: 0 }}
  transition={{ duration: 0.2 }}
>
  <GuestCard guest={guest} />
</motion.div>

// Animação de layout (reordenação de itens)
<AnimatePresence>
  {items.map(item => (
    <motion.div key={item.id} layout exit={{ opacity: 0, scale: 0.95 }}>
      ...
    </motion.div>
  ))}
</AnimatePresence>

// Transições de página
<motion.div
  key={location.pathname}
  initial={{ opacity: 0 }}
  animate={{ opacity: 1 }}
  exit={{ opacity: 0 }}
  transition={{ duration: 0.15 }}
>
  <Outlet />
</motion.div>
```

Regras:
- Duração máxima de animação de UI: 300ms (acima disso parece lento).
- Não animar elementos que o usuário interage frequentemente (inputs, checkboxes).
- Respeitar `prefers-reduced-motion` via `useReducedMotion()` do Framer Motion.

---

## 6. Páginas e componentes por módulo

### Auth
- `LoginPage.tsx` — form e-mail + senha
- `RegisterPage.tsx` — form nome + e-mail + senha

### Events
- `EventsPage.tsx` — grid de eventos; botão "Novo evento"
- `EventLayout.tsx` — sidebar de navegação do evento
- `DashboardPage.tsx` — métricas: convidados, orçamento, tarefas próximas, alertas

### Guests
- `GuestsPage.tsx` — tabela paginada com filtros; ações em linha
- `GuestFormModal.tsx` — criação/edição
- `ImportGuestsModal.tsx` — upload CSV
- `RsvpStatusBadge.tsx` — badge de status

### Registry
- `RegistryPage.tsx` — grid de cards
- `RegistryItemCard.tsx` — imagem, preço, status, botão reservar/editar
- `RegistryItemFormModal.tsx`
- `PublicRegistryPage.tsx` — página pública via token

### Vendors
- `VendorsPage.tsx` — lista por categoria
- `VendorCard.tsx` — com contratos vinculados
- `VendorFormModal.tsx`
- `ContractFormModal.tsx`

### Budget
- `BudgetPage.tsx` — resumo + categorias (aba) + despesas (aba)
- `BudgetCategoryBar.tsx` — barra planejado × realizado; alerta visual se over-budget
- `ExpenseFormModal.tsx`
- `ExpenseTable.tsx`

### Tasks
- `TasksPage.tsx` — kanban simples (TODO / IN_PROGRESS / DONE) + lista com filtros
- `TaskCard.tsx` — prioridade, responsável, data, indicador de atraso
- `TaskFormModal.tsx`

### RSVP público
- `RsvpPage.tsx` — confirmação de presença sem autenticação

---

## 7. Formulários

- **Biblioteca**: React Hook Form + Zod
- Schema Zod em `utils/validators.ts` ou inline se simples
- `resolver: zodResolver(schema)` no `useForm`

```ts
const loginSchema = z.object({
  email: z.string().email('E-mail inválido'),
  password: z.string().min(8, 'Mínimo 8 caracteres'),
})

const { register, handleSubmit, formState: { errors } } = useForm({
  resolver: zodResolver(loginSchema),
})
```

---

## 8. Convenções de código

| Item | Convenção |
|------|-----------|
| Componentes | `PascalCase.tsx` |
| Hooks customizados | `useXxx.ts` |
| Stores Zustand | `useXxxStore.ts` |
| Services | `xxx.service.ts` |
| Tipos | `PascalCase` para interfaces |
| Props | definidas em `interface XxxProps` acima do componente |
| Eventos | handlers nomeados `handleXxx` |
| Evitar | `any`; class components; Axios fora de `services/` |

---

## 9. Estilização

- **Base**: Tailwind CSS (utility-first)
- **Componentes**: shadcn/ui — copia os componentes para `src/components/ui/`, sem dependência de versão
- **Tema**: variáveis CSS em `:root` via `shadcn/ui` (cores, radius)
- **Responsividade**: mobile-first; breakpoints `sm` (640px), `md` (768px), `lg` (1024px)
- **Acessibilidade**: WCAG 2.1 AA — uso de `aria-*` em componentes interativos; contraste mínimo 4.5:1

---

## 10. Variáveis de ambiente

```
VITE_API_BASE_URL=http://localhost:8080/api/v1
VITE_APP_NAME=Auxílio ao Casamento
```

Nunca incluir segredos em variáveis `VITE_*` (expostas no bundle).

---

## 11. Testes

| Tipo | Ferramenta | Alvo |
|------|-----------|------|
| Unitário/componente | Vitest + Testing Library | Componentes, hooks, utils |
| Integração | Vitest + MSW (mock service worker) | Hooks de query + services com API mockada |
| E2E | Playwright | Fluxos críticos |

Cobertura mínima sugerida: 60% nos services e hooks de query.

### Fluxos E2E obrigatórios (Playwright)
1. Registro → login → criação de evento
2. Cadastro de convidado → envio de link → RSVP público
3. Criação de categoria de orçamento → registro de despesa → verificar over-budget
4. Criação de tarefa → mudança de status

---

## 12. PWA

- Plugin: `vite-plugin-pwa`
- Estratégia de cache: `StaleWhileRevalidate` para assets; `NetworkFirst` para chamadas de API
- Manifesto: ícone, `theme_color`, `display: standalone`
- Offline: exibe aviso; não bloqueia uso (a maioria das features requer conectividade)

---

## 13. Mobile futuro (React Native / Expo)

A escolha de React viabiliza reaproveitamento direto:
- **Lógica de negócio**: hooks customizados e services são framework-agnostic — portáveis sem alteração
- **Tipos**: `types/api.ts` e `types/domain.ts` compartilhados via `packages/shared`
- **Validações Zod**: idênticas no web e no mobile
- O que **não** reaproveitável: componentes JSX (precisam de versão React Native), Tailwind (substituído por StyleSheet ou NativeWind)

---

## 14. Build e scripts

```json
{
  "dev":      "vite",
  "build":    "tsc && vite build",
  "preview":  "vite preview",
  "test":     "vitest run",
  "test:e2e": "playwright test",
  "lint":     "eslint src --ext .tsx,.ts",
  "typecheck":"tsc --noEmit"
}
```
