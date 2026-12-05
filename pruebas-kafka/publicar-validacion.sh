#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"

publicar_par() {
    local topic="$1" key="$2" tipo json
    for tipo in invalido valido; do
        json=$(tr -d '\r\n' < "$topic/$tipo.json")
        printf '%s:%s\n' "$key" "$json"
    done | sudo docker exec -i mesatech-kafka \
        /opt/kafka/bin/kafka-console-producer.sh \
        --bootstrap-server localhost:29092 \
        --topic "$topic" \
        --property parse.key=true \
        --property key.separator=: \
        --sync
    printf 'Envio CLI finalizado: %s (key=%s)\n' "$topic" "$key"
}

publicar_par solicitud-creada 900001
publicar_par solicitud-estado-cambiado 900001
publicar_par prioridad-nombre-cambiado 900003
