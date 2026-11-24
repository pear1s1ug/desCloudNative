# Contrato de eventos · Nexus Gaming

Formato de los mensajes que viajan por RabbitMQ (JSON). Productores y consumidores
definen cada uno su propio `record`, con **exactamente estos nombres y tipos de campo**.

Las fechas (`Instant`) viajan como texto ISO-8601 en UTC, por ejemplo `2026-10-17T20:15:00Z`.

---

## 1. UsuarioRegistradoEvent

| | |
|---|---|
| Productor | Usuarios (al crear un perfil nuevo en `sincronizar()`) |
| Exchange | `nexus.direct` (direct) |
| Routing key | `usuario.registrado` |
| Cola | `nexus.notificaciones.queue` |

```java
public record UsuarioRegistradoEvent(
        String azureOid,
        String nombre,
        String email,
        Instant fecha) {}
```

```json
{
  "azureOid": "0cec6a06-200b-487b-b74d-ffd9982ed70a",
  "nombre": "Admin Test",
  "email": "admin.test@tntcarladescloud.onmicrosoft.com",
  "fecha": "2026-10-17T20:15:00Z"
}
```

---

## 2. OrdenCreadaEvent

| | |
|---|---|
| Productor | Productos (`POST /api/ordenes`) |
| Exchange | `nexus.direct` (direct) |
| Routing key | `orden.creada` |
| Cola | `nexus.tickets.queue` |

```java
public record OrdenCreadaEvent(
        Long ordenId,
        String usuarioOid,
        List<Item> items,
        Double total,
        Instant fecha) {

    public record Item(
            Long productoId,
            String nombre,
            Integer cantidad,
            Double precioUnitario) {}
}
```

```json
{
  "ordenId": 15,
  "usuarioOid": "8bf58edc-96b8-42d5-91f0-b1c5030c48a8",
  "items": [
    { "productoId": 1, "nombre": "Teclado 60% Custom Wireless Hotswap", "cantidad": 1, "precioUnitario": 89990.0 }
  ],
  "total": 89990.0,
  "fecha": "2026-10-17T20:15:00Z"
}
```

---

## 3. ProductoEvent

| | |
|---|---|
| Productor | Productos (crear, editar, borrar; stock bajo 5) |
| Exchange | `nexus.topic` (topic) |
| Routing key | `producto.creado` · `producto.actualizado` · `producto.eliminado` · `producto.stock.bajo` |
| Cola | `nexus.inventario.queue` (binding `producto.#`) |

```java
public record ProductoEvent(
        Long productoId,
        String nombre,
        Integer stock,
        String accion,   // CREADO | ACTUALIZADO | ELIMINADO | STOCK_BAJO
        Instant fecha) {}
```

```json
{
  "productoId": 7,
  "nombre": "Mouse de prueba",
  "stock": 2,
  "accion": "STOCK_BAJO",
  "fecha": "2026-10-17T20:15:00Z"
}
```

---

## Probar desde la consola de RabbitMQ

*Exchanges* → elegir el exchange → *Publish message*:

- **Routing key:** la del evento.
- **Properties:** `content_type` = `application/json`.
- **Payload:** el JSON de ejemplo.
---

# Parte 2 · Eventos de streaming (Kafka, Evaluación 3)

RabbitMQ sigue resolviendo **tareas** (cada mensaje lo procesa un solo consumidor y desaparece).
Kafka agrega **hechos de negocio** que quedan retenidos en un log: varios grupos los leen
de forma independiente y se pueden volver a procesar.

| Tópico | Key | Particiones / réplicas | Política | Productor | Consumer groups |
|---|---|---|---|---|---|
| `nexus.ventas.eventos` | `ordenId` | 3 / 3 | `delete`, 7 días | Productos (`POST /api/ordenes`) | `nexus.analitica`, `nexus.notificaciones` |
| `nexus.inventario.eventos` | `productoId` | 3 / 3 | `compact` | Productos (crear, editar, borrar, vender) | `nexus.analitica`, `nexus.notificaciones` |
| `nexus.ventas.eventos.DLT` | igual al original | 3 / 3 | `delete`, 14 días | DefaultErrorHandler | — (revisión manual) |
| `nexus.inventario.eventos.DLT` | igual al original | 3 / 3 | `delete`, 14 días | DefaultErrorHandler | — (revisión manual) |

Todos los tópicos usan `min.insync.replicas=2`; el productor publica con `acks=all` e idempotencia.

Campos comunes:

- `eventoId` (UUID): permite al consumidor descartar duplicados (Kafka entrega *al menos una vez*).
- `version`: versión del contrato, para evolucionarlo sin romper consumidores.
- `fecha`: momento del hecho (ISO-8601 UTC); se usa para las ventanas por minuto.
- Header `tipo-evento`: `VENTA_REGISTRADA` o `INVENTARIO_<TIPO>`, para filtrar en Kafka UI sin abrir el JSON.

## 4. VentaEvent · `nexus.ventas.eventos`

```java
public record VentaEvent(
        String eventoId, int version, String tipo,      // "VENTA_REGISTRADA"
        Long ordenId, String usuarioOid,
        List<Item> items, int unidades, Double total,
        String canal, Instant fecha) {

    public record Item(Long productoId, String nombre, String categoria,
                       Integer cantidad, Double precioUnitario, Double subtotal) {}
}
```

```json
{
  "eventoId": "5f0c7a52-8d1e-4a43-9a0f-0b7d2f1d6c11", "version": 1, "tipo": "VENTA_REGISTRADA",
  "ordenId": 11, "usuarioOid": "c1a8e2f0-0000-4000-8000-00000000c002",
  "items": [ { "productoId": 8, "nombre": "Tarjeta gráfica RTX 5070 12 GB", "categoria": "Componentes",
               "cantidad": 1, "precioUnitario": 699990.0, "subtotal": 699990.0 } ],
  "unidades": 1, "total": 699990.0, "canal": "WEB", "fecha": "2026-11-24T10:17:52Z"
}
```

Por qué cada campo: `categoria` y `subtotal` van en el evento para que la analítica calcule
ventas por categoría y top de productos **sin consultar la base de datos**; `unidades` y `total`
evitan recalcular; `usuarioOid` permite métricas por cliente a futuro.

## 5. InventarioEvent · `nexus.inventario.eventos`

```java
public record InventarioEvent(
        String eventoId, int version,
        TipoMovimiento tipo,                 // ALTA | AJUSTE | VENTA | BAJA
        Long productoId, String nombre, String categoria,
        Integer stockAnterior, Integer stockActual, Integer variacion, Integer stockMinimo,
        String origen,                       // ADMIN | ORDEN#<id>
        Instant fecha) {}
```

```json
{
  "eventoId": "0d6a…", "version": 1, "tipo": "VENTA",
  "productoId": 10, "nombre": "Webcam Full HD 60 fps", "categoria": "Periféricos",
  "stockAnterior": 3, "stockActual": 0, "variacion": -3, "stockMinimo": 5,
  "origen": "ORDEN#10", "fecha": "2026-11-24T10:17:52Z"
}
```

Es una foto del stock **después** del cambio: el último evento de cada `productoId` es el estado
vigente, por eso el tópico se compacta. `stockMinimo` viaja en el evento para que cada consumidor
evalúe la alerta con la misma regla que el productor.

## Errores y DLT

| Caso | Tratamiento |
|---|---|
| JSON que no se puede leer | `ErrorHandlingDeserializer` → DLT sin reintentos (no bloquea la partición) |
| Payload que no cumple el contrato (Bean Validation) | `EventoInvalidoException` → DLT sin reintentos |
| Error transitorio al procesar | 3 reintentos con backoff exponencial (1 s, 2 s, 4 s) → DLT |
| Evento repetido (`eventoId` ya procesado) | Se ignora y se registra en el log |

El DLT conserva la partición original y agrega los headers `kafka_dlt-original-topic`,
`kafka_dlt-original-partition`, `kafka_dlt-original-offset` y `kafka_dlt-exception-*`.
