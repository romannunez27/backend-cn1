# MesaTech EP3 — experimento de consumer lag

Copiar estos dos scripts a la carpeta existente `pruebas-kafka/` sin borrar los seis JSON ni `publicar-validacion.sh`. No ejecutar hasta desplegar y comprobar los tres consumidores y sus RDS.

## Requisitos y preparación
- EC2 de Kafka, Bash, Python 3 (solo biblioteca estándar), Docker, acceso sudo. Contenedor `mesatech-kafka`, broker interno `localhost:29092`, tópico `solicitud-creada` con exactamente 3 particiones, grupo `mesatech-solicitud-creada`.
- En la EC2 Kafka: `python3 --version` y `sudo -v` (autoriza sudo antes de enviar datos por stdin). Si la autorización expira, volver a ejecutar `sudo -v`.
- Usar solo datos ficticios de evaluación: los eventos CLI insertarán resultados de seguimiento, no solicitudes reales. No ejecutar contra producción real. No borrar datos, tópicos ni reiniciar offsets.
- Durante cada corrida evitar publicaciones ajenas en `solicitud-creada`; los otros dos tópicos deben seguir operativos. Realizar y documentar operaciones válidas en ambos otros tópicos mientras haya lag. Los scripts no simulan esas operaciones ni demuestran por sí solos la continuidad de la aplicación.
- Si aún no hay offsets confirmados en las tres particiones, hacer calentamiento una vez: `bash generar-lote.sh 3`. Esperar a que se procese y revisar logs/RDS. Para medir, el grupo debe estar estable con lag 0 en las tres particiones.

## Corrida A
En orders, configurar `KAFKA_CONCURRENCY_SOLICITUD_CREADA=1`, `KAFKA_DELAY_SOLICITUD_CREADA_MS=200` y `KAFKA_CONCURRENCY=3`. Recrear el contenedor de orders con el compose correspondiente (reiniciar no recarga las variables del archivo `.env`). Mantener `KAFKA_CONCURRENCY=3` en catalog. Esperar la asignación estable.
En EC2 Kafka, dentro de `pruebas-kafka`: 

```bash
sudo -v
bash medir-lag.sh 1 300
```

No lanzar `generar-lote.sh` por separado durante la medición: `medir-lag.sh` ya lo invoca automáticamente tras capturar la línea base. El argumento 1 etiqueta la corrida y comprueba las asignaciones; no modifica la concurrencia de Java.

## Corrida B
Cambiar únicamente `KAFKA_CONCURRENCY_SOLICITUD_CREADA=3` en orders; conservar retraso 200 y concurrencia de los otros tópicos. Recrear orders entre corridas, esperar lag 0 y asignación estable. Luego:

```bash
sudo -v
bash medir-lag.sh 3 300
```

Tras ambas corridas, restaurar `KAFKA_DELAY_SOLICITUD_CREADA_MS=0` y concurrencia 3; recrear orders y verificar. Usar los mismos valores de volumen y retraso en ambas corridas. Si el lag no se observa, repetir ambas con un lote mayor (p. ej. 600, siempre múltiplo de 3). Con retraso artificial alto y volumen grande revisar max.poll.interval.ms/max.poll.records antes de cambiar la prueba.

## Evidencias
Cada corrida genera un directorio único en `evidencias/`: `lag.csv` (UTC, CURRENT-OFFSET, LOG-END-OFFSET, lag, miembro, total por muestra), archivos de salida CLI sin modificar, asignaciones antes y después, `eventos.csv` (UUID, key y partición esperada), `lote.txt`, `publicacion.log`, `resumen.json`.

El generador selecciona keys numéricas distintas mediante murmur2 de Kafka, con distribución esperada idéntica en las 3 particiones para cada lote de igual tamaño. El medidor exige que los offsets finales de cada partición aumenten exactamente N/3. No confundir los offsets confirmados con filas guardadas: contrastar los UUID del manifiesto con RDS y los logs de consumo. No sumar la columna lag_total de las tres filas de una misma muestra: ese total ya se repite en cada fila.

La tasa global es N dividido por el intervalo entre el lanzamiento del productor y la primera muestra final con lag cero y publicación terminada. Incluye publicación y latencia de observación. La tasa de drenaje es lag de la primera muestra que contiene el lote completo pendiente, dividido por el intervalo hasta la muestra final; se omite si no existe tal muestra. La resolución temporal depende del tiempo que demora el CLI más una pausa de un segundo. El pico es observado, no necesariamente el máximo real. Un lag cero no prueba persistencia ni éxito de negocio. Guardar los logs reales y consultar por eventId para demostrarlo.

Si falla una corrida, puede haber publicación parcial. Guardar evidencia, esperar lag cero y comprobar RDS antes de repetir; no ejecutar a ciegas. Los scripts no cambian configuración de Kafka, offsets ni grupos. Se validó su sintaxis y se probó con un CLI simulado, no en AWS.
