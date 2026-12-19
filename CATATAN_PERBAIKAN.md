# Catatan Perbaikan Blaze Core Game Tools

## Update 26: Beranda (tab Game) mengikuti referensi: Game Corner BLAZE CORE, "Baru Dimainkan", tanpa kartu Energi
**BELUM dikompilasi dan belum dicoba di HP.** Yang diuji: sintaks semua skrip inline (Node) dan tampilan/perilaku di browser (Chromium headless, native ditiru):
tanpa game dimainkan (section tersembunyi), 1 game, 2 game (geser samping, ketuk membuka detail game), lebar 360 dan 393, tema oren/biru/hijau, bahasa Indonesia/Inggris.
Kotlin hanya ditinjau manual: jalankan build GitHub lalu lihat log bila ada galat.

### A. Kartu Game Corner
- Teks "GAME / CORNER / V1.0" diganti lockup **GAME TOOLS / BLAZE CORE** (gambar 1000734381); logo lama diganti huruf **B** (gambar 1000733823).
  Keduanya dipakai sebagai topeng alfa (PNG kecil tertanam, 19 KB + 10 KB) yang diisi **gradasi dari --accent**, jadi ikut berubah saat tema diganti.
- Posisi tetap di slot lama (teks kiri atas, logo kanan); `.gc-top`, tinggi minimum, padding, dan batas kartu tidak diubah. Baris "V1.0" ikut dihapus (slot yang di referensi ditempati badge Premium).
- Tidak ada badge Premium.

### B. Kartu Energi / Game Space dihapus
- Aplikasi ini tidak punya kartu Energi (ikon petir / angka / tombol tambah); yang ada hanya baris bawah kartu Game Corner berisi tombol **Game Space** (`.gc-bot`). Baris itu dihapus seluruhnya.
- Akibatnya Game Space tidak lagi bisa dibuka dari Beranda. Jalurnya sekarang: ketuk game -> geser "Geser untuk Membuka" (mode Game Space) di lembar detail game. Kode pembuka Game Space tidak diubah.
- Pengait `#gcSpace` dibuat aman (dicek ada/tidak) supaya skrip tidak error. Aturan CSS `.gc-bot/.gc-sp/.gc-spl` dibiarkan (tidak terpakai).

### C. Baru Dimainkan
- Sumber data nyata: waktu main dari Akses Penggunaan Android (`PlayTime`), game yang ada di Perpustakaan dan waktu mainnya > 0. Diurutkan dari yang terakhir dipakai (terbaru di kiri), maksimal 10.
- Belum ada yang dimainkan (atau izin Akses Penggunaan belum diberikan) -> section **tidak tampil sama sekali**. Begitu ada, muncul otomatis; diperbarui saat membuka tab Game dan saat kembali ke aplikasi dari game.
- Kartu: ikon game, nama, "Waktu Bermain: 7j 14m". Bisa digeser ke samping (scroll-snap). Satu kartu = selebar penuh. Ketuk = buka detail game. Geser di area ini tidak memindahkan halaman (pager sudah mengecualikan area yang bisa digulir mendatar).
- Berkas: `perf/PlayTime.kt` (`lastUsed`), `perf/BlazeBridge.kt` (`@JavascriptInterface lastPlayed(pkgs)`), `assets/index.html`. Terjemahan: "Baru Dimainkan" / Recently Played / Jogados Recentemente, "Waktu Bermain" / Play Time / Tempo de Jogo.

### D. Indikator Skor Lingkungan (Profil)
- Cincin, angka, segmen aktif, dan watermark memakai `--pl` = **--accent dicampur 30% putih** (mengikuti tema, agak terang). Sebelumnya `--strong`.

## Update 25: judul dan teks notifikasi pairing Wireless Debugging
**BELUM dikompilasi dan belum dicoba di HP.** Hanya `adb/WirelessPairingService.kt` yang diubah.
- Judul notifikasi (`TITLE`, dipakai semua status notifikasi ini): `Kode pairing`.
- Teks (`MSG_WAIT`): `Ketik kode dari "Pair device with pairing code".`
- Tampilan diperluas: paragraf panjang lama (menyebut "Pasangkan perangkat dengan kode pairing") dihapus supaya tidak bertentangan dengan teks baru. Sekarang berisi teks baru + status (`hint`); bila ada galat, galatnya tampil di atasnya.
- Label kolom ketik ("Kode pairing 6 digit") dan tombol tidak diubah.

## Update 24: identitas halaman Profil memakai data nyata (tidak ada lagi nilai statis)
**BELUM dikompilasi dan belum dicoba di HP** (tidak ada Android SDK / perangkat di lingkungan pengerjaan). Yang diuji: sintaks semua script inline (Node)
dan blok identitas di `index.html` dengan DOM tiruan (native normal, data native rusak, tanpa native, stabil antar-buka, beda antar-instalasi).
Kotlin hanya ditinjau manual: jalankan build GitHub lalu lihat log bila ada galat.

### A. Sumber data tiap informasi
- **ID Pengguna** (`#pfUser`, `#uid`, chip header `#hid`, `#gspId` di Game Space): 8 heks acak (`SecureRandom`), dibuat SEKALI saat pertama dibuka lalu disimpan permanen. Aplikasi belum punya sistem login, jadi ID ini dibuat per profil pengguna di HP itu.
- **ID instalasi** (`#pfCode`, 16 heks acak, dibuat sekali per pemasangan dan disimpan permanen; `#pfId` "ID : nnn" = 3 digit yang diturunkan tetap dari kode itu). Yang benar-benar unik adalah kode 16 heks; angka 3 digit hanya ringkasannya.
- **PID** (`#mcPid`): `Process.myPid()` dibaca langsung setiap halaman dibuka, TIDAK disimpan. Berubah bila proses aplikasi dibuat ulang.
- **UID** (`#mcUid`): `Process.myUid()` dari sistem Android, TIDAK disimpan. Tetap selama aplikasi terpasang di pengguna Android yang sama.
- Teks `VER` tidak disentuh.

### B. Berkas
- `perf/Identity.kt` (baru): membuat/memuat/menyimpan ID (SharedPreferences `blaze_identity`, `commit()` sinkron; bila gagal menyimpan dicoba lagi pada panggilan berikutnya) dan membaca PID/UID.
- `perf/BlazeBridge.kt`: `@JavascriptInterface identity()` mengembalikan `{user,id,code,pid,uid}`.
- `assets/index.html`: nilai statis (`e0f42a93`, `ID : 182`, `96dede9bf729094f`, `13513`, `2000`) dihapus dari markup; blok JS lama yang menurunkan ID dari hash `#uid` diganti `pxProfFill()` yang membaca `BlazeCore.identity()`. Posisi, kelas, dan gaya semua elemen tidak berubah (hanya `id` baru `mcPid` / `mcUid` pada kapsul PID dan UID). `window.PXP` dihapus (tidak dipakai di tempat lain).
- Dibuka di browser tanpa APK: ID acak dibuat sekali dan disimpan di `localStorage` (`px_ident`), PID/UID tampil `N/A`.

### C. Yang perlu diketahui
- Identitas berbeda di HP berbeda karena dibuat acak di HP itu sendiri. `allowBackup="false"` di `AndroidManifest.xml` mencegah berkasnya ikut terbawa lewat pencadangan / pemulihan / transfer HP; jangan diubah menjadi true tanpa mengecualikan `blaze_identity.xml`.
- Uninstall lalu pasang ulang, atau "Hapus data", membuat ID baru (itu pemasangan baru).
- ID Pengguna 8 heks (format tampilan dipertahankan) = 32 bit. Tanpa server, keunikan global tidak bisa dijamin; di ribuan pengguna tabrakan sangat jarang, tetapi mulai mungkin di puluhan ribu. Kode instalasi 16 heks (64 bit) praktis tidak bertabrakan.

## Update 23: ikon aplikasi baru, animasi pembuka video di layar hitam, versi Layanan Pengguna 1.0.0(10)
**BELUM dikompilasi dan belum dicoba di HP** (tidak ada Android SDK / perangkat di lingkungan pengerjaan). Yang diuji: semua XML resource (parse),
video hasil olahan (frame didekode ulang dan diperiksa), pratinjau ikon dengan topeng bulat dan kotak membulat. Kotlin hanya ditinjau manual:
jalankan build GitHub lalu lihat log bila ada galat.

### A. Ikon aplikasi (gambar 1000733879.jpg)
- `drawable/ic_fg.xml`: huruf B putih, titik-titiknya dijejak dari gambar (1932 px) lalu diskala ke kanvas 108dp dan diperkecil 94% terhadap pusat
  supaya ujung huruf tidak terpotong topeng ikon bulat. Dipakai juga sebagai lapisan monokrom (ikon bertema Android 13+).
- `drawable/ic_launcher_bg.xml` (baru): latar gradasi biru, kiri bawah `#01143C` ke kanan atas `#003EAB` (warna diukur dari gambar).
- `mipmap-anydpi-v26/ic_launcher.xml`: latar sekarang `@drawable/ic_launcher_bg`.
- `values/colors.xml`: `ic_bg` jadi `#000000`. Warna ini tinggal dipakai sebagai latar jendela (windowBackground), supaya peralihan dari layar sistem ke animasi pembuka mulus hitam.
- Ikon notifikasi (`ic_stat_blaze.xml`) tidak diubah: bentuk B-nya sudah sama.

### B. Animasi pembuka (video 1000733880.mp4) di layar hitam
- Video asli berlatar hijau (chroma). Diolah: dipotong rapat di sekitar logo, hijau dihapus (chroma key + despill ringan), ditempel di atas hitam murni,
  audio dibuang (aslinya senyap), diskala 1250x480, 60 fps, H.264 (±410 KB). Berkas: `res/raw/blaze_intro.mp4`.
- `logo/LogoSplash.kt` ditulis ulang: layar hitam penuh + `TextureView` + `MediaPlayer`, video diputar SEKALI di tengah layar.
  Lebar area video = 70% sisi terpendek layar (maks 440dp); ubah `SIZE_FRACTION` bila ingin lebih besar / kecil.
- Memudar (0,41 dtk) setelah video selesai DAN halaman web sudah tampil, dengan jeda 0,35 dtk di frame terakhir (logo lengkap).
  Jaring pengaman 8 detik. Bila video gagal diputar, layar hitam langsung dianggap selesai dan aplikasi tetap terbuka normal.
- "Hapus animasi" Android aktif: tetap tanpa animasi pembuka (tidak berubah). API `attach()` / `start()` / `release()` dan `MainActivity` tidak berubah.
- `BlazeLogoView` / `LogoPaths` / `LogoStyle` dibiarkan (tidak dipakai lagi oleh splash; `LogoStyle` masih dipakai `BlazeBridge`).

### C. Versi
- Kartu **Layanan Pengguna**: `VER 1.3.1` menjadi `VER 1.0.0(10)` (`assets/index.html`).
- `app/build.gradle.kts`: `versionName = "1.0.0"`, `versionCode = 10` (sebelumnya `1.0-uji` / 1), supaya angka di APK sama dengan yang tampil.
- Teks "Versi 1.0.0" di bagian Informasi Sistem sengaja tidak disentuh.

## Update 22: animasi KELUAR layer setengah layar + penyempurnaan animasi Game Space
**BELUM dikompilasi dan belum dicoba di HP** (tidak ada Android SDK / browser di lingkungan pengerjaan). Yang diuji: sintaks semua script (Node),
logika carousel (geser, snap, efek tekan, tombol pengaturan kartu) dengan DOM tiruan di Node, dan kurva easing dihitung numerik.
Hanya `assets/index.html` yang diubah (blok `<style id="px-exit">` dan `<script id="px-exit-js">` baru + beberapa baris kecil). Tidak ada perubahan Kotlin.

### A. Keluar layer (hanya saat keluar; animasi masuk, layout, ukuran card, navigasi tidak disentuh)
- Berlaku untuk semua layer: Pengaturan, Bahasa, Detail Game, Tambah Game (`.bs`), Pusat Aktivasi (`.sheet`), dan Pusat Kontrol di Game Space (`.cc`).
- Layer turun bertahap (ease-in-out `cubic-bezier(.42,0,.58,1)`, 420 ms). Opacity memudar mengikuti gerak (kurva `.5,.1,.8,.8`, 220 ms, tunda 20 ms):
  hasil hitung numerik, opacity mencapai 0 saat layer sudah menempuh sekitar 60% jarak (kira-kira setengah), sisanya turun di luar pandangan. Hanya transform + opacity.
- Layer sebelumnya kembali dengan fade-in: scrim (latar gelap) memudar serempak 400 ms. Pusat Aktivasi (layar penuh, tanpa scrim) memakai "veil" tipis
  (`window.pxVeil`) di bawah layer, jadi halaman di baliknya muncul dari gelap ke terang tanpa menyentuh halaman itu.
- Pusat Kontrol: kotak panelnya sangat tinggi (`bottom:-200vmax`), jadi transisi biasa tidak bisa halus. Keluar memakai keyframes `pxXoT/pxXoO` (kelas `.pxo`)
  dengan jarak = tinggi panel yang terlihat. Titik awal diambil dari posisi saat ini, jadi aman bila ditutup saat panel masih masuk. Animasi MASUK tetap persis seperti sebelumnya.
- Tombol Back Android, tombol X, ketuk latar, Escape: semua tetap lewat fungsi tutup yang sama (`pxBack`, `closeB`, `closeSheet`, `pxCcClose`), hanya animasinya yang berbeda.
- "Hapus animasi" Android / reduced-motion: tanpa animasi keluar (langsung tertutup).
- Tambahan kecil: `overscroll-behavior-y:contain` pada layer agar scroll di dalamnya tidak merembet ke halaman di bawah.
- Game Space sendiri (layar penuh, diputar ke lanskap oleh native) sengaja TIDAK diberi slide-down; keluarnya tetap fade seperti sebelumnya.

### B. Game Space
- Geser kartu: carousel update 19 (Pointer Events 1:1, rubber-band, spring kritis) sudah mengikuti jari dan tidak diubah.
- Efek tekan: kartu game menyusut ringan (x0,972) ke tengah kartu, ~45 ms tekan dan ~95 ms lepas (eksponensial bebas-framerate). Dilepas otomatis saat mulai digeser;
  tombol pengaturan di kartu tetap memakai efek tombolnya sendiri.
- Depth: latar tiap kartu bergeser lebih lambat dari kartunya (parallax maks. 14 px, masih di dalam bleed 24 px), hanya transform.
- Transisi antar-halaman (tab) Game Space: panel kanan masuk dengan geser + fade (arah mengikuti urutan tab, 340 ms) dan keluar dengan geser + fade (200 ms) saat kembali ke Beranda, serempak dengan kartu samping yang muncul lagi.
- Scroll halaman utama tidak diubah (sudah native + smooth rAF untuk mouse/keyboard).

## Update 21: tampilan tidak menumpuk di DPI besar + Smart DPI Custom 199-900
**BELUM dikompilasi / dicoba di HP.** Diuji: sintaks seluruh JS dan simulasi skrip penskalaan di lebar 411 sampai 128 dp (Node).
- **Penyebab menumpuk**: DPI naik -> lebar layar dalam CSS px mengecil (mis. 720 px pada 350 DPI = 329 px; pada 900 DPI = 128 px), sedangkan tata letak
  didesain untuk >= 360 px.
- **Perbaikan**: lebar tata letak dikunci minimum 360 px. Bila layar lebih sempit, seluruh halaman (teks, kartu, ikon, Game Space) diskalakan turun
  sebesar `lebar_dp / 360` lewat `<meta viewport width=360>`, jadi susunannya sama persis seperti di layar 360 dp, hanya lebih kecil. Layar >= 360 dp tidak berubah sama sekali.
  Skrip di `<head>` (`pxFitVp`, `pxInsets`, `pxScale`); inset status/navigation bar dibagi skala supaya tetap tepat di tepi layar.
- Native: `MainActivity` mengaktifkan `useWideViewPort` (syarat agar meta viewport dihormati) dan mengirim lebar dp tiap ukuran/DPI berubah (termasuk setelah Smart DPI Custom menerapkan DPI).
- **Smart DPI Custom**: batas DPI kini **199 sampai 900** (sebelumnya 360-900): `DisplayCtl.D_MIN` dan `dpLim()`. Lebar/tinggi tidak berubah.
- Catatan: DPI sangat tinggi membuat tampilan sangat kecil (skala = lebar dp / 360); DPI sangat rendah membuat layar sangat luas. Tombol Reset tetap ada di kartu yang sama.

## Update 20: Notifikasi native Wireless Debugging + pairing nyata
**BELUM dikompilasi dan belum dicoba di HP** (tidak ada Android SDK / perangkat di lingkungan pengerjaan). Yang diuji: logika pembuat sertifikat
(Java + OpenSSL), seluruh JS di `index.html` (sintaks + `pxOpenWireless`/`pxWl` dengan DOM tiruan), XML resource, keseimbangan kurung Kotlin.
Kotlin hanya ditinjau manual: jalankan build GitHub lalu lihat log bila ada galat.

### Temuan awal
Tombol "Buka Wireless Debugging" (`#wlOpen`) sebelumnya hanya membuka Opsi Developer + toast "Pairing ADB belum aktif". Pairing belum ada
(kodenya menunggu di `adb_nanti/`). Agar notifikasi terhubung ke proses yang benar-benar berjalan, pairing + koneksi ADB ikut dibuat aktif.
Folder `adb_nanti/` dihapus: isinya kini kode aktif di `adb/`.

### Alur (semua nyata, tidak ada simulasi)
1. Tombol ditekan -> `BlazeCore.apply('wl_start')` -> `WirelessDebug.onButton`. Ini SATU-SATUNYA pemicu notifikasi (tidak ada yang muncul saat aplikasi dibuka).
2. Izin notifikasi Android 13+: diminta saat tombol ditekan. Ditolak / notifikasi atau channel dimatikan -> toast + membuka pengaturan notifikasi aplikasi.
3. `WirelessPairingService` (foreground service, tipe `specialUse`) menampilkan notifikasi dan mencari layanan pairing HP ini lewat mDNS
   (`_adb-tls-pairing._tcp`, hanya ada selama layar "Pasangkan perangkat dengan kode pairing" tampil). Opsi Developer dibuka bersamaan.
4. Pengguna mengetik 6 digit kode di kolom notifikasi (RemoteInput), jadi layar kode di Pengaturan tidak perlu ditutup (kodenya hangus bila ditutup).
5. Pairing sungguhan lewat libadb (SPAKE2 + TLS), lalu sambung ke ADB over TLS dan dibuktikan dengan menjalankan `echo`. Baru setelah itu
   `AdbState` = ok (LV3, `ShellHub` aktif untuk FPS / DPI) dan notifikasi menjadi **Connected**.

### Notifikasi
- Judul `Blaze Core — Wireless Debugging`; isi `Masukkan kode pairing untuk menghubungkan perangkat dengan Blaze Core.` (diperluas: langkah singkat + status deteksi layar kode).
- Ikon kecil = huruf B Blaze Core (`res/drawable/ic_stat_blaze.xml`, bentuk sama dengan ikon peluncur, monokrom 24dp), warna aksen `blaze_notif` (#FF3A1D).
- Aksi: **Masukkan kode** (kolom ketik), **Buka Blaze Core** (juga bila notifikasi diketuk) -> membuka aplikasi langsung di Pusat Aktivasi > Pairing Manual > Wireless (`pxOpenWireless()`), **Batal**.
- Status: Menunggu kode -> Memasangkan -> Menyambungkan -> **Connected**. Gagal: kode salah / layar kode tertutup / tidak merespons (kolom kode tetap ada untuk mencoba lagi),
  waktu habis (5 menit tanpa aktivitas), pairing berhasil tetapi gagal tersambung, Android < 11 (tidak didukung). **Dibatalkan**: tombol Batal, atau notifikasi digeser (Android 14+).
  Status akhir bisa digeser dan hilang sendiri (Connected 60 dtk, dibatalkan 30 dtk).
- Label `#wlTag` di kartu Wireless ikut menampilkan status (`window.pxWl`). Desain/tata letak UI lain tidak diubah.

### File
Baru: `adb/WirelessPairingService.kt`, `WirelessDebug.kt`, `WirelessAdb.kt`, `PxAdbManager.kt`, `SelfSignedCert.kt`, `MdnsFinder.kt`, `WirelessState.kt`, `res/drawable/ic_stat_blaze.xml`.
Diubah: `AdbStub.kt` (`AdbShell` memilih Wireless lalu TCP/IP; `DevOptions.open` menyorot baris Wireless debugging), `BlazeBridge.kt` (`wl_start`, `wlState`),
`MainActivity.kt` (heartbeat kini lewat `AdbShell`; sebelumnya hanya `AdbTcp` sehingga koneksi Wireless akan dianggap putus; `onNewIntent`; hasil izin), `AndroidManifest.xml` (service),
`index.html` (handler tombol, `pxOpenWireless`, `pxWl`, terjemahan), `colors.xml`, `settings.gradle.kts` (JitPack, hanya `com.github.*`), `app/build.gradle.kts`.
Dependensi baru: `com.github.MuntashirAkon:libadb-android:3.1.1` (JitPack) dan `org.conscrypt:conscrypt-android:2.5.3`.

### Hal yang perlu dicoba di HP
Android 11+ dan Wi-Fi. Tekan tombol -> notifikasi muncul -> Opsi Developer > Wireless debugging (nyalakan) > Pasangkan dengan kode pairing -> tarik notifikasi, ketik kode, ketuk kirim.
Pairing memakai host `127.0.0.1` + port dari mDNS (cara Shizuku); bila ada HP yang menolak, itu titik pertama untuk diperiksa (`WirelessPairingService.hostCandidates`).
Build pertama bisa lebih lama / perlu diulang sekali karena JitPack membangun library saat pertama diminta.

## Update 19: Game Space carousel (mengikuti video referensi), latar/aksen per game, layer 9 titik, ikon Profil Pengguna
**BELUM dikompilasi sebagai APK dan belum dicoba di HP** (tidak ada Android SDK di lingkungan pengerjaan). Yang sudah diuji: sintaks semua script,
dan seluruh alur UI di Chromium dengan stub `BlazeCore` + ikon tiruan (lanskap 2400x1080, potret 393/360 px): swipe sentuh, flick, snap, tombol 9 titik.
Hanya `assets/index.html` yang diubah. Tidak ada perubahan Kotlin.

### 1. Sistem Game Space (daftar nyata)
- Kartu dibuat dari `GM` (daftar game yang benar-benar terdaftar / ditambahkan lewat Tambahan Aplikasi). Game baru/dihapus otomatis muncul/hilang
  (sinkron tiap detik saat Game Space terbuka; tidak membangun ulang saat jari/animasi sedang berjalan).
- Ikon, nama, versi, waktu main diambil dari `BlazeCore.gameInfo` (PackageManager) = data aplikasi asli. Tombol LUNCURKAN meluncurkan game yang sedang fokus.
- Ketuk kartu samping = pindah fokus; tombol pengaturan di kartu fokus = detail game (fungsi lama `gmOpen`).

### 2. Animasi pergantian game
- Geser kiri/kanan (Pointer Events, 1:1 mengikuti jari, rubber-band di tepi), lepas = spring kritis tanpa overshoot (omega 14) dengan kecepatan lepas jari
  diteruskan; flick pendek tetap pindah. Snap selalu berhenti tepat di posisi fokus. Maks. 2 kartu per geseran.
- Geometri dari video (kanvas 1640x720): kartu fokus 568x320 @x74; kartu samping skala 0,8 (454x256), jarak 24, sejajar tengah vertikal;
  opacity 1 -> .66 -> .5 -> .34 -> .18; kartu yang ditinggalkan meluncur ke kiri sambil memudar; kartu ke-4 terlihat sedikit di tepi kanan.
- Kartu samping lebih gelap (lapisan peredup) dan gradien aksen bawahnya melemah; tombol pengaturan hanya muncul di kartu fokus.
- Hanya `transform` + `opacity` yang diubah per frame (lapisan GPU); kartu di luar jangkauan `visibility:hidden`. Tidak ada render ulang halaman.
- Gesture: area geser hanya baris kartu (`touch-action:none`), geseran vertikal dilepas, tap tombol tetap jalan, klik setelah geseran diabaikan.
  Di layar potret (Game Space diputar 90 derajat) sumbu geser dikonversi. Panah kiri/kanan keyboard juga berfungsi.
- Tab header selain Beranda (panel di sisi kanan) menyembunyikan kartu samping dan mematikan geser supaya tidak bertumpuk.

### 3. Latar, aksen, logo
- Aksen halaman (`--gx` via `@property`, transisi .5s) mengikuti warna dominan ikon game fokus (kuning digeser ke oranye supaya teks putih terbaca dan
  identitas merah/oranye Blaze Core tetap). Latar = ikon game diperkecil 20x12 lalu direntangkan (blur tanpa filter), crossfade .6s, opacity .30.
- Latar kartu diturunkan sedikit (opacity .86); ikon asli game tampil sebagai overlay kiri-bawah kartu dengan ring + bayangan agar kontras. Tiap game memakai ikonnya sendiri.
- Teks nama + paket di bawah kartu berganti dengan fade-slide pendek.

### 4. Tombol 9 titik
- Hanya memunculkan layer Pusat Kontrol di atas Game Space (tanpa ganti halaman). Sebelumnya tab ikon pengguna/pengaturan di header ikut menyala seolah
  membuka halamannya; itu dihapus. Animasi muncul (slide + fade .34s) dan hilang (.26s) lebih halus; tap area gelap / tombol X / Back menutup.

### 5. Ikon Profil Pengguna
- Judul "Profil Pengguna" kini punya ikon pengguna di KIRI dan KANAN teks, satu baris (font menyesuaikan lebar kartu; diuji 393 dan 360 px).
  Baris "Layanan Pengguna" tidak diubah (terlalu sempit untuk dua ikon tambahan di layar kecil).

## Update 18: Smart DPI Custom nyata + rapikan kartu Profil Pengguna
**BELUM dikompilasi dan belum dicoba di HP** (tidak ada Android SDK / browser di lingkungan pengerjaan). Yang sudah diuji: sintaks semua
script di `index.html` (Node) dan logika UI (auto-tinggi, validasi, payload) lewat uji tiruan. Kotlin hanya ditinjau manual.

### Smart DPI Custom (LV2) - bukan simulasi lagi
- **File baru** `perf/DisplayCtl.kt`; `BlazeBridge` + `MainActivity` hanya menyambungkan (`displayRead()`, `displayApply(json)`, `density()`).
- **Membaca nilai asli**: `wm size` / `wm density` (baris *Physical* = bawaan HP, *Override* = yang sedang aktif). Jika `wm` tidak terbaca:
  `DisplayMetrics`, `Settings ... display_size_forced / display_density_forced`, `Display.Mode`, `getprop ro.sf.lcd_density`, dan nilai asli yang pernah
  terbaca disimpan (SharedPreferences `display_cfg`). Status `src` = `wm` (pasti) atau `perkiraan`.
  Contoh: DPI HP 350 -> kotak DPI langsung menampilkan 350 dan chip "Asli HP ... 350 DPI".
- **Menerapkan**: `wm size LxT` dan `wm density N` lewat `ShellHub` (Shizuku atau ADB TCP/IP). Dua perintah terpisah, tidak pernah tertukar; hanya kolom
  yang berubah yang dijalankan. Tanpa akses Penuh -> pesan gagal yang jelas (Android memang menolak tanpa izin itu).
- **Verifikasi**: setelah perintah, sistem dibaca ulang (sampai 5x tiap 0,45 dtk) dan dicocokkan. Hanya yang cocok dilaporkan **Berhasil**;
  selain itu **Gagal** + keterangan (mis. perangkat tidak mendukung).
- **Reset**: `wm size reset` + `wm density reset` -> nilai asli HP, lalu dibaca ulang.
- **Validasi** (di web dan diulang di native): Lebar 720-2000, Tinggi 640-4800, DPI 360-900. Batas otomatis dilebarkan bila nilai asli HP di luarnya
  (HP 350 DPI tetap bisa menerapkan 350 / reset).
- **Tinggi**: otomatis = `lebar x tinggi asli / lebar asli` (rasio layar asli). Mengubah Lebar memperbarui Tinggi; mengetik Tinggi manual mematikan AUTO;
  mengosongkan Tinggi atau menekan AUTO menyalakannya lagi. Lebar + Tinggi manual dipakai apa adanya.
- **Tersimpan**: nilai terakhir diterapkan disimpan native (`lw/lh/ld`) dan di `localStorage` (`px-lab.dpl`). Layar selalu membaca ulang dari sistem
  saat dibuka, saat toggle dinyalakan, dan saat aplikasi kembali ke depan.
- **UI**: kartu rounded bergradasi `--accent` tema aktif, angka font Chakra Petch, kotak berisi nilai (tidak kosong), tombol Reset (1) + Terapkan (2),
  status Berhasil/Gagal berwarna, animasi buka kartu, getar kotak saat salah, tombol menyala berkedip saat bekerja; ikut tombol-tekan global.
  Terjemahan EN/PT ditambah. Reduce Motion mematikan animasi baru.
- Dihapus: jalur lama `dpi`/`dpi_reset` di `BlazeBridge` (regex `wm density`) dan panel lama (PASANG DPI / RESET DPI).
- **Peringatan**: ekstrem (DPI sangat rendah/tinggi) bisa membuat layar sulit dipakai. Tombol Reset ada di kartu yang sama; bila layar terlalu kecil,
  reset lewat `adb shell wm size reset; wm density reset`. Tidak ada auto-batal 15 detik (belum diminta).

### Kartu Profil Pengguna
- Jarak username / ID / kode unik dirapatkan: `gap` 10 -> 1px, `line-height` 1.1-1.15, tanpa `space-evenly`; judul ke grup info 12 -> 7px. Ukuran font info tidak diubah.
- Ikon pengguna dipindah ke **kanan teks "Profil Pengguna"**; ikon di chip **GRATIS dihapus**.
- Judul "Profil Pengguna": `font-weight:700 !important` + garis tipis agar setebal teks lain; ukuran `clamp(13px,4vw,17px)` supaya teks + ikon muat satu baris di kartu setengah lebar.
- Posisi kartu, warna tema, gradient, dan fitur lain tidak disentuh.
- Catatan: hanya satu gambar acuan (Smart DPI) yang masuk; "gambar kedua" untuk profil tidak terkirim, jadi susunan mengikuti deskripsi.

## Update 17: perbaikan build GitHub
Belum bisa dikompilasi di lingkungan pengerjaan (tanpa Android SDK/internet). Yang dikerjakan: pembacaan menyeluruh semua
Kotlin/manifest/resource, perbaikan titik berisiko, dan workflow yang selalu menampilkan penyebab gagal.
- **Penyebab gagal build yang sebenarnya**: `MainActivity.setImmersive()` bentrok dengan `Activity.setImmersive(boolean)` bawaan Android (galat `hides member of supertype`). Diganti nama menjadi `setGameImmersive()` (juga di `BlazeBridge`).
- `BlazeLogoView.setColors(LogoColors)`: tipe kembalian ditulis eksplisit (`: Unit`), menghindari galat inferensi pada overload.
- `AdbTcp.connect`: variabel lokal `keys` (sama nama dengan fungsi `keys()`) diganti `kp`.
- `PerfMonitorService.rebuild`: `addView` memakai variabel lokal non-null, bukan properti nullable.
- `gradle.properties`: memori Gradle 3g + batas metaspace, memori daemon Kotlin 2g.
- `app/build.gradle.kts`: `packaging` (abaikan duplikat META-INF) dan `lint.abortOnError=false`.
- `build.yml`: runner `ubuntu-24.04`, SDK platform 34 + build-tools 34.0.0 + lisensi dipastikan, `--stacktrace`.
  Saat gagal: blok "What went wrong", galat Kotlin (`e:`), dan galat AAPT ditampilkan di log + tab Summary run.
  Log lengkap selalu diunggah sebagai artefak `build-log`.

## Update 16: workflow build
- Gradle dikunci ke 8.7 (pasangan AGP 8.5.2); log build sebelumnya memakai Gradle 9.9.3.
- Bila gagal, baris galat Kotlin ditampilkan di akhir log. Belum diuji di GitHub.

## Update 15: perbaikan gagal build
- `AndroidManifest.xml`: `screenOrientation` dihapus dari `configChanges` (nilai tidak sah, ditolak AAPT2).
- `adb_nanti/*.kt` menjadi `*.kt.txt` agar tidak bentrok dengan `AdbShell` di source utama.

## Update 14 (BELUM dikompilasi / diuji di HP)
- Game Space: immersive dipasang ulang di onResume.
- Level dari status nyata (tidak disimpan): Shizuku = LV2, ADB TCP/IP = LV3.
- ADB TCP/IP nyata (`adb/AdbTcp.kt`). Wireless Debugging dan OTG belum berfungsi.
- Pusat Aktivasi bisa dibuka lagi dari kartu Layanan Pengguna.

Tidak ada perubahan desain, tema, warna, atau fitur. Semua perubahan dikerjakan langsung di source asli.

## Penyebab tombol Shizuku tidak bisa ditekan
`assets/index.html`: variabel `BR` (jembatan ke native) dideklarasikan di dalam IIFE X-Lab, tetapi dipanggil dari
scope global (tombol Shizuku, Game Space, game_launch, adb_open). Setiap klik melempar `ReferenceError: BR is not defined`.
Perbaikan: `var BR=window.BR={...}`. Error serupa pada `bat` (HUD Game Space) diperbaiki lewat `window.pxBat`.

## File yang diubah
| File | Perubahan |
|---|---|
| `app/src/main/assets/index.html` | `BR` global, `bat` lintas-scope, label `SHIZUKU AKTIF` (+terjemahan), anti-dobel-ketuk, `pxInsets()`, semua `env(safe-area-inset-*)` -> variabel `--sat/--sar/--sab/--sal`, blok CSS responsif `<style id="px-fit">` |
| `.../adb/ShizukuHelper.kt` | `onTap`: buka app Shizuku / Play Store (`moe.shizuku.privileged.api`) / browser; deteksi status = ping binder + izin; dedupe status |
| `.../MainActivity.kt` | Edge-to-edge, kirim inset ke web, polling status Shizuku 2 dtk, dukung rotasi |
| `.../perf/BlazeBridge.kt` | Toast bila tidak ada app yang bisa dibuka; orientasi kembali bebas setelah Game Space |
| `app/src/main/AndroidManifest.xml` | Orientasi tidak dikunci, resizeable, adjustResize, `<queries>` Play Store + browser |
| `app/src/main/res/values-v28/styles.xml` (baru) | Cutout `shortEdges` |
| `app/src/main/res/values-v30/styles.xml` (baru) | Cutout `always` |

## Catatan teknis
- Tombol berubah jadi "SHIZUKU AKTIF" hanya bila layanan hidup DAN izin sudah diberikan. Layanan hidup tanpa izin tetap "Aktifkan" (ketuk = minta izin).
- Kotlin belum dikompilasi di lingkungan pengerjaan (tanpa Android SDK). Jalankan build lalu periksa log.

## Animasi (native, tanpa pustaka luar)
GSAP, ScrollTrigger, Lenis, dan Motion sudah diganti. Tidak ada lagi file `assets/vendor/`, unduhan CDN, atau langkah unduh di build.
- **Smooth scroll** (pengganti Lenis): `requestAnimationFrame` untuk mouse wheel (posisi mengejar target, bebas-framerate), tween untuk anchor `#id` dan `pxScrollTo()`. Touch/keyboard tetap native. Di tepi atas/bawah wheel dilepas ke native. CSS `scroll-behavior:smooth` jadi cadangan bila JS mati. Scroll tidak dikunci.
- **Card** (pengganti Motion): fade-in + slide-up lewat CSS Animation, delay bertahap (70 md/card) dari IntersectionObserver. Konten yang dirender ulang tidak mengulang animasi.
- **Hover/tekan**: CSS Transition (naik 4px, scale 1.012, bayangan + glow). Sentuh: scale saat ditekan.
- **Judul per kata** (pengganti GSAP + ScrollTrigger): IntersectionObserver + CSS (fade-in + slide-up, stagger 70 md/kata). Hanya jalan saat judul terlihat, memakai transform sehingga layout tidak bergeser.
- `prefers-reduced-motion` mematikan semua animasi. Bila JS gagal, kelas penyembunyi dilepas otomatis agar tampilan tidak kosong.

## Update 2 (biru B, pantauan, geser layer)
- **Biru Laut** kini persis biru gambar B (`#0130f8`), warna polos tanpa gradasi. Teks/ikon memakai `#4a6dff` agar tetap terbaca di latar gelap.
- **Kotak pantauan** (CPU, RAM, Penyimpanan, Jaringan) diperbesar jauh: kartu lebih tinggi, cincin CPU 136px, angka 44-52px, bar lebih tebal.
- **Geser layer**: animasi 0,3 detik. Satu geseran = satu layer; geser sekeras apa pun dari layer 1 hanya ke layer 2, lalu layer 3 (dan sebaliknya), tidak lagi meloncat. Ketuk menu bawah juga 0,3 detik.
  Penyebabnya: scroll-snap bawaan browser bisa melewati layer saat di-fling; kini geseran dikendalikan JS (maksimal 1 layer dari layer awal).

## Update: logo, animasi premium, dan optimasi performa

**Logo BlazeCore**
- Ikon peluncur: huruf B (vektor hasil trace logo asli) di `res/drawable/ic_fg.xml`, plus lapisan monokrom untuk ikon bertema Android 13+.
- Splash pembuka: lockup "BLAZE CORE" (masker PNG di `<style id="px-logo">`) tampil ±0,85 dtk lalu memudar saat card mulai masuk. Dilewati bila Reduce Motion aktif.
- Slot logo kartu Game Corner (`#gcLogo`): huruf B mengikuti warna aksen tema.

**Animasi** (semua hanya `transform/opacity/scale`, jalan di compositor)
- Pembukaan: logo -> header/nav -> card satu per satu (fade + slide-up + scale-in, stagger 65 ms).
- Tombol: scale .96 saat ditekan + ripple dari titik sentuh, kembali halus. Dipasang di `pointerdown` agar instan.
- Card interaktif (`.gi`, `#svc`, `.mode`, `.opt`, `.lr`, `.lg`): scale .97 + elevasi + kembali dengan spring. Card non-interaktif tidak bereaksi.
- Memakai properti CSS `scale` (bukan `transform`) sehingga skew/posisi bawaan elemen tidak tertimpa.
- Reduce Motion: mengikuti `prefers-reduced-motion` dan pengaturan "Hapus animasi" Android (dibaca native, dikirim ke halaman saat dibuka/kembali).

**Performa**
- Loop `requestAnimationFrame` abadi (hanya untuk FPS HUD yang tak dipakai di APK) -> hanya jalan saat HUD FPS benar-benar tampil.
- `applyLang()` tiap detik (jalan-ulang seluruh DOM + bongkar/pasang judul) -> hanya bila bahasa bukan Indonesia, versi ringan, dan ditunda saat pengguna sedang scroll/sentuh.
- `seg()` tidak lagi membangun ulang `innerHTML` tiap detik; timer sesi berbasis jam dinding; semua interval berhenti saat halaman tersembunyi.
- Pindah ke tab Lobi: panggilan native berat (`gameInfo`/`UsageStats`) ditunda sampai slide selesai dan di-cache 15 dtk; daftar game hanya dirender bila berubah.
- Native: WebView di-pause saat Activity tidak terlihat (`onStop/onStart`), WebView dilepas di `onDestroy` (anti-leak), pemulihan bila proses renderer dimatikan sistem, `hardwareAccelerated` eksplisit.
- Hasil ukur di Chromium (CPU 4x lebih lambat, 10 dtk idle): waktu script 145 ms -> 23 ms (Indonesia), 144 -> 68 ms (Inggris).

Catatan: kode Kotlin belum dikompilasi di lingkungan pengerjaan; build via `gradle assembleDebug`.

## Update 3 (Game Space sesuai referensi + BLAZE CORE + immersive)
- **Logo**: teks "GAME CORNER" di kiri atas Game Space diganti logo BLAZE CORE (aset PNG logo yang sama dengan splash, dipakai lewat variabel CSS `--pxlogo`, warna putih-merah + glow). Posisi/ukuran mengikuti slot logo referensi.
- **Immersive fullscreen**: `MainActivity.setImmersive()` menyembunyikan status bar + navigation bar saat Game Space dibuka (geser dari tepi memunculkan sementara), dipulihkan saat ditutup/ditinggalkan, dan disembunyikan lagi bila fokus jendela kembali. Dipanggil dari `BlazeBridge` (`orient`).
- **Tombol berfungsi**: pengaturan game (kartu & tab 4) membuka detail game di atas Game Space; tombol grid berpindah ke game berikutnya; tab Performa/Baterai menampilkan data asli dari `BlazeCore.stats()` (N/A bila tak terbaca); tombol LUNCURKAN tetap membuka game; Power keluar dan memulihkan bar.
- Efek tekan (scale) + glow merah pada LUNCURKAN dan tombol Game Space (transform/filter saja, ringan).
- Tidak ditambahkan angka karangan: pengisi "80 / 560" dan "⚡80" pada referensi tidak ada di data perangkat, jadi tidak dibuat.
- Kotlin belum dikompilasi di lingkungan pengerjaan; jalankan build dan periksa log.

## Update 4 (perbaikan layar, aktivasi 3 level, X-Lab besar, proteksi seleksi teks)
**Layar Game Space**
- Penyebab layout rusak: `<header>` dan `<nav>` Game Space tertimpa CSS global `header{}` (latar gelap, tinggi 64px) dan `nav{}` (fixed di bawah, clip-path). Diganti `<div>` + `role="navigation"`; tab tidak lagi terpotong.
- Aksen Game Space dikunci merah BLAZE CORE (`.gsp{--accent:#ff3a1d}`), tidak ikut tema abu-abu. Logo turun ke posisi referensi, kartu game lebih gelap/hangat dengan cahaya merah di bawah, kartu KECEPATAN CPU dilebarkan (teks tidak terpotong), ID tidak lagi tertutup kartu.

**Aktivasi 3 level (`window.PXACT`, disimpan di localStorage `px-act`)**
- LV1 AWALAN: fitur dasar (Game Space, Kustomisasi Bidik, ANGLE).
- LV2 LANJUTAN: syarat Shizuku aktif. Membuka DPI, Sensitivitas, Akselerator Sentuh, Surface, Bersihkan Cache, dan menu Pengaturan Performa di Game Space.
- LV3 AKTIVASI AKHIR: syarat Akses Penggunaan + "Tampil di atas aplikasi lain" (izin asli, dibaca native lewat `BlazeCore.perms()`, disegarkan tiap aplikasi dibuka kembali). Membuka Optimalkan GoPhone dan Pemantauan ROG.
- Level tertinggi yang dicapai disimpan, jadi tidak kembali ke LV1 saat aplikasi dibuka. Fitur terkunci menampilkan badge "LV n", tidak bisa dinyalakan, dan otomatis dimatikan bila level belum cukup.
- Lembar "Aktivasi BLAZE CORE": ketuk indikator LVL di Game Space, kartu Level Lingkungan di Profil, atau tab Pengaturan Game Space.

**X-Lab**: kartu diperbesar (padding, tinggi min. 168px, ikon 68px dalam tile, judul 21px, deskripsi 15px, jarak 18px), grid otomatis 1 kolom di HP dan 2+ kolom di layar lebar.

**Proteksi seleksi teks**: CSS global `user-select:none` + `-webkit-touch-callout:none`, ditambah guard JS (`selectstart`, `contextmenu`, `dragstart`). Dikecualikan: ID (`#uid`, `#gspId`), input, textarea; ID tetap bisa ditahan, muncul handle, dan Copy.

Tes di Chromium headless lolos: kunci LV, naik LV1→2→3, penyimpanan setelah reload, dan user-select. Kotlin belum dikompilasi.

## Update 5 (App Selector asli + animasi sentuh seluruh tombol)

### App Selector (bottom sheet slide-up, referensi video)
- **Tombol**: "Tambah Game" di Lobi dan tombol grid di Game Space membuka App Selector (overlay slide-up 0,5 dtk, latar digelapkan, tutup dengan X / ketuk latar / tombol Back). Bila Game Space dibuka tanpa game, App Selector langsung terbuka.
- **Isi**: judul APP SELECTOR, ikon, "N Ditambahkan", kolom "Cari Aplikasi" (real-time, berdasarkan nama), tab Semua / Game / Aplikasi / Ditambahkan / Belum Ditambahkan (tab + pencarian bisa digabung). Aksen merah/oranye BLAZE CORE, tidak ikut tema abu-abu.
- **Data asli, tanpa dummy**: `perf/AppCatalog.kt` memakai `PackageManager.queryIntentActivities(MAIN + LAUNCHER)`: hanya aplikasi yang bisa dibuka dari launcher, tanpa duplikat, tanpa BLAZE CORE sendiri. Ikon asli diambil per baris saat terlihat (lazy, PNG 96px, di-cache) supaya daftar panjang tidak menahan layar. Waktu pakai dari UsageStats bila izin Akses Penggunaan aktif (satu query untuk semua aplikasi); bila belum, baris menampilkan package name + tombol kecil untuk meminta izin.
- **Package visibility Android 11+**: manifest memakai `<queries><intent MAIN/LAUNCHER>`. **Tidak** memakai `QUERY_ALL_PACKAGES`.
- **Klasifikasi** (perkiraan, bukan 100% akurat): `ApplicationInfo.category == GAME`, flag `FLAG_IS_GAME` lama, atau Free Fire. Yang tidak pasti masuk "Aplikasi" dan tetap muncul di "Semua".
- **Switch**: ON = menambah ke Game Space, OFF = menghapus dari daftar Game Space saja (tidak pernah uninstall). Mengetuk baris juga menyalakan/mematikan. Jumlah, tab Ditambahkan, dan daftar Lobi langsung diperbarui. Batas 10 aplikasi mengikuti penghitung "x / 10" yang sudah ada (konstanta `MAXG` di `px-asel-js`).
- **Penyimpanan**: daftar package name di `localStorage` kunci `px-apps`. Saat aplikasi dibuka dan saat App Selector dibuka, entri yang sudah di-uninstall dibersihkan (`stillInstalled`). Migrasi satu kali: Free Fire yang terpasang tetap ada di Lobi seperti sebelumnya.
- **LUNCURKAN**: memakai package name aplikasi yang dipilih lewat launcher intent; gagal/tidak ada -> toast, tanpa crash.
- Menghapus game yang sedang terbuka di Game Space menutup Game Space. Nama aplikasi asli tidak ikut diterjemahkan oleh sistem bahasa.
- Perubahan perilaku: tombol grid di Game Space sebelumnya berpindah ke game berikutnya; kini membuka App Selector sesuai spesifikasi. Berpindah game lewat daftar Lobi.

### Animasi tombol & sentuhan (seluruh tombol)
- **Tekan** 110 ms: scale .96 (kartu .97) + opacity turun ringan (x0,86; kartu x0,93, dihitung dari opacity dasar sehingga tombol redup/terkunci tetap proporsional) + ripple dari titik sentuh.
- **Lepas** 200 ms: kembali ke ukuran/opacity normal dengan easing halus (tanpa overshoot berlebihan; spring pendek hanya untuk kartu).
- **Glow** tombol utama (LUNCURKAN, Game Space, Tambah Game, `.btn`, `.pill`, tombol aktivasi, tab pengaturan Game Space): cahaya luar + dalam mengikuti warna tema (merah di Game Space); glow dalam tetap terlihat pada tombol ber-clip-path. Cahaya tipis saat diam hanya ditambahkan pada tombol yang tidak ber-clip-path.
- Hanya `scale/opacity/box-shadow` pada elemen kecil; dipasang di `pointerdown` (tanpa menunda klik); dibatalkan bila jari menggeser >10px. Mati otomatis pada `prefers-reduced-motion` dan "Hapus animasi" Android.
- Cakupan: seluruh `button`, `[role=button]`, switch, tab navigasi, tab filter, X, kartu/baris yang bisa diketuk, chip waktu main. Daftar elemen yang bisa diklik diperiksa otomatis; yang tidak dianimasikan hanya latar gelap (scrim) dan slider geser.

### File
`perf/AppCatalog.kt` (baru), `perf/PlayTime.kt` (+`minutesMap`), `perf/BlazeBridge.kt` (+`installedApps/refreshApps/appIcon/stillInstalled`, peluncuran lebih aman), `AndroidManifest.xml` (+queries launcher), `assets/index.html`.

### Pengujian
Diuji di Chromium dengan `BlazeCore` tiruan (36 skenario App Selector + 16 skenario animasi, termasuk reload & uninstall simulasi). **Kotlin belum dikompilasi dan belum dicoba di perangkat** (tidak ada Android SDK di lingkungan ini): jalankan build, lalu coba pada HP: daftar aplikasi, ikon, waktu pakai, dan LUNCURKAN.

## Update 7 (Swipe halus + transisi layer sesuai video referensi)

Hanya `app/src/main/assets/index.html` yang berubah. Kotlin, manifest, desain, tema, dan fitur lain tidak disentuh.

### Hasil analisis video (header 720x178, 148 frame)
- Konten halaman bergeser horizontal **mengikuti jari** (1:1); header **diam** selama jari menggeser.
- Header (judul, subjudul, chip ID / versi / LV + Lanjutan, ikon gear) **crossfade di tempat ±250 ms**, dimulai saat geseran melewati sekitar separuh jalan, bukan saat jari dilepas. Judul tanpa subjudul turun ke tengah vertikal, chip kanan menyesuaikan lebar.
- Dilepas -> halaman melambat halus ke posisi akhir tanpa overshoot yang terlihat; geseran yang dibatalkan kembali ke posisi awal dengan easing keluar.
- Urutan halaman di video: Profil - Lobi - "Game-Labs". Di proyek ini tab ketiga bernama **X-Lab**; namanya tidak diubah.

### Pager (diganti: `scrollLeft` -> transform)
- Posisi halaman = `translate3d` (compositor), bukan `scrollLeft`; tidak ada layout/reflow per frame. `will-change` hanya aktif saat bergerak (`.pager.mv`); saat diam tidak ada layer tambahan dan halaman lain `visibility:hidden` (tidak ada halaman bertumpuk, tidak ada celah kosong).
- **Mengikuti jari 1:1**, mulai dari titik kunci arah (slop 8 px). Arah dikunci: dominan vertikal -> scroll native tidak diganggu; dominan horizontal -> geser halaman.
- **Dilepas**: tujuan ditentukan oleh jarak + kecepatan (proyeksi 140 ms; komit bila >= 25% lebar, atau lemparan > 0,32 px/ms dan > 14 px). Lemparan berlawanan arah = batal. Geseran pendek = kembali. Maks. 1 layer per geseran.
- **Spring snap** (bentuk tertutup, bebas-framerate): frekuensi 17 rad/s, redaman 0,84; sampai 99,5% sekitar 220-270 ms, overshoot < 1% (±3 px). Kecepatan jari diwariskan ke spring; ketuk tab beruntun melanjutkan kecepatan yang sama.
- Rubber-band di tepi (layer pertama/terakhir), maksimal 14% lebar, lalu kembali dengan spring.
- Fade ringan: halaman yang keluar/masuk turun sampai opacity 0,78 (`PXC.fade`).
- Tombol navigasi bawah memakai spring yang sama (satu mekanisme untuk gesture dan tombol). `goTo(i)` tetap tersedia untuk kode lain (anchor, dsb.).
- Tidak mengganggu: scroll vertikal, `input/textarea/select`, elemen `touch-action:none` (slider), kontainer scroll horizontal, `[data-noswipe]`. Ketukan dengan getaran jari < 8 px tetap menjadi klik; klik setelah geseran ditelan 350 ms (tidak ada tombol tertekan tanpa sengaja).
- Reduce Motion (`prefers-reduced-motion` / "Hapus animasi" Android): halaman tetap mengikuti jari, tetapi snap seketika dan tanpa crossfade.

### Header (satu mekanisme untuk semua halaman)
- `setTab(i)` dipanggil saat geseran melewati ±50% (histeresis 44-56% supaya tidak bolak-balik) atau saat tombol ditekan. Mengganti: judul (ghost lama keluar + judul baru masuk), subjudul "By Blaze Core" (Lobi), chip ID / LV / Versi, ikon gear, dan menyalin ID/level terbaru.
- Animasi header memakai Web Animations API (opacity + transform, 260 ms, easing `cubic-bezier(.22,1,.36,1)`), blur dihapus. `PXC.drift = 10` px menggeser judul/chip sedikit searah geseran; **ubah ke 0** untuk crossfade murni persis seperti video.
- Ikon gear tidak lagi `display:none` mendadak: memudar + mengecil, dan chip kanan bergeser (transform) mengisi/melepas slotnya, tanpa lompatan layout.
- Perbaikan kecil: panggilan pertama `setTab(0)` kini dijalankan saat start, sehingga perpindahan pertama dari Profil pun beranimasi (sebelumnya dilewati).

### Komponen halaman
- Card, ikon, dan teks ikut bergerak bersama halaman (satu layer). Saat halaman Lobi/X-Lab pertama kali muncul lewat geseran/tombol, card dan judul langsung tampil bersama halaman (`window.pxReveal`) dan tidak lagi masuk satu per satu dengan delay bertahap; animasi pembukaan aplikasi (Profil) tidak berubah. Kembalikan dengan `PXC.reveal=false`.

### Parameter (objek `PXC` di awal blok pager, satu tempat)
`hdr:260` ms, `drift:10` px, `lock:8` px, `commit:.25`, `flick:.32` px/ms, `proj:.14` s, `rb:.14`, `wn:17`, `z:.84`, `vmax:7`, `fade:.22`, `reveal:true`.

### Pengujian (Chromium headless, viewport 390x844, sentuhan nyata lewat CDP)
Lulus: geser lambat 45% (komit), geseran pendek 60 px (kembali), flick cepat (komit), lemparan keras (tetap 1 layer, lalu layer 3), rubber-band kedua tepi, lemparan berbalik (batal), histeresis header, ketuk tab (224-268 ms, overshoot 0,77%, tanpa celah kosong di setiap frame, hanya 1-2 halaman terlihat), ketuk tab beruntun, menangkap halaman yang sedang bergerak, rotasi layar, Reduce Motion, scroll vertikal normal, geser di atas slider tidak memindahkan halaman, klik tombol normal, klik tidak terpicu setelah geseran, tombol Lobi (Tambah Game) berfungsi. Dengan CPU diperlambat 4x: median frame 16,7 ms (60 FPS), p95 33 ms.
**Belum diuji di perangkat Android sungguhan** (WebView asli, RAM terbatas) dan Kotlin tidak berubah/belum dikompilasi di sini. Coba pada HP: geser pelan, geser cepat, lepas sebelum batas, ketuk tab, scroll vertikal, dan semua tombol.

## Update 9 (Pusat Kontrol menggantikan App Selector di Game Space)

Hanya `app/src/main/assets/index.html` yang berubah (CSS `<style id="px-cc">`, panel `#gzcc` di dalam `.gz`, JS kecil di dekat `#gspApps`).

- **Tombol 9 titik** di Game Space kini membuka panel **Pusat Kontrol** (slide-up 0,32 dtk, latar digelapkan, ikon tab Pengaturan menyala selama panel terbuka). Tutup dengan X, ketuk latar gelap, tombol Back, atau menekan tab/Power.
- **Isi (4 kartu, mengikuti referensi)**: VISUAL · Pengatur DNS & Latensi (saklar MATI/HIDUP), VISUAL · Monitor Sesi (saklar MATI/HIDUP), KONFIGURASI · Setelan Sentuhan, KONFIGURASI · Setelan Tampilan. Aksen merah BLAZE CORE; ukuran memakai skala `--p` yang sama dengan layar Game Space.
- **Fungsi belum dipasang** (sesuai permintaan). Mengetuk kartu hanya menampilkan toast "Fungsi belum dipasang"; status saklar disimpan di `localStorage` kunci `px-cc`.
- **Tempat memasang fungsi nanti**: objek `window.PXCC.h` (di blok "Pusat Kontrol" dekat `#gspApps`):
  `PXCC.h.dns=function(on){...}`, `PXCC.h.monitor=function(on){...}` (dipanggil dengan true/false),
  `PXCC.h.touch=function(){...}`, `PXCC.h.display=function(){...}`.
- **App Selector tidak dihapus**: hanya tidak lagi dibuka dari tombol 9 titik. Masih dipakai tombol "Tambah Game" di Lobi dan saat Game Space dibuka tanpa game, karena itu satu-satunya cara menambah game. Mau dihapus total? Bilang saja.
- Diuji di Chromium headless (buka/tutup, saklar, tab, tanpa galat JS). Belum dicoba di HP; Kotlin tidak berubah.

## Update 10: tata letak layer 1 (Profil) mengikuti foto acuan
Hanya `assets/index.html` yang diubah; ikon, tema, gradasi dinamis, font, dan fungsi tetap. Semua ID lama dipertahankan.
- Urutan baru: Skor Lingkungan (kartu sendiri + watermark logo B) -> Profil Pengguna + kartu paket (BELI / PERBARUI) -> Layanan Pengguna -> Informasi Sistem (+ chip versi) -> CPU / RAM / Penyimpanan -> Jaringan -> Dukung Kami.
- Layanan Pengguna: judul, chip Tingkat Lanjutan, tombol bulat, timer besar "Waktu Aktif", chip PID / UID / VER.
- Ketuk kartu / chip / tombol Layanan Pengguna: tombol beranimasi (menciut, membesar, glow, panah bergerak ±0,3 dtk), lalu layer aktivasi terbuka. Tombol menyala saat Shizuku aktif. Reduce Motion: langsung terbuka tanpa animasi.
- Angka Skor Lingkungan memakai warna aksen (tidak putih). Terjemahan EN/PT ditambah untuk teks baru.


## Update: logo Combination Mark baru (vektor, warna bisa diubah)
Logo lama (masker PNG base64 ±28 KB) diganti logo baru hasil trace ke vektor, dipisah jadi 3 lapis supaya tiap bagian punya warna sendiri:
- `--lg-sym` simbol B, `--lg-tag` tulisan GAME TOOLS, `--lg-name` tulisan BLAZE CORE.
- Bawaan: B mengikuti warna tema (di splash memakai `--strong`, di Game Space merah aksen), tulisan putih.
- Override global: `--lg-sym-u / --lg-tag-u / --lg-name-u`, diatur lewat `BlazeLogo.set({sym,tag,name})`, `BlazeLogo.reset()`, `BlazeLogo.get()`. Nilai `#RRGGBB`, `null` atau `'auto'` = kembali otomatis. Tersimpan di localStorage `px-logo-c`.
- Bisa dipanggil dari Kotlin: `web.evaluateJavascript("BlazeLogo.set({sym:'#ff3a1d'})", null)`.
- UI: Pengaturan > bagian baru "Warna Logo" (pratinjau, 9 warna + Otomatis + input hex per bagian, tombol "Kembalikan ke Otomatis"). Terjemahan EN/PT ditambahkan.
- Dipakai di: splash pembuka, kiri atas Game Space (`<symbol id="bc-logo">` dipakai lewat `<use>`; `bc-mark` = simbol B saja).
- Native: `res/drawable/logo_combination.xml` (+ `logo_sym/logo_tag/logo_name` di colors.xml) untuk layar native.
- Ikon peluncur tidak diubah (bentuk B sama dengan logo baru).

## Update 12: kartu X-Lab sedang, jarak atas Profil, logo native (Kotlin)
Perubahan kecil di `assets/index.html` + modul logo native baru. Desain halaman lain, tema, dan fungsi tidak diubah.

**X-Lab (ukuran sedang)** - hanya blok CSS `X-Lab` (selector `.lbc`, `#lbList`, `.lbic`, `.lbfh`, `.lbpi`):
| | sebelum | sesudah |
|---|---|---|
| tinggi min. kartu | 168px | 116px |
| padding | 24 / 22px | 18px (16px di HP <=420px) |
| ikon (kotak / gambar) | 68 / 38px | 54 / 30px (48 / 27px di HP kecil) |
| judul / deskripsi | 21 / 15px | 18 / 14px (17 / 13.5px di HP kecil) |
| jarak antarkartu / isi | 18 / 18px | 14 / 14px |
Radius 24px, border, warna, gradasi, ikon, watermark, dan seluruh isi/fungsi kartu tetap. Kolom grid minimum 320px (1 kolom di HP, 2+ di layar lebar).

**Profil**: kartu paling atas (Skor Lingkungan) diberi `margin-top: clamp(10px, 2vh, 18px)` (`#v-profile .env`), jadi tidak mepet judul "Profil" di HP maupun landscape. Ukuran/posisi/desain lain tetap.

**Logo native (tanpa WebView)** - paket baru `com.blazecore.logo`:
- `BlazeLogoView`: custom View yang menggambar logo (3 lapis: simbol B, GAME TOOLS, BLAZE CORE) lewat `Canvas.drawPath`, even-odd, anti-alias. Vektor, jadi tajam di semua density. Path dihitung ulang hanya saat ukuran berubah; `onDraw` tanpa alokasi. Data path = `LogoPaths.kt`, dibuat dari `res/drawable/logo_combination.xml` (bentuk, proporsi 1468:404, dan warna sama dengan logo web).
- `LogoSplash`: layar pembuka native di atas WebView (menggantikan splash logo web). Logo masuk (fade + scale), bertahan sampai halaman web tampil, lalu memudar 0,41 dtk (timeline meniru splash web 0,86 dtk). Hanya alpha/scale pada satu view (layer GPU), tidak menerima sentuhan, ada batas aman 3,5 dtk. Dilewati bila "Hapus animasi" Android aktif.
- `LogoStyle`: warna logo disimpan di SharedPreferences. Halaman web mengirim warna efektif (tema + Pengaturan > Warna Logo) lewat `BlazeCore.logoColors()` (`BlazeLogo.sync()`), jadi logo native mengikuti tema pada pembukaan berikutnya. Bawaan = tema abu-abu + tulisan putih.
- Web: `BlazeCore.nativeSplash()` -> kelas `html.pxns` menyembunyikan `#pxsplash` agar tidak dobel (elemennya tetap ada sehingga jeda animasi card tidak berubah). Di browser biasa (tanpa APK) splash web tetap jalan.
- Tetap di WebView (bagian tata letak HTML): logo di kiri atas Game Space dan pratinjau "Warna Logo" di Pengaturan.

Kotlin belum dikompilasi dan belum dicoba di perangkat (tidak ada Android SDK di lingkungan pengerjaan): jalankan build lalu periksa splash, tampilan X-Lab, dan jarak atas Profil di HP.

## Update 13: kartu Layanan Pengguna tidak bisa ditekan
Hanya `assets/index.html`. Layer "Pusat Aktivasi" tidak bisa dibuka lagi.
- Kartu `#svc` (Layanan Pengguna): `pointer-events:none`, bukan `role=button` lagi, tanpa efek tekan/hover/fokus. Tombol "Tingkat Lanjutan" dan panah di dalamnya ikut tidak bisa ditekan. Tampilan (timer, PID/UID/VER, glow saat Shizuku aktif) tidak berubah.
- Chip "LV.n Lanjutan" di header (dulu memanggil `#adv.click()` untuk membuka layer itu) juga tidak bisa ditekan.
- Fungsi `fireSvc` dan semua pengikat klik/keyboard yang membuka layer dihapus. Markup `#sheet` sengaja dibiarkan (tersembunyi, `inert`) karena elemen di dalamnya (`#shzb`, `#ses`, `#wlOpen`, dst.) masih dirujuk kode status Shizuku/ADB.
- Tidak diubah: lembar "Aktivasi BLAZE CORE" (3 level) tetap terbuka dari kartu Skor Lingkungan dan indikator LVL di Game Space.

## Update 13: lembar "Aktivasi BLAZE CORE" dihapus, kartu Skor Lingkungan tidak bisa ditekan
Hanya `assets/index.html`.
- **Lembar "Aktivasi BLAZE CORE" dihapus total**: markup `#actSheet`, CSS `.act*`, `actRender/actOpen`, dan handler tombolnya. Logika level (`PXACT`: LV1-3, penyimpanan, penguncian fitur) **tetap**, hanya layar/lembarnya yang hilang.
- **Kartu Skor Lingkungan** (`.envtx`) tidak lagi membuka apa pun: kursor penunjuk dan animasi tekan dilepas.
- Pemicu lain ikut dibersihkan agar tidak ada tombol mati: indikator `LVL n/3` di Game Space kini hanya penanda (bukan tombol), dan tombol "AKTIVASI · LV n/3" di panel tab Pengaturan Game Space dihapus.
- Tombol Back tidak lagi memeriksa lembar aktivasi.

## Update 14: App Selector menjadi "TAMBAHAN APLIKASI", warna dinamis, "By Bradx"
Hanya `assets/index.html` (CSS `#px-asel` dan markup `#aselSheet`).
- **Nama**: judul lembar kini `TAMBAHAN APLIKASI` (aria-label ikut diganti).
- **Header**: ikon titik-titik (3x3) dihapus; di posisinya kini tombol **X** (`#aselX`, 46px) untuk menutup lembar. X yang lama di kanan dihapus agar tidak dobel. Tutup lewat X, ketuk latar, dan tombol Back Android tetap berfungsi.
- **Warna dinamis**: semua warna merah tetap (`#ff3a1d`, `#ff6a3d`, `#ff7a52`, `#ff8a66`) dan override `--accent/--strong/--on` di lembar dihapus; kini memakai `--accent`, `--strong`, `--on` dari tema aktif (Abu, Oren, Biru, Hijau). Tab aktif memakai `--on` supaya teks tetap terbaca di tiap aksen (putih di Biru, gelap di lainnya).
- **Responsif**: ukuran judul `clamp(15px, 5vw, 20px)` supaya muat di layar sempit; diuji 360x740 dan landscape 800x360, tanpa scroll horizontal.
- **Subjudul Lobi**: "By Blaze Core" menjadi "By Bradx".
- Tidak diubah: pencarian, tab filter, daftar aplikasi, penyimpanan `px-apps`, layer lain.
Diuji di Chromium (tanpa APK): buka/tutup lewat X, Back, ketuk latar; 5 tab; 4 aksen. Kotlin tidak disentuh.

## Update 15: tombol on/off X-Lab dikunci sejajar
Hanya `assets/index.html` (CSS kartu fitur X-Lab, `.lbfh` / `.lbfx`).
- Header kartu kini grid 3 kolom (ikon | teks | tombol). Kolom tombol selalu menempel di tepi kanan kartu, jadi semua tombol on/off sejajar, baik deskripsi 1 baris (mis. Akselerator Sentuh) maupun 3 baris, juga pada kartu terkunci (badge LV) dan kartu dengan tombol reset (Kustomisasi Bidik).
- Diuji di Chromium pada lebar 320, 360, 412, dan 800 px: jarak tombol ke tepi kanan kartu sama untuk ke-9 kartu.
- Tombol X di sisi kanan lembar TAMBAHAN APLIKASI sudah dihapus sejak Update 14 (kini hanya X di kiri). Bila masih tampil di HP, berarti APK yang terpasang masih build lama: build ulang dari zip ini.

## Update 1.0 (blaze update1.0): kartu Profil Pengguna & Membership
Hanya `assets/index.html` (markup `.pr2`, CSS blok "Update 1.0", JS salin ID).
- **Membership (kanan)**: urutan dari atas: ikon pengguna + badge GRATIS, **ID teks biasa + ikon Copy**, "Berlaku Sampai: Selamanya", tombol BELI / PERBARUI. Kotak/input ID dihapus. Id elemen `#uid` dan `#copy` dipertahankan, jadi chip ID di header tetap menyalin.
- **Salin ID**: `pxCopyText()` memakai Clipboard API, lalu cadangan `execCommand('copy')` bila API tidak tersedia di WebView (halaman dimuat dari `file:///android_asset`). Toast "ID disalin" / "Gagal menyalin ID".
- **Profil Pengguna (kiri)**: judul + 3 baris teks kecil (kode akun, `ID : n`, kode unik panjang). Tidak bisa diseleksi/disalin (`user-select:none`, blok event copy/cut/dragstart), tanpa ikon Copy/Paste dan tanpa "Verified Access".
- **Data kartu kiri**: aplikasi belum punya sumber data akun, jadi nilainya diturunkan stabil dari ID (`pxProfFill()` di JS). Untuk data asli, isi `window.PXP = {user, id, code}` sebelum halaman dimuat.
- **Tema**: gradient, border, ikon, dan teks kedua kartu memakai `--accent/--strong/--on` (diuji Abu, Oren, Biru, Hijau).
- Responsif diuji 320, 360, 411 px: tinggi kedua kartu sama, tanpa teks terpotong atau scroll horizontal. Kotlin dan fitur lain tidak diubah.

## Update 16: Card Kecepatan CPU utuh + X-Labs tanpa LV (akses = Wireless Debugging + Shizuku)

### A. Card Kecepatan CPU (Game Space)
- **Penyebab**: kartu punya lebar tetap `175*--p` (inline style) sementara judul `KECEPATAN CPU` memakai `white-space:nowrap`, dan `.gz-c` memakai `clip-path`. Judul lebih lebar dari isi kartu, jadi bagian kanannya terpotong oleh clip-path.
- **Perbaikan** (hanya `.gz-sd`): lebar tetap inline dihapus; `width:max-content; min-width:205*--p; max-width:260*--p`. Kartu kini melebar sesuai isi (juga untuk terjemahan yang lebih panjang) dan tetap menempel di kanan karena `.gz-cards` berjangkar `right`. Tinggi, warna, radius/potongan sudut, gauge, dan kartu Ping/Suhu tidak diubah.
- Diukur di Chromium pada 640x360, 800x360, 915x412, 1280x560: seluruh kartu di dalam layar, tidak bertabrakan dengan kartu lain.

### B. Sistem LV dihapus
- `ACT.lv/NAME/ok(n)`, `LVM`, `data-lv`, lencana "Perlu Aktivasi", toast "Terkunci - butuh LV n", tombol "PENGATURAN PERFORMA - LV 2", `BlazeCore.level()` dihapus.
- Chip header "LV.n Lanjutan" -> "X-LABS Aktif/Sebagian/Siaga". Kartu Skor Lingkungan: "Akses X-Labs n / 2". Indikator Game Space: "X-LABS n/2".
- **Syarat akses baru** (`adb/XLabsAccess.kt`): X-Labs terbuka hanya bila Wireless Debugging tersambung DAN Shizuku berjalan + izin diberikan. Izin Android lain (Tampil di atas aplikasi lain, Akses Penggunaan) dilaporkan terpisah dan tidak dianggap otomatis ada.
- Selama belum lengkap: banner status (Shizuku / Wireless Debugging) di atas daftar, kartu redup, toggle nonaktif. Native juga menolak perintah fitur bila akses belum lengkap (bukan hanya UI).

### C. Status koneksi otomatis
- Tiap 2 dtk (layar tampil): cek Shizuku, detak `echo` ke Wireless Debugging (soket mati diam-diam ikut terdeteksi), halaman diberi tahu (`PXACT.sync()`).
- Sambung ulang otomatis Wireless Debugging bila sebelumnya pernah dipasangkan dan opsinya masih menyala (tanpa kode baru, jeda 10 dtk).
- Koneksi putus: X-Labs menutup, Pemantauan ROG berhenti, toast status. Tersambung lagi: X-Labs terbuka dan Pemantauan ROG yang tadi menyala dilanjutkan.

### D. Go Phone (`perf/GoPhone.kt`) - sekarang benar-benar menjalankan perintah
- Freezer scheduler (`settings global cached_apps_freezer`, Android 11+), Max Cached (`device_config activity_manager max_cached_processes=128`, Android 12+), Memory Compaction (`use_compaction`, Android 11+), Imperceptible Kill (`proactive_kills_enabled`, Android 12+).
- Nilai asli disimpan dulu, tiap nilai dibaca ulang untuk dibuktikan, dimatikan = nilai asli dikembalikan. Hasil per opsi (aktif / tidak didukung / gagal) tampil sebagai pesan; bila gagal total toggle kembali mati.
- Catatan: ROM tertentu bisa mengabaikan flag ini; yang dibuktikan adalah nilainya tersimpan di sistem.

### E. Pemantauan ROG
- CPU: `/proc/stat` diblokir Android 8+ untuk aplikasi biasa; kini dibaca lewat shell Shizuku/ADB (angka asli, bukan perkiraan frekuensi). Tanpa shell tetap pakai rasio frekuensi.
- Semua pembacaan sampel dipindah dari thread utama ke thread latar (shell tidak lagi bisa membekukan overlay).
- Layanan monitor berhenti sendiri bila akses terputus >= 3 tik; layanan yang dihidupkan ulang sistem memakai akses yang masih tersambung. FPS tetap N/A bila tidak terbaca.

### F. Bersihkan Cache
- Kini nyata: `pm trim-caches` lewat shell; jumlah MB dibebaskan ditampilkan bila terbaca.

### G. Batas yang jujur
- Patch Sensitivitas, Akselerator Sentuh, Pelempar Permukaan, ANGLE Rendering belum punya implementasi native di build ini. Sebelumnya toggle-nya "menyala" tanpa efek; kini muncul pesan "belum tersedia" dan toggle kembali mati. DPI Smart Custom dan Kustomisasi Bidik tidak diubah.
- Kode Kotlin ditulis tanpa kompilator di lingkungan ini (belum diuji build/HP). Build lewat GitHub Actions dan uji di perangkat.

## Update 17: LV kembali, 2 level, Shizuku ATAU Wireless Debugging
- Banner "Hubungkan Shizuku dan Wireless Debugging..." dihapus.
- LV 1 = belum tersambung (terkunci); LV 2 = terbuka bila Shizuku ATAU Wireless Debugging tersambung (tidak harus keduanya). Indikator LV di header, kartu Lingkungan, dan Game Space memakai n / 2; lencana kartu terkunci "Perlu LV 2".
- Native (`XLabsAccess.unlocked()`) memakai aturan yang sama. Pemantauan ROG berhenti hanya bila keduanya putus.

## Update 18: elemen identitas global "By Bexzone" + ID (kanan atas)
- Satu elemen `#pxIdent` (position:fixed) di luar `.app`: tidak ikut bergeser/dibuat ulang saat Layer 1/2/3 berganti. Posisi diukur sama di ketiga layer.
- Kiri: teks "By Bexzone" redup; kanan: ID di kotak kecil berlatar `--accent` tema aktif (Abu/Oren/Biru/Hijau). ID disalin otomatis dari `#uid` (MutationObserver).
- Jarak dari status bar: `top = --sat + 4px`. Chip header (V1.0 / ID / LV) digeser turun 14px agar tidak bertabrakan. Subjudul lama "By Bradx" disembunyikan supaya tidak dobel.

## Update 19: warna angka indikator Profil diseragamkan + label "Perlu Aktivasi"
- Penyebab beda warna: angka (GHz, %, RAM, Penyimpanan, ping) memakai `--pl` (= `--strong`, versi terang), sedangkan cincin, segmen, bar, ikon, dan chip memakai `--pi` (aksen 90%). Kini semua memakai satu variabel `--pi` (turunan `--accent` tema Pengaturan), jadi otomatis ikut berubah saat tema diganti. Nilai, perhitungan, ukuran teks, layout, dan animasi tidak diubah. Skor Lingkungan tetap memakai `--pl` seperti sebelumnya.
- Label kartu terkunci "Perlu LV 2" diganti: ikon gembok di kiri + teks "Perlu Aktivasi" (kamus EN: "Requires Activation", PT: "Requer Ativação"). Ikon dan teks satu warna `--strong` (mengikuti tema), sejajar tengah horizontal dan vertikal. Ukuran 10px/ikon 11px supaya lebar label tetap ~90px dan layout kartu tidak bergeser. Logika penguncian, level, dan aktivasi tidak diubah (toast "butuh LV 2" dan tombol "PENGATURAN PERFORMA · LV 2" di Game Space belum diubah).

## Update 20: header — judul menu sejajar baseline dengan "By Bexzone" + ID
- Nama menu diganti: Lobi -> Game, X-Lab -> Game Labs (tombol navbar bawah + judul header, lewat `data-t`). Toast "X-Labs terbuka" ikut menjadi "Game Labs terbuka". Struktur navigasi, `data-v`, dan fungsi menu tidak diubah.
- Judul (Profil / Game / Game Labs) kini satu ukuran: `--hdr-fs` = `calc(63 * 100vw / 1080)` (63 pada kanvas desain 1080 lebar; ~22,75px di layar 390). Untuk mengganti ukuran cukup ubah satu variabel itu di `<style id="px-header">` (mis. `63px` bila yang dimaksud piksel CSS literal).
- Baseline judul disamakan dengan baseline teks "By Bexzone" dan ID oleh `pxHdrAlign()` (`<script id="px-header-js">`): mengukur baseline nyata lalu mengisi `--hy`; dijalankan saat load, font siap, resize, dan rotasi. `--idw` menyisakan ruang di kanan agar judul tidak menabrak identitas. Warna, font, ikon, dan animasi pergantian judul tidak diubah.

## Update 21 — Slider, ID header, Skor Lingkungan
- Slider (semua `input[type=range]`, X-Lab horizontal & vertikal): kepala slider satu warna gelap, versi gelap dari warna tema (`--accent`), tanpa warna lain; ukuran/bentuk/border/interaksi seragam. Track aktif tetap `--accent`, track tidak aktif tetap `--track`. Ditekan/digeser: cincin highlight tipis. Otomatis ikut tema.
- ID di samping "By Bexzone" (header) bisa ditekan untuk menyalin ID (toast "ID disalin"); area sentuh diperluas.
- Skor Lingkungan: kartu gradasi warna tema aktif, pekat & mencolok; angka skor dan ring indikator lebih terang dari kartu. "Level Lingkungan" + indikator segmen dihapus; ring dan teks diperbesar mengisi ruang kosong (tinggi kartu tetap).
