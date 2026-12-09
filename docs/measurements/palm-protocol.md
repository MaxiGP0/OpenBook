# Protocolo manual de palma - IT-801B

Objetivo: validar el rechazo de palma con lápiz capacitivo pasivo y cerrar la
única compuerta física pendiente.

## Antes de empezar

- App release 1.0.0 instalada.
- Tablet cargada y sin funda que cubra el borde.
- Limpiar la pantalla y las manos.
- Anotar si hay protector de pantalla y qué mano se usa.
- Hacer primero una sesión piloto de 10-15 minutos; no empezar por los 300.

## Calibración del lápiz en OpenBook

Si el lápiz escribe desplazado respecto a la punta (y otras apps también lo
hacen), abrir **Ajustes → Calibración del lápiz**. Tocar los nueve puntos
numerados (cuadrícula 3×3) con el lápiz, en orden y con la inclinación normal de
escritura, y guardar. La corrección es una transformación cuadrática por tablet
y solo afecta al canvas de OpenBook; no cambia el resto del sistema.

Si el error es enorme o cambia según la inclinación, no es un offset estable:
repetir la calibración o probar otro lápiz/protector. Para borrar la corrección,
usar **Borrar calibración** en la misma pantalla.

## Valores en vivo

Abrir **Ajustes → Calibrar** (o **Settings → Calibrate**). La pantalla muestra
`size`, `major`, `minor`, `pressure` y `toolType` del último contacto. Anotar:

| Contacto | size típico | major/minor | pressure | Observación |
| --- | --- | --- | --- | --- |
| Punta del lápiz | | | | |
| Dedo | | | | |
| Palma plana | | | | |
| Borde de la palma | | | | |

## Condiciones

1. Solo lápiz: escribir trazos cortos sin apoyar la mano.
2. Solo palma: apoyar y mover la palma; no debe dibujar.
3. Mixto: escribir con la palma apoyada, como en uso real.
4. Borde de pantalla: escribir cerca de los cuatro bordes.
5. Con/sin protector: repetir la condición mixta con y sin protector.

## Piloto (10-15 min)

Por cada condición anotar:

- intentos de lápiz;
- intentos que empiezan al primer contacto;
- marcas de palma confirmadas (trazos que no debían existir);
- latencia percibida de primera tinta (sí/no aceptable);
- tamaño mostrado para punta y palma.

Si el piloto deja marcas de palma o pierde el primer contacto, no seguir a 300:
primero hay que ajustar umbrales/calibración.

## Protocolo formal

- 300 intentos por condición; 0 fallos en 300 da el límite inferior de 99 %.
- Sesiones de 60-120 minutos, varias sesiones; no una sola de 10 minutos.
- Intento de lápiz: contacto con movimiento mayor al slop.
- Primer contacto: primer pointer down.
- Éxito: el trazo empieza sin reintento.
- Marca de palma: trazo confirmado cuyo contacto de origen es palma según
  ground truth, normalizado por minutos de escritura activa.
- Medir latencia de primera tinta p50/p95 desde `ACTION_DOWN`.
- Criterio de pase: 99 % de primer contacto, <1 marca de palma por 10 minutos,
  p95 de primera tinta ≤16.6 ms y ≥60 minutos de muestra.

## Hoja de resultados

| Fecha | Sesión | Condición | Mano | Protector | Intentos | Fallos 1.er contacto | Marcas palma | Minutos activos | size lápiz | size palma | Notas |
| --- | --- | --- | --- | --- | ---: | ---: | ---: | ---: | --- | --- | --- |
| | | Solo lápiz | | | | | | | | | |
| | | Solo palma | | | | | | | | | |
| | | Mixto | | | | | | | | | |
| | | Borde | | | | | | | | | |
| | | Mixto con protector | | | | | | | | | |
| | | Mixto sin protector | | | | | | | | | |

Enviar: esta tabla, tamaños representativos de punta/palma, número de marcas de
palma y cualquier trazo perdido o reintento. Si se necesita el CSV por contacto,
la app todavía no lo persiste desde la pantalla de calibración; hay que añadir
ese registro antes del protocolo formal.
