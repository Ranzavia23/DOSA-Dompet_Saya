# DOSA (Dompet Saya)

Aplikasi pencatat keuangan pribadi buat Android yang jalan 100% offline di HP kamu. Tanpa bikin akun, tanpa cloud, tanpa iklan, dan tanpa izin internet sama sekali. Semua catatan pemasukan, pengeluaran, transfer, sampai jadwal nabung rutin cuma tersimpan di perangkatmu sendiri.

## Fitur Utama

- **Catat Cepat & Form Lengkap:** Mau catat jajan atau pemasukan tinggal tap langsung dari Beranda. Kalau butuh atur tanggal mundur, tambah catatan, saldo awal, atau penyesuaian saldo, tinggal buka Form Lengkap.
- **Banyak Dompet Sekaligus:** Pisahkan uang di dompet Tunai, Bank, E-Wallet, dan Tabungan. Transfer antar dompet juga sudah mendukung biaya admin terpisah, plus fitur arsip biar riwayat transaksi lama nggak hilang meski dompetnya sudah nggak dipakai.
- **Ringkasan & Grafik di Beranda:** Langsung kelihatan total saldo, arus kas hari ini, saldo tiap dompet, sampai diagram donat per kategori (bisa cek harian atau bulanan, pengeluaran atau pemasukan).
- **Privasi & Keamanan Bawaan:** Database di HP otomatis terenkripsi. Kamu juga bisa nyalain Kunci Aplikasi pakai sidik jari atau PIN HP (otomatis ngunci lagi kalau ditinggal 30 detik). Layar aplikasi nggak bisa di-screenshot, tampilannya disembunyikan di Recent Apps, dan datanya diblokir dari backup cloud Android.
- **Rekap Harian:** Notifikasi ringkasan transaksi yang jamnya bisa kamu atur sendiri (dari 00:00 sampai 23:59), bebas pilih mau rekap data kemarin atau hari ini. Kalau layar HP lagi terkunci, nominalnya disembunyikan biar nggak keintip.
- **Transfer Terjadwal:** Cocok buat yang mau rutin mindahin dana atau nabung otomatis (harian, mingguan, atau bulanan). Kalau pas jatuh tempo saldo dompet asal kurang, transfernya batal dan kamu dikasih notifikasi. Kalau HP sempat mati beberapa hari, jadwalnya cuma diproses sekali biar nggak dobel motong saldo.
- **Backup & Pindah HP:** Ekspor semua data ke satu file `.dosa` yang dikunci pakai password pilihanmu sendiri. File ini nggak terikat ke satu perangkat, jadi bisa kamu simpan dan pakai lagi saat install ulang atau ganti HP.

## Di Balik Layar

Ringkasan singkat buat yang penasaran sama teknisnya:

- Dibangun native pakai **Kotlin** dan **Jetpack Compose** untuk **Android 13 ke atas** (API 33+).
- Benar-benar tanpa izin `INTERNET` dan tanpa exact alarm.
- Semua nominal Rupiah dihitung pakai angka bulat penuh (`Long`), jadi nggak ada drama selisih koma atau salah hitung pembulatan. Saldo dompet juga nggak disimpan terpisah, melainkan selalu dihitung langsung dari riwayat transaksi.
- Data di HP diamankan dengan SQLCipher dan Android Keystore, sementara file backup `.dosa` dienkripsi terpisah (AES-256-GCM + PBKDF2) supaya aman tapi tetap gampang dipindah ke HP lain.

## Cara Build Sendiri

Pastikan di laptop sudah terpasang **JDK 17** dan **Android SDK Platform 36**.

Jalankan unit test:

```bash
./gradlew test
```

Bikin APK versi debug:

```bash
./gradlew assembleDebug
```

File hasilnya ada di `app/build/outputs/apk/debug/app-debug.apk`.

### Bikin APK Versi Release

Versi release sudah diperkecil ukurannya pakai R8 dan difokuskan ke HP 64-bit (`arm64-v8a`) biar ringan.

1. Siapkan file keystore (`.jks` / `.keystore`) dan simpan di luar folder repo ini.
2. Buat file `key.properties` di folder utama proyek (file ini sudah masuk `.gitignore`):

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

APK bertanda tangan bakal muncul di `app/build/outputs/apk/release/app-release.apk`. Jangan pernah commit file `key.properties` atau file keystore kamu ke Git.