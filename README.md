# DOSA (Dompet Saya)

DOSA adalah aplikasi dompet pribadi untuk Android yang berjalan 100% lokal di HP. Tidak ada akun, tidak ada cloud, tidak ada iklan, dan tidak ada izin internet sama sekali. Semua catatan pemasukan, pengeluaran, transfer, sampai jadwal rutin tersimpan langsung di perangkatmu.

## Fitur Utama (v1.0.0)

- Catat Cepat langsung dari Beranda untuk pengeluaran, pemasukan, dan transfer, plus Form Lengkap kalau butuh mengatur tanggal, catatan, saldo awal (`OPENING`), atau penyesuaian saldo (`ADJUSTMENT`).
- Kelola banyak dompet sekaligus (Tunai, Bank, E-Wallet, Tabungan) termasuk transfer antar dompet dengan biaya admin terpisah, serta proteksi arsip dan hapus supaya riwayat lama tetap utuh.
- Ringkasan Beranda berisi total saldo, arus kas hari ini, daftar saldo per dompet, dan diagram kategori berbentuk donut chart (bisa diganti harian atau bulanan, pengeluaran atau pemasukan).
- Keamanan berlapis di perangkat: database terenkripsi SQLCipher dengan kunci di Android Keystore, Kunci Aplikasi biometrik/PIN HP yang bersifat opt-in dengan auto-lock 30 detik, proteksi layar `FLAG_SECURE`, dan pemblokiran backup cloud bawaan Android.
- Rekap Harian otomatis lewat WorkManager dengan jam kustom (`00:00` sampai `23:59`) dan pilihan data kemarin atau hari ini. Saat layar HP terkunci, notifikasi hanya menampilkan pesan umum tanpa nominal.
- Transfer Terjadwal (harian, mingguan, bulanan) untuk rutin memindahkan dana atau menabung otomatis. Kalau saldo dompet asal kurang, transfer dilewati dan notifikasi peringatan dikirim; kalau HP sempat mati beberapa siklus, jadwal hanya diproses satu kali.
- Backup dan Restore ke satu file `.dosa` yang dikunci dengan password pilihanmu. File ini tidak terikat ke satu perangkat, jadi bisa kamu simpan lalu pulihkan lagi setelah install ulang atau saat pindah HP.

## Teknologi & Prinsip Kerja

- Dibangun dengan Kotlin, Jetpack Compose (Material 3), Room, SQLCipher (`net.zetetic:sqlcipher-android`), Android Keystore, BiometricPrompt, WorkManager, dan `kotlinx-serialization-json`.
- Target perangkat: Android 13 ke atas (`minSdk 33`, `targetSdk 36`).
- Semua nominal Rupiah disimpan sebagai bilangan bulat `Long` (tanpa `Float` atau `Double`) supaya tidak ada galat pembulatan.
- Saldo dompet tidak disimpan sebagai kolom di database, melainkan selalu dihitung ulang dari histori transaksi.
- File backup `.dosa` memakai enkripsi AES-256-GCM dengan derivasi kunci `PBKDF2WithHmacSHA256` (salt acak dan 600.000 iterasi), serta divalidasi penuh sebelum mengganti data lokal secara atomik.
- Migrasi Room ditulis eksplisit tanpa `fallbackToDestructiveMigration`, dan manifest gabungan tidak memuat izin `INTERNET` maupun exact alarm.

## Cara Build di Lokal

Prasyarat: JDK 17 dan Android SDK Platform 36.

Jalankan semua unit test JVM:

```bash
./gradlew test
```

Build APK debug:

```bash
./gradlew assembleDebug
```

Hasilnya ada di `app/build/outputs/apk/debug/app-debug.apk`.

### Build APK Release

Build release mengaktifkan R8 (`isMinifyEnabled = true`, `isShrinkResources = true`) dan dikhususkan untuk ABI `arm64-v8a` supaya ukuran APK tetap ramping.

1. Siapkan keystore release (`.jks` / `.keystore`) di luar folder repo atau pastikan tidak ikut ter-commit.
2. Buat file `key.properties` di root repo ini (file ini sudah masuk `.gitignore`):

```properties
storeFile=../path/ke/keystore-kamu.jks
storePassword=password-keystore-kamu
keyAlias=alias-key-kamu
keyPassword=password-key-kamu
```

3. Jalankan build release:

```bash
./gradlew assembleRelease
```

APK bertanda tangan akan dibuat di `app/build/outputs/apk/release/app-release.apk`. Jangan pernah melakukan commit file `key.properties` maupun file keystore ke Git.
