# Mockup de mejoras — DynamicFrame

Lienzo con dos pantallas (privado del autor hasta que se comparta):
https://claude.ai/artifact/6jD91PdB5k1EdnuKmbfSs6

1. **Mejoras visuales (interactivo)** — Reproducción 24/7 con pie de foto y recuerdos, modo noche, primer arranque en 3 pasos, emparejar móvil por LAN, app compañera, PIN, perfiles por hora y encuadre inteligente.
2. **Mejoras técnicas** — Pipeline de GitHub Actions y hallazgos del análisis por prioridad:
   - Alta: sin tests; `domain/` importa `androidx.media3.Player` y `android.os.Build`; `SettingsScreen` (1.392 líneas) y `HomeScreen` (1.161) demasiado grandes.
   - Media: dependencias sin uso (Room, WorkManager, leanback, landscapist); ProGuard `-keep com.dynamicframe.**` anula el encogido; `PRODUCT_ROADMAP.md` desfasado (v0.1.80).
   - Baja: textos en código (i18n); Baseline Profile para TV gama baja; `kotlin.incremental=false` por la unidad Z:.
