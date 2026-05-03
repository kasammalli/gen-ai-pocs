#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
mvn -q package -DskipTests

cleanup() {
  for pid in $(jobs -p); do kill "$pid" 2>/dev/null || true; done
}
trap cleanup EXIT

JVM_OPTS="${JVM_OPTS:--Xms128m -Xmx256m}"
# Embeddings + LLM on chat-agent require OPENAI_API_KEY in the environment.
java $JVM_OPTS -jar "$ROOT/inventory-service/target/inventory-service-"*.jar &
sleep 2
java $JVM_OPTS -jar "$ROOT/order-service/target/order-service-"*.jar &
sleep 2
java $JVM_OPTS -jar "$ROOT/chat-agent/target/chat-agent-"*.jar &
sleep 2
java $JVM_OPTS -jar "$ROOT/mcp-server/target/mcp-server-"*.jar &
sleep 2

echo "Services:"
echo "  inventory :8081  order :8082  chat :8080  mcp :8083"
echo "For agentic mode set OPENAI_API_KEY before starting."
echo "Press Ctrl+C to stop."
wait
