# Mis Turnos

App Android para llevar tus turnos de trabajo. Lee el PDF semanal de horarios de tu empresa, buscas tu nombre en la lista y te dice cuándo entras, cuándo sales, con quién coincides, cuántas horas llevas y cuánto deberías cobrar.

Está pensada para quien recibe cada semana un PDF con los horarios de toda la plantilla y tiene turnos que cambian: cierres, turnos partidos, fines de semana y horas complementarias.

- **Sin registro.** Abres la app y eliges quién eres.
- **Los PDF se leen en el móvil** y no se envían a ningún sitio.
- **También sirve sin PDF**, poniendo los turnos a mano.
- **Se puede compartir** con otro móvil, que solo mira.

## Índice

- [Primeros pasos](#primeros-pasos)
- [Qué PDF lee](#qué-pdf-lee)
- [Las pantallas](#las-pantallas)
- [Añadir y cambiar turnos](#añadir-y-cambiar-turnos)
- [Configurar el sueldo](#configurar-el-sueldo)
- [Compartir con otro móvil](#compartir-con-otro-móvil)
- [Ajustes](#ajustes)
- [Privacidad](#privacidad)
- [Límites](#límites)
- [Instalar y compilar](#instalar-y-compilar)

## Primeros pasos

1. **Añade tu horario.** Toca «Elegir PDF», o comparte el PDF con «Mis turnos» desde WhatsApp u otra app. Si no tienes PDF, toca «Ponerlos a mano».
2. **Elige quién eres** en la lista de nombres del PDF. La app lo recuerda para los siguientes.
3. **Revisa los turnos** que ha leído y toca «Guardar mis turnos».

Cada semana basta con añadir el PDF nuevo. Si solo quieres curiosear, «Probar con un ejemplo» carga turnos inventados.

## Qué PDF lee

La app distingue sola si le das un horario o una nómina. En los dos casos el PDF tiene que llevar texto que se pueda seleccionar: no lee fotos ni documentos escaneados.

### Horario semanal

Una tabla con una persona por fila y un día por columna. Este ejemplo es inventado:

| | lun 14 dic 2026 | mar 15 dic 2026 | mié 16 dic 2026 | … |
| --- | --- | --- | --- | --- |
| **ANA EJEMPLO** | 09:00-15:00 | Libre | 14:00-18:00 20:00-23:00 | … |
| **LEO EJEMPLO** | Vacaciones | 20:00-01:30 | No asignado | … |

- **Cabecera:** el día de la semana y la fecha completa con el año, como `lun 14 dic 2026`. Tiene que haber al menos dos días.
- **Nombres:** en mayúsculas, a la izquierda y alineados entre sí. Pueden ocupar varias líneas.
- **Horas:** con dos cifras y un guion, `09:00-15:00`. Dos tramos en la misma casilla son un turno partido, y si la salida es menor que la entrada, el turno acaba al día siguiente.
- **Días sin trabajo:** reconoce «Libre», «Vacaciones», «Festivo», «No asignado», «Baja» y «Enfermedad, accidente».
- **Otros textos** de la casilla se guardan como nota del día.
- **Fecha de emisión:** si el PDF la lleva, sirve para saber qué versión es la más nueva.

Puede tener varias páginas, siempre que la cabecera con los días se repita en cada una.

### Nómina

Tiene que incluir estos textos:

- `Líquido a percibir`, con el neto.
- El periodo, escrito como `De 01/11/26 a 30/11/26`.
- Una línea que empiece por `Salario Base`.

Si aparecen, también lee `Paga Extra`, `Horas complementarias`, `Nocturnidad tramo 1`, `Nocturnidad tramo 2`, las aportaciones a la Seguridad Social, el IRPF y el registro diario de horas (una fila de fechas `dd/mm` con las horas debajo).

Si tu PDF es distinto, puedes poner los turnos y los datos del sueldo a mano.

## Las pantallas

### Hoy

- La hora a la que entras y cuánto falta. Si ya estás trabajando, a qué hora sales.
- Con quién coincides en ese turno.
- Los seis días siguientes. Toca uno para ver el detalle.
- Al acabar un turno, te pregunta si hiciste las horas previstas para apuntar las reales.

### Mes

- El calendario con la entrada y la salida de cada día, y un color para mañanas, tardes y cierres.
- El total de horas y cuántas mañanas, tardes, cierres y días libres tienes.
- **Toca el nombre del mes para ver el año entero:** horas de cada mes, complementarias y nocturnas.

### El detalle de un día

Se abre al tocar cualquier día:

- Con quién coincides y durante qué parte del turno, con una barra por persona.
- Las horas que hiciste de verdad, que se ajustan de 15 en 15 minutos.
- El botón para cambiar el horario.
- El historial, si el horario ha cambiado. Puedes volver a cualquier versión anterior.

### Reparto

Compara tus turnos con los de tus compañeros para ver si se reparten de forma equilibrada:

- Fines de semana trabajados.
- Turnos de cierre.
- Turnos partidos.
- Días libres sueltos, entre dos días de trabajo.

Se compara en porcentaje, para que valga entre personas que trabajan más o menos días. Puedes elegir el periodo (todo, 3 meses o 4 semanas) y con quién (jornada parecida o todo el equipo), ver el dato persona a persona o abrir un «cara a cara» con alguien.

Las cuentas salen de los PDF publicados, sin los cambios hechos a mano. El PDF no dice si alguien ha pedido un turno o tiene un contrato de fin de semana, y eso puede explicar parte de las diferencias.

### Nómina

- El neto estimado y su desglose: salario base, pagas extra, horas complementarias, nocturnidad y descuentos.
- Las horas de cada semana y de cada día.
- **Toca el nombre del mes para elegir de qué día a qué día cuentan las horas**, por si tu empresa no cierra a fin de mes.
- Si subes la nómina de un mes ya cobrado, la compara con tus horarios y señala los días que no coinciden.

## Añadir y cambiar turnos

El botón **+** añade turnos desde un PDF o a mano.

| Opción | Qué hace |
| --- | --- |
| Tipo de día | Trabajo, libre, vacaciones, festivo, baja o no asignado |
| Tramos | Hasta tres entradas y salidas en un mismo día |
| Los que más repites | Pone de un toque tus horarios habituales |
| Guardar y seguir | Guarda y pasa al día siguiente, para rellenar la semana seguida |

**Si llega un PDF con cambios**, la app te enseña qué días cambian antes de guardar. Si habías puesto un día a mano y el PDF dice otra cosa, eliges cuál vale. Un PDF más antiguo que el que ya tienes va al historial y no cambia tus turnos.

## Configurar el sueldo

Hay tres formas, de más a menos completa:

1. **Leer una nómina en PDF.** Saca de ella los importes, las horas de contrato y los descuentos.
2. **Poner los datos a mano:** salario base, pagas extra, horas por semana, descuentos, precio de la hora complementaria y de la nocturnidad, y las horas a las que empieza y termina cada tramo nocturno.
3. **Poner solo un precio por hora**, para una estimación sencilla.

El resultado es orientativo. No incluye pluses que no salgan en tu nómina, como los festivos trabajados.

## Compartir con otro móvil

Sirve para que otra persona, como tu pareja, vea tus turnos siempre al día. Su móvil **solo mira**: no puede cambiar nada de lo tuyo.

1. En tu móvil: Ajustes → «Compartir mis turnos». Aparece un código QR.
2. En el otro móvil: «Ver los turnos de otro móvil» y escanea el código. También puedes enviárselo por mensaje.

El código vale una hora y para un solo móvil. En Ajustes, toca cada móvil para decidir qué puede ver:

| Permiso | Qué enseña | Al emparejar |
| --- | --- | --- |
| Hoy | El turno de hoy y los seis días siguientes | Siempre |
| Mes | El calendario del mes | Activado |
| Año | Horas trabajadas, complementarias y nocturnas, sin euros | Apagado |
| Reparto | Tu puesto en el grupo, sin nombres | Apagado |
| Nómina | Lo que cobras, con el desglose | Apagado |

Puedes cambiar los permisos, quitar un móvil o dejar de compartir cuando quieras.

Esta función necesita un proyecto de Firebase: mira [Instalar y compilar](#instalar-y-compilar).

## Ajustes

Se abren con el icono de la persona, arriba a la derecha en Hoy:

- Cambiar de persona.
- Leer una nómina o cambiar los datos del sueldo.
- Compartir con otros móviles y sus permisos.
- Borrar todo y empezar de cero.

## Privacidad

- Los PDF se leen en el móvil y no se suben a ningún sitio.
- Si no compartes, tus datos se quedan solo en tu móvil. **Si desinstalas la app, se borran.**
- Si compartes, a la nube va solo una copia de tus turnos con lo que permitas a cada móvil. Los nombres y horarios de tus compañeros nunca salen del tuyo.
- De la nómina se guardan importes y horas. Ni DNI, ni número de la Seguridad Social, ni cuenta bancaria.

## Límites

- Solo lee PDF con el formato de [Qué PDF lee](#qué-pdf-lee), en español. Con otros puede fallar o leer mal algún dato: revisa siempre los turnos antes de guardar.
- Solo hay versión para Android (8.0 o superior) y en español.

## Instalar y compilar

No hay un APK listo para descargar: hay que compilar la app. Necesitas JDK 17 o superior y el SDK de Android (API 36).

Abre la carpeta `android/` con Android Studio, o desde esa carpeta ejecuta:

```
./gradlew assembleDebug
```

El APK queda en `android/app/build/outputs/apk/debug/`. Sin más configuración funciona todo menos compartir con otro móvil.

### Activar la opción de compartir

1. Crea tu propio proyecto en [Firebase](https://console.firebase.google.com) con una app Android llamada `app.misturnos`.
2. Activa el acceso anónimo y Firestore.
3. Publica las reglas de [`firebase/firestore.rules`](firebase/firestore.rules).
4. Guarda tu `google-services.json` en `android/app/` y vuelve a compilar. Git ignora ese archivo: no lo subas.

### Qué hay en cada carpeta

- `android/`: la app, en Kotlin y Jetpack Compose.
- `firebase/`: las reglas de Firestore y su prueba.
- `prototipo/`: el primer prototipo web, en un solo archivo HTML.
