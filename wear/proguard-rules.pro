# Oberfläche (androidx, Kotlin) wird optimiert. Alles andere bleibt unverändert, weil
# Paketbau, Prüfung und Signierung Klassen zur Laufzeit per Namen laden.
-keep class !androidx.**,!kotlin.**,!kotlinx.**,** { *; }
-keep interface !androidx.**,!kotlin.**,!kotlinx.**,** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-dontwarn **
