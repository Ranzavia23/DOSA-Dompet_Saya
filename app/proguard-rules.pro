# ProGuard / R8 rules for DOSA

# Pertahankan atribut untuk Kotlinx Serialization dan Room
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod

# SQLCipher native & JNI callbacks
-keep class net.zetetic.database.** { *; }
-keep class net.zetetic.database.sqlcipher.** { *; }
-dontwarn net.zetetic.database.**

# Kotlinx Serialization (DTO backup .dosa di id.dosa.app.backup)
-keep @kotlinx.serialization.Serializable class id.dosa.app.backup.** { *; }
-keep,includedescriptorclasses class id.dosa.app.backup.**$$serializer { *; }
-keepclassmembers class id.dosa.app.backup.** {
    *** Companion;
}
-keepclasseswithmembers class id.dosa.app.backup.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Pertahankan nama enum yang disimpan di Room, JSON backup, dan file pengaturan lokal
-keep enum id.dosa.app.** { *; }
-keepclassmembers enum id.dosa.app.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Room Database, Entity, DAO, dan migrasi eksplisit
-keep class * extends androidx.room.RoomDatabase
-keep class id.dosa.app.data.local.DosaDatabase { *; }
-keep class id.dosa.app.data.local.DosaDatabase$* { *; }
-keep class id.dosa.app.data.local.DosaDatabase_Impl { *; }
-keep class id.dosa.app.data.local.entity.** { *; }
-keep interface id.dosa.app.data.local.dao.** { *; }

# WorkManager Workers (instansiasi via refleksi)
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class id.dosa.app.recap.DailyRecapWorker { *; }
-keep class id.dosa.app.schedule.ScheduledTransferWorker { *; }

# BiometricPrompt
-keep class androidx.biometric.** { *; }
