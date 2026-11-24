#!/usr/bin/env bash
# =====================================================================
#  Administración de Kafka por CLI - Nexus Gaming
#  Ejecuta las herramientas oficiales (kafka-topics, kafka-configs,
#  kafka-consumer-groups) dentro del contenedor kafka-1.
#
#  Uso: ./scripts/topicos.sh <comando> [args]
#    estado                         brokers, ensamble ZooKeeper y tópicos
#    crear                          crea los 4 tópicos del sistema (idempotente)
#    describir <topico>             particiones, líder, réplicas e ISR
#    configs <topico>               configuraciones propias del tópico
#    alterar <topico> k=v[,k=v]     cambia configuraciones (ej. retention.ms=86400000)
#    particiones <topico> <n>       aumenta particiones
#    grupos                         lista consumer groups
#    grupo <id>                     offsets, lag y miembros del grupo
#    reset <id> <topico> <earliest|latest>   reposiciona offsets (grupo detenido)
#    subreplicadas                  particiones con ISR incompleto
# =====================================================================
set -euo pipefail

BROKER="kafka-1"
BS="kafka-1:29092,kafka-2:29092,kafka-3:29092"
k() { docker exec "$BROKER" "$@"; }

crear_topico() { # nombre configs
  k kafka-topics --bootstrap-server "$BS" --create --if-not-exists \
    --topic "$1" --partitions 3 --replication-factor 3 \
    $(echo "$2" | tr ',' '\n' | sed 's/^/--config /' | tr '\n' ' ')
}

case "${1:-}" in
  estado)
    echo "== Brokers registrados en ZooKeeper"
    k zookeeper-shell zookeeper-1:2181 ls /brokers/ids 2>/dev/null | tail -1
    echo "== Controlador"
    k zookeeper-shell zookeeper-1:2181 get /controller 2>/dev/null | tail -1
    echo "== Ensamble ZooKeeper"
    for z in 1 2 3; do printf "zookeeper-%s: " "$z"; docker exec "zookeeper-$z" bash -c "echo srvr | nc -w2 localhost 2181 | grep Mode"; done
    echo "== Tópicos"
    k kafka-topics --bootstrap-server "$BS" --list --exclude-internal
    ;;
  crear)
    crear_topico nexus.ventas.eventos "cleanup.policy=delete,retention.ms=604800000,min.insync.replicas=2,compression.type=lz4,segment.ms=86400000"
    crear_topico nexus.inventario.eventos "cleanup.policy=compact,min.compaction.lag.ms=60000,delete.retention.ms=86400000,segment.ms=3600000,min.cleanable.dirty.ratio=0.1,min.insync.replicas=2,compression.type=lz4"
    crear_topico nexus.ventas.eventos.DLT "cleanup.policy=delete,retention.ms=1209600000,min.insync.replicas=2"
    crear_topico nexus.inventario.eventos.DLT "cleanup.policy=delete,retention.ms=1209600000,min.insync.replicas=2"
    ;;
  describir)   k kafka-topics --bootstrap-server "$BS" --describe --topic "$2" ;;
  configs)     k kafka-configs --bootstrap-server "$BS" --entity-type topics --entity-name "$2" --describe ;;
  alterar)     k kafka-configs --bootstrap-server "$BS" --entity-type topics --entity-name "$2" --alter --add-config "$3" ;;
  particiones) k kafka-topics --bootstrap-server "$BS" --alter --topic "$2" --partitions "$3" ;;
  grupos)      k kafka-consumer-groups --bootstrap-server "$BS" --list ;;
  grupo)       k kafka-consumer-groups --bootstrap-server "$BS" --describe --group "$2" --members --verbose 2>/dev/null || true
               k kafka-consumer-groups --bootstrap-server "$BS" --describe --group "$2" ;;
  reset)       k kafka-consumer-groups --bootstrap-server "$BS" --group "$2" --topic "$3" --reset-offsets "--to-$4" --execute ;;
  subreplicadas) k kafka-topics --bootstrap-server "$BS" --describe --under-replicated-partitions ;;
  *) sed -n '2,22p' "$0"; exit 1 ;;
esac
