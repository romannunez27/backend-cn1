#!/usr/bin/env bash
set -euo pipefail
# Uso: bash generar-lote.sh [cantidad multiplo de 3] [directorio de evidencia]
cd -- "$(dirname -- "$0")"
exec python3 - "$@" <<'PY'
import csv, json, os, subprocess, sys, uuid
from datetime import datetime, timezone
from pathlib import Path

def utc():
    return datetime.now(timezone.utc).isoformat(timespec='milliseconds').replace('+00:00','Z')

def murmur2(data):
    # Algoritmo de Kafka para keys serializadas como UTF-8 (particionador por defecto).
    m, mask = 0x5bd1e995, 0xffffffff
    h = (0x9747b28c ^ len(data)) & mask
    end = len(data) - len(data) % 4
    for i in range(0, end, 4):
        k = int.from_bytes(data[i:i+4], 'little')
        k = (k * m) & mask
        k ^= k >> 24
        k = (k * m) & mask
        h = ((h * m) & mask) ^ k
    if end < len(data):
        h ^= int.from_bytes(data[end:], 'little')
        h = (h * m) & mask
    h ^= h >> 13
    h = (h * m) & mask
    h ^= h >> 15
    return h & mask

if len(sys.argv) > 3:
    sys.exit('Uso: bash generar-lote.sh [cantidad] [directorio]')
try:
    n = int(sys.argv[1]) if len(sys.argv) > 1 else 300
except ValueError:
    sys.exit('Cantidad invalida')
if not 3 <= n <= 3000 or n % 3:
    sys.exit('Cantidad: multiplo de 3 entre 3 y 3000')
out = Path(sys.argv[2]) if len(sys.argv)>2 else Path('evidencias') / ('lote-' + uuid.uuid4().hex[:10])
out.mkdir(parents=True, exist_ok=True)
# No sobrescribir evidencia de una corrida anterior.
if (out/'lote.txt').exists() or (out/'eventos.csv').exists():
    sys.exit('El directorio ya contiene un lote; elija otro.')
keys = [[], [], []]
next_id = 910000000
while min(map(len, keys)) < n//3:
    p = (murmur2(str(next_id).encode('utf-8')) & 0x7fffffff) % 3
    if len(keys[p]) < n//3:
        keys[p].append(next_id)
    next_id += 1
with (out/'lote.txt').open('w', encoding='utf-8') as payload, (out/'eventos.csv').open('w', newline='', encoding='utf-8') as mf:
    w = csv.writer(mf)
    w.writerow(['eventId','fechaEvento','key','particion_esperada','prioridadNombre'])
    for i in range(n//3):
        for p in range(3):
            key = keys[p][i]
            event = {'eventId':str(uuid.uuid4()),'fechaEvento':utc(), 'solicitudId':key, 'prioridadId':900003, 'prioridadNombre':'Alta' if i%2==0 else 'Media'}
            payload.write(str(key)+':'+json.dumps(event,separators=(',',':'))+'\n')
            w.writerow([event['eventId'],event['fechaEvento'],key,p,event['prioridadNombre']])
cmd = ['sudo','-n','docker','exec','-i','mesatech-kafka','/opt/kafka/bin/kafka-console-producer.sh','--bootstrap-server','localhost:29092','--topic','solicitud-creada','--property','parse.key=true','--property','key.separator=:','--sync','--producer-property','acks=all']
print(f'{utc()} Publicando {n} eventos; {n//3} por particion esperada. Evidencia: {out}', flush=True)
with (out/'lote.txt').open('rb') as data, (out/'publicacion.log').open('w', encoding='utf-8') as logs:
    logs.write(f'{utc()} INICIO cantidad={n}\n'); logs.flush()
    try:
        result = subprocess.run(cmd, stdin=data, stdout=logs, stderr=subprocess.STDOUT, timeout=180)
    except subprocess.TimeoutExpired:
        logs.write(f'\n{utc()} TIMEOUT: envio posiblemente parcial\n')
        sys.exit('Tiempo limite de publicacion; revisar publicacion.log y offsets.')
    logs.write(f'\n{utc()} FIN codigo={result.returncode}\n')
if result.returncode:
    sys.exit('Publicacion fallida; revisar publicacion.log. No repetir con el mismo directorio.')
print(f'{utc()} CLI finalizada. Confirmar volumen real mediante offsets y RDS.', flush=True)
PY
