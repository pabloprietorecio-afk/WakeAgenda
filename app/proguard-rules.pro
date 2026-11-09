# Room y Hilt generan sus reglas vía consumer-rules; añade aquí reglas propias si fueran necesarias.

# Widgets (Glance): las acciones de los botones se crean por reflexión a partir del nombre de la clase.
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }
