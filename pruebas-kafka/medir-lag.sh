#!/usr/bin/env bash
set -euo pipefail
# Uso: bash medir-lag.sh <concurrencia configurada: 1|3> [cantidad]
cd -- "$(dirname -- "$0")"
exec python3 - "$@" <<'PY'
import csv, json, subprocess, sys, time, uuid
from datetime import datetime, timezone
from pathlib import Path

GROUP='mesatech-solicitud-creada'
TOPIC='solicitud-creada'
CMD=['sudo','-n','docker','exec','mesatech-kafka','/opt/kafka/bin/kafka-consumer-groups.sh','--bootstrap-server','localhost:29092','--describe','--group',GROUP]

def utc():
    return datetime.now(timezone.utc).isoformat(timespec='milliseconds').replace('+00:00','Z')

def parse(text):
    rows={}
    for line in text.splitlines():
        a=line.split()
        # Kafka 4.1 incluye GROUP delante de TOPIC; admitir ambos formatos.
        if a and a[0]==GROUP: a=a[1:]
        if len(a)<6 or a[0]!=TOPIC: continue
        try: p, current, end, lag=map(int,a[1:5])
        except ValueError: continue
        if end-current!=lag or lag<0 or p in rows:
            raise RuntimeError('Muestra inconsistente; repetir experimento.')
        rows[p]=(current,end,lag,a[5])
    if set(rows)!={0,1,2}:
        raise RuntimeError('No hay offsets numericos en las tres particiones. Verificar grupo y consumir lote de calentamiento.')
    return rows

if len(sys.argv) not in (2,3) or sys.argv[1] not in ('1','3'):
    sys.exit('Uso: bash medir-lag.sh <1|3> [cantidad]')
c=int(sys.argv[1])
try: n=int(sys.argv[2]) if len(sys.argv)==3 else 300
except ValueError: sys.exit('Cantidad invalida')
if not 3<=n<=3000 or n%3: sys.exit('Cantidad: multiplo de 3 entre 3 y 3000')
out=Path('evidencias') / (f'concurrencia-{c}-'+datetime.now(timezone.utc).strftime('%Y%m%dT%H%M%SZ')+'-'+uuid.uuid4().hex[:6])
out.mkdir(parents=True)
print(f'Evidencia: {out}',flush=True)

def run_cli(extra, path):
    proc=subprocess.run(CMD+extra,capture_output=True,text=True,timeout=30)
    path.write_text(proc.stdout+'\n'+proc.stderr,encoding='utf-8')
    if proc.returncode: raise RuntimeError(f'CLI fallo; revisar {path}')
    return proc.stdout

with (out/'lag.csv').open('w',newline='',encoding='utf-8') as f:
    writer=csv.writer(f)
    writer.writerow(['muestra','fechaUTC','elapsed_s','grupo','topico','particion','CURRENT-OFFSET','LOG-END-OFFSET','lag','consumer_id','lag_total'])
    start=time.monotonic()
    def sample(i):
        raw=run_cli(['--offsets'],out/f'muestra-{i:03d}.txt')
        rows=parse(raw)
        t=time.monotonic()-start
        now=utc(); total=sum(r[2] for r in rows.values())
        for p,(current,end,lag,member) in sorted(rows.items()):
            writer.writerow([i,now,round(t,3),GROUP,TOPIC,p,current,end,lag,member,total])
        f.flush()
        print(f'{now} muestra={i} lag_total={total} '+ ' '.join(f'P{p}={r[2]}' for p,r in sorted(rows.items())),flush=True)
        return t,rows,total,now
    publisher=None
    try:
        run_cli(['--members','--verbose'],out/'asignaciones-antes.txt')
        _,base,base_lag,_=sample(0)
        if base_lag: raise RuntimeError('Lag inicial distinto de cero; esperar que se vacie antes de medir.')
        def check_members(rows):
            ids={r[3] for r in rows.values()}
            if '-' in ids or len(ids)!=c:
                raise RuntimeError(f'Asignacion no coincide con concurrencia {c}; consumidores detectados: {ids}')
        check_members(base)
        expected={p:r[1]+n//3 for p,r in base.items()}
        t_launch=time.monotonic()-start
        launch_utc=utc()
        publisher=subprocess.Popen(['bash','generar-lote.sh',str(n),str(out.resolve())])
        peak=0; peak_sample=None; full_pending=None; first_pending=None; i=0
        deadline=time.monotonic()+max(240,n*0.5+60)
        while time.monotonic()<deadline:
            i+=1
            t,rows,total,now=sample(i)
            if any(rows[p][1]>expected[p] or rows[p][0]<base[p][0] for p in rows):
                raise RuntimeError('Trafico adicional o retroceso de offsets en el topico medido; corrida no comparable.')
            full=all(rows[p][1]==expected[p] for p in rows)
            if total>0 and first_pending is None: first_pending=(t,rows,total)
            if total>peak: peak=total; peak_sample=i
            if full and total>0 and full_pending is None: full_pending=(t,rows,total)
            rc=publisher.poll()
            if rc is not None and rc!=0: raise RuntimeError('El generador fallo; revisar publicacion.log.')
            if full and total==0 and rc==0:
                check_members(rows)
                run_cli(['--members','--verbose'],out/'asignaciones-despues.txt')
                elapsed=t-t_launch
                summary={'concurrencia_configurada':c,'cantidad':n,'por_particion':n//3,'grupo':GROUP,'topico':TOPIC,'inicio_publicacion_utc':launch_utc,'fin_observado_utc':now,'lag_pico_observado':peak,'muestra_pico':peak_sample,'lag_final':0,'segundos_desde_primer_lag_positivo':round(t-first_pending[0],3) if first_pending else None,'segundos_publicacion_a_lag_cero':round(elapsed,3),'tasa_offsets_confirmados_por_s_global':round(n/elapsed,3),'incidente_observado':peak>0,'segundos_drenaje_lote_completo_observado':None,'tasa_drenaje_offsets_por_s':None}
                if full_pending:
                    dt=t-full_pending[0]
                    if dt>0:
                        summary['segundos_drenaje_lote_completo_observado']=round(dt,3)
                        summary['tasa_drenaje_offsets_por_s']=round(full_pending[2]/dt,3)
                (out/'resumen.json').write_text(json.dumps(summary,indent=2)+'\n',encoding='utf-8')
                print(json.dumps(summary,indent=2),flush=True)
                if peak==0: print('No se observo lag positivo. Repetir ambos experimentos con un lote mayor.',flush=True)
                if not full_pending: print('No se observo lote completo con lag positivo; tasa de drenaje no medible con estas muestras.',flush=True)
                break
            time.sleep(1)
        else:
            raise RuntimeError('Tiempo limite sin observar recuperacion completa; conservar las muestras.')
    except (RuntimeError, subprocess.TimeoutExpired, KeyboardInterrupt) as ex:
        print(f'Corrida incompleta: {ex}. Evidencia parcial: {out}',file=sys.stderr)
        sys.exit(1)
    finally:
        if publisher is not None and publisher.poll() is None:
            publisher.terminate()
            print('Publicacion posiblemente parcial. Comprobar offsets antes de repetir.',file=sys.stderr)
PY
