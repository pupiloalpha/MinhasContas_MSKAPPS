# ==============================================================================
# PROGUARD / R8 RULES - MinhasContas (Otimizado & Seguro para Room/DB)
# ==============================================================================

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# --- ROOM DATABASE & SQLITE ---
-keep class androidx.room.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-dontwarn androidx.room.**

# Preservar todas as Entities, DAOs e Converters do pacote de banco de dados
-keep class com.msk.minhascontas.db.** { *; }
-keepclassmembers class com.msk.minhascontas.db.** {
    @androidx.room.* <methods>;
    @androidx.room.* <fields>;
    <init>(...);
}

# Preservar Modelos/DTOs/Data Classes usadas pelo Room e Serialização
-keepclassmembers class com.msk.minhascontas.db.entity.** {
    *;
}

# --- APACHE POI, XMLBEANS & COMPRESSÃO (EXCEL XLS/XLSX) ---
-keep class org.apache.poi.** { *; }
-keep class org.apache.xmlbeans.** { *; }
-dontwarn java.awt.**
-dontwarn com.graphbuilder.**
-dontwarn org.openxmlformats.schemas.**
-dontwarn schemasMicrosoftCom.**
-dontwarn org.apache.poi.**
-dontwarn org.apache.xmlbeans.**
-dontwarn org.apache.commons.compress.**
-dontwarn org.apache.logging.log4j.**
-dontwarn aQute.bnd.annotation.**
-dontwarn com.github.luben.zstd.**
-dontwarn edu.umd.cs.findbugs.annotations.**
-dontwarn org.osgi.framework.**
-dontwarn org.tukaani.xz.**

# --- PDFBOX ---
-keep class com.tom_roush.pdfbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.gemalto.jp2.**
-dontwarn org.bouncycastle.**

# --- GOOGLE GEMINI / VERTEX AI / FIREBASE ---
-keep class com.google.cloud.vertexai.** { *; }
-keep class com.google.ai.client.generativeai.** { *; }
-dontwarn com.google.ai.client.generativeai.**
-keep class com.google.firebase.** { *; }

# --- GRÁFICOS (MPAndroidChart & Vico) ---
-keep class com.github.mikephil.charting.** { *; }
-dontwarn com.github.mikephil.charting.**
-keep class com.patrykandpatrick.vico.** { *; }

# --- KOTLIN & ANDROID CORE ---
-keep class kotlin.Metadata { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}
-dontwarn kotlin.**
