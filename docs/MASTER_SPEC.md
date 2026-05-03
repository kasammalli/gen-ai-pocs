# Master specification: order-failure-recovery-agent

**Project**: `order-failure-recovery-agent`  
**Version**: 1.2  
**Purpose**: Single source of truth for spec-driven development (behavior, APIs, state, and acceptance criteria). **§3.1** records how the reference codebase maps to the architecture.

---

## 1. Vision and scope

### 1.1 Goals

- When an order hits **payment** or **scheduling** problems, an **agent** follows **retrieved policy** (RAG), calls **domain tools** (orders, payments, inventory, scheduling), and involves the **human** only when needed via **`askCustomer`** with a **wait → resume** lifecycle.
- **Correlation** for persistence uses **only `orderId` (String)** to keep the model simple.

### 1.2 In scope

- Chat-driven agent flow, MCP tool surface, Order and Inventory API contracts as specified, mocked payment behaviour for demos, RAG policy search, state keyed by `orderId`.

### 1.3 Out of scope (unless added later)

- Full PCI production implementation (tokenization strategy is referenced only).
- Microservice implementation details beyond described APIs.
- Multi-order concurrent automation per chat (default assumption: **one active order** per conversation unless extended).

---

## 2. End-to-end flow

```
User (Chat UI)
    → Chat Controller
        → Agent (Embabel — target runtime; see §3.1)
            ↔ State Store (keyed by orderId only)
            → MCP Server (Spring AI)
                → Microservices: Order, Inventory
            → RAG (Policy)
```

### 2.1 Control flow

1. User message → **Chat Controller** → **Agent** starts or continues work for an **`orderId`**.
2. Agent invokes tools via **MCP** as needed.
3. When human input is required, agent calls **`askCustomer(message)`** → **WAIT**: user sees the message; automation pauses until the user replies.
4. User responds → **Chat Controller** → **Agent resumes** with the same **`orderId`** context.
5. Agent continues tool calls until a terminal outcome or next WAIT.

### 2.2 Resume semantics

- **State store** holds continuation data **keyed only by `orderId` (String)** (see §7).
- User reply MUST be applied to the correct order context (same `orderId`).

**Acceptance**: Given a run in WAIT for `orderId` A, a reply MUST resume automation for A only and MUST NOT cross-contaminate another order.

---

## 3. Architecture components

| Component | Responsibility |
|-----------|----------------|
| **Chat UI** | Sends/receives messages; displays agent output and `askCustomer` prompts. |
| **Chat Controller** | Session routing; forwards messages to the agent with **`orderId`** context. |
| **Agent (Embabel)** | **Target:** orchestration, tool calls, suspension at `askCustomer`, resume after user input. Embabel is the named agent runtime in this architecture. |
| **State Store** | Persistence for resume after WAIT; **key = `orderId`** only. |
| **MCP Server (Spring AI)** | Exposes tools; maps to HTTP/APIs for Spring Boot microservices. |
| **Order microservice** | Order aggregate, status, payment fields, lines, scheduling orchestration at order level. |
| **Inventory microservice** | Quantities by item and bucket; allocation; ATP. |
| **RAG (Policy)** | `searchPolicy(query)` returns ranked policy chunks for grounding. |

### 3.1 Agent runtime: Embabel (target) vs reference implementation

The architecture deliberately places **Embabel** in the agent role: it is the intended runtime for **autonomous tool orchestration**, **`askCustomer` WAIT/resume**, and integration with **MCP** and domain services.

The **reference implementation** in this repository uses **Embabel** in **chat-agent**: the **`Ai`** facade (`com.embabel.agent.api.common.Ai`) with **`PromptRunner.generateText`**, **Spring AI `@Tool`** methods on `OrderRecoveryAgentTools` (Embabel documents in-process tools via the same annotation), **OpenAI** via **`embabel-agent-starter-openai`**, and **embedding-backed** policy RAG (`SimpleVectorStore` + `text-embedding-3-small`). This matches the **same behavioural contracts** (tools, `orderId`-scoped state, suspend/resume semantics) as the architecture intent.

| Topic | Embabel (architecture intent) | Reference repo (today) |
|--------|------------------------------|-------------------------|
| Orchestration & tools | Embabel `Ai` / planning + tools | `Ai.withDefaultLlm().withToolObject(…).generateText(…)` + `@Tool` beans → Order/Inventory REST |
| `askCustomer` / WAIT | Human-in-the-loop | `askCustomer` `@Tool` throws → HTTP `waiting` + next message resume |
| Policy RAG | `searchPolicy` grounded retrieval | OpenAI embeddings + `SimpleVectorStore` (`PolicyRagService`); MCP may call `GET /api/policy/search` |

**Build note:** the multi-module POM adds the **Embabel** Maven repository and **Java 21** + **Spring Boot 3.5.x** to align with `embabel-agent` **0.3.5**; configure **`OPENAI_API_KEY`** in the environment (not in committed YAML) for LLM and embeddings in **chat-agent**.

---

## 4. Agent tool set (logical)

| Tool | Purpose |
|------|---------|
| **Order** | Map to Order APIs: `getOrder` → `getOrderStatus`; `changeOrder`; `scheduleOrder`; payment path → `changeOrder` + `validateOrderPayment` per §5–6. |
| **Inventory** | `checkInventory`, `getAvailableToPromise`, `allocateInventory` (or implicit via `scheduleOrder`). |
| **Policy** | `searchPolicy(query)` |
| **Interaction** | `askCustomer(message)` — suspends until user responds |

### 4.1 Reference scenario (canonical integration narrative)

| Step | Action | Expected outcome |
|------|--------|------------------|
| 1 | Load order (`getOrderStatus` / `getOrder`) | Current order snapshot. |
| 2 | Detect payment failure | From order/payment fields (see §6). |
| 3 | `searchPolicy("payment failure handling")` | Policy-grounded guidance. |
| 4 | `askCustomer("provide alternate payment")` | **WAIT**; user provides details. |
| 5 | Update payment via `changeOrder` / details | Payment fields updated. |
| 6 | `validateOrderPayment` | Success → **`payment-authorised`** (mock default). |
| 7 | `scheduleOrder` | May succeed fully, **partially**, or fail per §5.3. |
| 8 | `searchPolicy("inventory unavailable")` | If scheduling fails or partial. |
| 9 | `getAvailableToPromise` | ATP for items/nodes per §8. |
| 10 | `changeOrder` | e.g. new fulfilment node. |
| 11 | `scheduleOrder` again | Toward **`scheduled`** or **`partially-scheduled`**. |
| 12 | Notify customer | **Gap**: add explicit **`notifyCustomer`** tool/event or define equivalent (status change, outbound event, or in-chat only). |

---

## 5. Order microservice

### 5.1 Domain model

- **Order** identified by unique **order number**; **`orderId` in APIs and agent context is this identifier as a `String`**.
- **Status** — allowed values:

  `created` → `payment-authorised` | `payment-authorisation-failed` → `scheduled` | **`partially-scheduled`** → `shipped` → `delivered`

  Exact transitions are constrained by rules below (payment mock, scheduling partiality, shipping gate).

- **Payment details**: includes card-related fields; **mock authorisation** per §6.
- **Order lines**: **line number** unique within order; each line: **itemId**, **quantity**, **fulfilment node** (fix spelling consistently in implementation).

### 5.2 APIs

| API | Description |
|-----|-------------|
| **createOrder** | Accepts JSON with required attributes; creates the order. |
| **changeOrder** | Changes: line **quantities**, **fulfilment node**, **status**, **payment details**. |
| **getOrderStatus** | Returns **status** and **full order details**. |
| **scheduleOrder** | Moves order toward scheduled by allocating inventory (see Inventory); see §5.3 for partial scheduling. |
| **validateOrderPayment** | Authorises payment (mocked); updates status from result. |

### 5.3 `scheduleOrder` and `partially-scheduled`

- **All** schedulable lines succeed → status **`scheduled`** (when other gates satisfied).
- **Only some** lines schedule successfully → status **`partially-scheduled`**.
- **`partially-scheduled`** is **not** shippable until resolved (see §5.4).

Idempotency and second calls to `scheduleOrder` on the same order SHOULD be defined (e.g. attempt **remaining** lines only).

### 5.4 Shipping gate (critical invariant)

**`partially-scheduled` is equivalent to `payment-authorisation-failed` with respect to shipping**: **the order MUST NOT be shipped** from either status.

| Status | Ship allowed? |
|--------|----------------|
| `payment-authorisation-failed` | **No** |
| `partially-scheduled` | **No** |
| `scheduled` (and downstream per policy) | **Yes**, when all other business checks pass |

They remain **distinct** statuses for observability (payment vs scheduling); **equivalence** applies only to the **no-ship** rule until the order reaches an allowed state (e.g. full **`scheduled`** and **`payment-authorised`** as required).

**Acceptance**: Transitions to **`shipped`** MUST be rejected if current status is **`payment-authorisation-failed`** or **`partially-scheduled`**.

---

## 6. Payment authorisation (mocked)

| Rule | Behaviour |
|------|-----------|
| **Default** | Mock returns **success** for **any** payment details (demo). |
| **Demo failure** | **One hard-coded card** (specific PAN/token value TBD at implementation) **always fails** to demonstrate failure paths. |

- Mock implementation lives inside the payment validation path (e.g. **`validateOrderPayment`**), not in the agent.
- On success: transition toward **`payment-authorised`** per your state machine.
- On mock failure: **`payment-authorisation-failed`**.
- **Logging**: no full PAN in logs or agent transcripts; document test card identifier in internal/demo docs only.

---

## 7. State store

- **Primary key**: **`orderId` (String)** only — no required `conversationId` / `runId` for v1.
- **Payload**: Minimum data to resume after **`askCustomer`** (e.g. last prompt, optional runtime checkpoint if Embabel requires it).

**Concurrency**: If multiple operators touch the same `orderId`, define locking or “last write wins” — default assumption document **single writer per order** unless specified.

---

## 8. Inventory microservice

### 8.1 Domain

- Stock by **`itemId`** and **bucket**.
- **Buckets**: `onhand`, `allocated`, `reserved`.

### 8.2 APIs

| API | Description |
|-----|-------------|
| **createInventory** | Create inventory at item + bucket. |
| **updateInventory** | Set quantity at item + bucket. |
| **adjustInventory** | Delta adjust at item + bucket. |
| **allocateInventory** | Move quantity from **`onhand`** to **`allocated`**. |
| **checkInventory** | Return inventory for item + bucket. |
| **getAvailableToPromise** | ATP and delivery date — see §8.3. |

### 8.3 `getAvailableToPromise`

**Mode A — list of item ids**

- **Input**: List of **item ids**.
- **Output**: ATP **for each** `(itemId, fulfilment node)` combination per product rules (schema lists exact fields).

**Mode B — single combination**

- **Input**: **itemId** + **fulfilment node**.
- **Output**: ATP **for that pair** only.

Outputs include **available quantity** (per agreed formula, e.g. net of buckets) and **delivery date** where applicable.

---

## 9. Observability and security

- **Correlation**: Propagate a trace id from Chat Controller through MCP to microservices; **`orderId`** always attached.
- **Logs**: Tool names and **`orderId`**; no sensitive card data.
- **Tenancy**: Ensure **`orderId`** resolves only within the authenticated tenant/session.

---

## 10. Acceptance criteria (summary)

1. **Resume**: After **`askCustomer`**, continuation uses **only** state stored under **`orderId`**.
2. **Payment mock**: Default success; **one** card always fails; statuses updated accordingly.
3. **ATP**: Both bulk (list of items) and single `(item, node)` modes behave as in §8.3.
4. **Scheduling**: Partial line success → **`partially-scheduled`**; full success → **`scheduled`** (per §5.3).
5. **Shipping**: **`partially-scheduled`** and **`payment-authorisation-failed`** both **block** ship until the order reaches policy-compliant releasable states.
6. **Policy**: **`searchPolicy`** results support user-facing guidance with traceability (citations or refs) where feasible.

---

## 11. Open implementation details (non-blocking for architecture)

- Exact **hard-coded failing card** value for the mock.
- **`notifyCustomer`** realization (tool vs event vs chat-only).
- HTTP paths, JSON Schema, and idempotency keys per endpoint.
- Embabel-native checkpoint format vs thin wrapper around **`askCustomer`**.
- Second **`scheduleOrder`** semantics on **`partially-scheduled`** orders (retry remaining lines).

---

## 12. Document history

| Version | Notes |
|---------|--------|
| 1.0 | Initial master spec consolidating chat/agent/MCP flow, Order & Inventory APIs, mock payment, ATP modes, `partially-scheduled`, shipping gate, and `orderId`-only state store. |
| 1.0 (project) | Branded as **order-failure-recovery-agent**; canonical copy under `docs/MASTER_SPEC.md`. |
| 1.1 | **§3.1** clarifies **Embabel** as the architecture agent runtime vs **Spring AI** reference implementation in-repo; diagram §2 references §3.1. |
| 1.2 | **§3.1** updated: reference **chat-agent** uses Embabel **`Ai`** + `@Tool`, OpenAI starter, embedding RAG; build notes (Embabel repo, Java 21). |
