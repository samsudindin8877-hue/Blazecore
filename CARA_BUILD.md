# Blaze Core — APK uji (sementara)

Ini APK percobaan: tampilan penuh, monitor ROG, Shizuku, ikon game, waktu main, Game Space.
Wireless Debugging (pairing kode 6 digit + notifikasi native) sudah aktif; butuh Android 11+. Dependensi libadb diambil dari JitPack saat build (butuh internet; build pertama bisa lebih lama).

## Build tanpa Android Studio (GitHub, gratis)
1. Buat akun dan repositori baru di github.com (private boleh).
2. Unggah SEMUA isi folder ini (termasuk folder tersembunyi .github) ke cabang `main`.
   Lebih mudah lewat komputer: drag-drop folder ke halaman repositori.
3. Buka tab Actions > "Build APK" > Run workflow (atau otomatis berjalan setelah unggah).
4. Tunggu hijau (±5 menit), buka run-nya, unduh artefak "BlazeCore-APK" (zip berisi app-debug.apk).
5. Pasang APK di HP (izinkan instal dari sumber ini).

## Build dengan Android Studio
Open folder ini > Build > Build APK(s). Hasil: app/build/outputs/apk/debug/app-debug.apk

## Jika build gagal
1. Buka run yang gagal > tab **Summary**: ada blok "Build gagal" berisi penyebab dan baris galat (`e: ...`).
2. Di bagian bawah halaman run, unduh artefak **build-log** (log lengkap) bila perlu.
3. Salin blok penyebab itu ke chat; biasanya perbaikannya satu atau dua baris.

## Penting: struktur unggahan
Unggah ISI folder `BlazeCore/` (bukan folder pembungkusnya) ke root repositori, sehingga `settings.gradle.kts`
dan `.github/workflows/build.yml` berada di root. GitHub hanya membaca workflow dari `.github/` di root repositori.
Folder `.github` bersifat tersembunyi: pastikan ikut terunggah (cek di tab Code). Alternatif paling aman: `git push` dari komputer.
