# Dynamic Frame — reglas de R8 para la release
#
# Las librerías (Hilt, Media3, Retrofit, OkHttp, Gson, Coil, Compose) ya traen sus
# propias reglas. Aquí solo va lo que depende del código de la app.

# 1) DTOs que Gson lee y escribe por reflexión (GitHub Releases, Open-Meteo y la
#    caché del tiempo guardada en DataStore). Si se renombran sus campos, el
#    actualizador y el tiempo dejan de funcionar.
-keep class com.dynamicframe.data.remote.** { <fields>; <init>(...); }

# 2) Los ajustes guardan enums por su nombre (tema, transición, filtro, perfiles…).
#    Renombrarlos haría que al actualizar se perdieran esos ajustes.
-keep enum com.dynamicframe.** { *; }

# 3) Medida de seguridad mientras no haya pruebas de la release en un dispositivo:
#    el código propio no se ofusca ni se elimina. Quitar esta línea reduciría el APK,
#    pero antes hay que probar la release en TV y móvil (el actualizador instala la
#    release, y un fallo al arrancar impediría actualizar desde la app).
-keep class com.dynamicframe.** { *; }

# Media3 se mantiene entero por la misma razón (reproductor y servicio de música).
-keep class androidx.media3.** { *; }

-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*
