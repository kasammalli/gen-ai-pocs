# order-failure-recovery-agent

Implementation of the **order failure recovery** stack from [`docs/MASTER_SPEC.md`](docs/MASTER_SPEC.md): **MongoDB-backed** inventory and order services, an **MCP** server (Spring AI), and a **chat agent** with order-scoped state. The chat agent uses [**Embabel**](https://docs.embabel.com/) **`Ai`** (`generateText` + `withToolObject`) with Spring AI **`@Tool`** methods, **OpenAI** via **`embabel-agent-starter-openai`**, and **OpenAI embeddings** + **`SimpleVectorStore`** for semantic policy RAG.

## Modules

| Module | Port | Role |
|--------|------|------|
| `policy-content` | — | JAR of policy text files (`policy/*.txt`) embedded into chat-agent at build time |
| `inventory-service` | 8081 | Stock by item, fulfilment node, bucket (`onhand`, `allocated`, `reserved`); ATP |
| `order-service` | 8082 | Orders, mock payment (`4000000000000341` always declines), `scheduleOrder`, `partially-scheduled` |
| `chat-agent` | 8080 | **`POST /api/chat`**, **`GET /api/policy/search?q=`**; bundled UI at **`/`** (static). Embabel **`Ai`** + tools when OpenAI is configured (see below). |
| `mcp-server` | 8083 | MCP (SSE) tools → Order + Inventory REST; **`searchPolicy`** can proxy chat-agent (`policy.chat-agent-base-url`) for the same embeddings |

## Prerequisites

- **Java 21** (see root `pom.xml`). The parent POM declares the **Embabel** Maven repository (`repo.embabel.com`) for `com.embabel.agent` artifacts.
- **MongoDB** on `localhost:27017` (or set **`ORDER_SERVICE_MONGODB_URI`** / **`INVENTORY_SERVICE_MONGODB_URI`** in the environment—see each service’s `application.yml`).
- **OpenAI (optional):** for autonomous tool use and embedding RAG in **chat-agent**, set the **`OPENAI_API_KEY`** environment variable before starting chat-agent. Do not put API keys in YAML committed to git; use env vars or a local, gitignored `application-local.yml` (see [Configuration](#configuration)).

## Configuration

| Variable | Where | Purpose |
|----------|--------|---------|
| **`OPENAI_API_KEY`** | Shell, CI, or container env | Spring AI + Embabel OpenAI access in **chat-agent** (`spring.ai.openai.api-key` resolves from this). |
| **`ORDER_SERVICE_MONGODB_URI`** | Optional | Overrides default Mongo URL for **order-service**. |
| **`INVENTORY_SERVICE_MONGODB_URI`** | Optional | Overrides default Mongo URL for **inventory-service**. |

A template without secrets is in [`.env.example`](.env.example). Copy to `.env` for local tooling if you use dotenv loaders; otherwise run `export OPENAI_API_KEY=...` in your shell.

## Agentic AI (Embabel + OpenAI LLM + embeddings)

1. **chat-agent** loads policy chunks from `policy-content`, builds **`SimpleVectorStore`** with **`text-embedding-3-small`**, and exposes **`OrderRecoveryAgentTools`** (Spring AI **`@Tool`**) to Embabel via **`Ai.withToolObject(tools)`**.
2. **`POST /api/chat`** uses **`EmbabelOrderRecoveryService`** when an **`Ai`** bean is present (requires a valid **`OPENAI_API_KEY`**); otherwise it falls back to the **scripted** `RecoveryChatService`.
3. **`searchPolicy`** uses embedding similarity first; if the vector store is absent, it falls back to keyword **`EmbeddedPolicy`**.
4. **MCP** `searchPolicy` can call **`http://localhost:8080/api/policy/search`** via `policy.chat-agent-base-url` (default in `mcp-server`). Clear it to use MCP’s local **`PolicyCatalog`** only.

Chat / embedding models are configured under **`spring.ai.openai`** in `chat-agent` (defaults: **`gpt-4o-mini`**, **`text-embedding-3-small`**).

**Note:** **chat-agent** calls **order-service** and **inventory-service** REST directly (`services.*-base-url`); it does not route those calls through the MCP server. MCP is an alternate tool surface for the same backends.

## Build

From the **gen-ai-pocs** repository root, this project lives in the `order-failure-recovery-agent/` directory:

```bash
cd order-failure-recovery-agent
mvn package -DskipTests
```

## Run everything locally

Run these commands **from** `order-failure-recovery-agent/` (the directory that contains this `README.md`).

Recommended order: **MongoDB → Inventory → Order → Chat → MCP** so services can persist data and MCP can reach the policy API.

```bash
export OPENAI_API_KEY="your-key-here"   # optional; omit for scripted chat only (no Embabel Ai)

mvn -pl inventory-service spring-boot:run
mvn -pl order-service spring-boot:run
mvn -pl chat-agent spring-boot:run
mvn -pl mcp-server spring-boot:run
```

Or use **`./scripts/run-local.sh`** after `package` (starts chat before MCP).

## Web UI

With **chat-agent** running, open **`http://localhost:8080/`** for a simple browser UI (order id, message, session saved in `localStorage`).

## MCP transport

- SSE defaults (Spring AI): **`http://localhost:8083/sse`** (see `spring.ai.mcp.server` in that module).

## Demo API calls

**1.** Inventory is auto-seeded for `SKU-1` / `SKU-2` at `EAST-DC` / `WEST-DC` when the inventory database is empty.

**2.** Create an order:

```bash
curl -s -X POST http://localhost:8082/api/orders \
  -H 'Content-Type: application/json' \
  -d '{
    "orderId": "ORD-DEMO-1",
    "status": "created",
    "cardNumber": "4242424242424242",
    "lines": [
      {"lineNumber":1,"itemId":"SKU-1","quantity":1,"fulfilmentNode":"WEST-DC"},
      {"lineNumber":2,"itemId":"SKU-1","quantity":50,"fulfilmentNode":"WEST-DC"}
    ]
  }'
```

**3.** Chat (set **`OPENAI_API_KEY`** first if you want Embabel **`Ai`** tool loops; otherwise the scripted path runs):

```bash
curl -s -X POST http://localhost:8080/api/chat \
  -H 'Content-Type: application/json' \
  -d '{"orderId":"ORD-DEMO-1","message":"Recover this order: check policy, payment, and scheduling."}'
```

**4.** Policy RAG only:

```bash
curl -s 'http://localhost:8080/api/policy/search?q=partially-scheduled%20shipping'
```

**5.** Payment decline demo: create the order with PAN **`4000000000000341`**, chat until the agent asks for a card, then send **`4242424242424242`** in the next message.

## Specification

- **[docs/MASTER_SPEC.md](docs/MASTER_SPEC.md)**

## Notes

- **Shipping guard**: `payment-authorisation-failed` and `partially-scheduled` reject transition to `shipped` via `changeOrder`.
- **Payment mock**: any PAN except **`4000000000000341`** authorises.
- Without **`OPENAI_API_KEY`**, Embabel/OpenAI does not activate **`Ai`**; behaviour matches the **scripted** recovery path only.
