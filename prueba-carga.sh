#!/usr/bin/env bash
set -euo pipefail

# Ubicarse automaticamente junto al Docker Compose
cd "$(dirname "${BASH_SOURCE[0]}")"

BOOTSTRAP="kafka:29092"
TOPIC="emergencias-carga"

echo "Verificando conexion con Kafka..."

docker compose exec -T kafka kafka-topics \
  --bootstrap-server "$BOOTSTRAP" \
  --list

echo "Creando topic para pruebas de carga..."

docker compose exec -T kafka kafka-topics \
  --bootstrap-server "$BOOTSTRAP" \
  --create \
  --if-not-exists \
  --topic "$TOPIC" \
  --partitions 3 \
  --replication-factor 1

echo "Configurando retencion de 24 horas..."

docker compose exec -T kafka kafka-configs \
  --bootstrap-server "$BOOTSTRAP" \
  --entity-type topics \
  --entity-name "$TOPIC" \
  --alter \
  --add-config "retention.ms=86400000,cleanup.policy=delete"

echo ""
echo "========================================"
echo "PRUEBA A - Configuracion base"
echo "========================================"

docker compose exec -T kafka kafka-producer-perf-test \
  --topic "$TOPIC" \
  --num-records 5000 \
  --record-size 200 \
  --throughput 1000 \
  --producer-props \
  bootstrap.servers="$BOOTSTRAP" \
  acks=all \
  batch.size=16384 \
  linger.ms=0 \
  buffer.memory=33554432

echo ""
echo "========================================"
echo "PRUEBA B - Configuracion alternativa"
echo "========================================"

docker compose exec -T kafka kafka-producer-perf-test \
  --topic "$TOPIC" \
  --num-records 5000 \
  --record-size 200 \
  --throughput 1000 \
  --producer-props \
  bootstrap.servers="$BOOTSTRAP" \
  acks=all \
  batch.size=65536 \
  linger.ms=20 \
  buffer.memory=33554432

echo ""
echo "========================================"
echo "PRUEBAS FINALIZADAS"
echo "Comparar throughput y latencia."
echo "Revisar Kafka UI: http://localhost:8082"
echo "========================================"