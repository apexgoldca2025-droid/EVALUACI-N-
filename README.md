# QuizAula — Evaluación Interactiva (Android + Web)

Aplicación Android desarrollada en **Kotlin + Jetpack Compose + Material 3** con respaldo en **Firebase Firestore** y autenticación **Google Sign-In**.

## Funcionalidades principales

- **Inicio directo (`Evaluación`)**: Registro en una sola barra (**Grado, Nombre y Apellido**) y botón **Guardar**.
- **Evaluación de 4 preguntas**: Cada pregunta tiene 4 opciones de respuesta (1 correcta y 3 similares).
- **Retroalimentación instantánea**: Al presionar una opción se marca en **verde** si es correcta o en **rojo** si es incorrecta, avanzando automáticamente a la siguiente pregunta.
- **Panel Administrador privado**: Protegido con PIN de 4 dígitos para consultar los datos de cada estudiante, sus respuestas y su calificación.

## GitHub Pages

El archivo `index.html` en la raíz del repositorio permite publicar la vista web de **Evaluación** directamente con **GitHub Pages** (`Settings -> Pages -> Branch: main -> / (root)`) sin errores 404.
