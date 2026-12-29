# Mis Turnos

App Android para ver tus turnos de trabajo. Lee el PDF semanal de horarios, eliges quién eres y te enseña tus turnos, las horas del mes y del año, una estimación de la nómina y cómo se reparten los turnos.

Hecha con Kotlin y Jetpack Compose. Los PDF se leen en el propio móvil.

## Carpetas

- `android/`: la app.
- `firebase/`: reglas de Firestore y su prueba.
- `prototipo/`: primer prototipo web, en un solo archivo HTML.

## Compilar

Hace falta JDK 17 o superior y el SDK de Android (API 36). Abre `android/` con Android Studio, o desde esa carpeta:

```
./gradlew assembleDebug
```

La app compila y funciona sin Firebase, pero sin compartir turnos entre móviles.

## Compartir entre móviles (opcional)

1. Crea tu propio proyecto en Firebase con una app Android `app.misturnos`.
2. Activa el acceso anónimo y Firestore.
3. Publica las reglas de `firebase/firestore.rules`.
4. Guarda tu `google-services.json` en `android/app/`. Git lo ignora: no lo subas.
