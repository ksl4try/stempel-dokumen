# Rencana Tugas — Stempel Dokumen

> Daftar tugas implementasi v1.0, diturunkan dari [PRD.md](./PRD.md) dan [FITUR.md](./FITUR.md). Dokumen ini adalah tracker kerja; centang kotak saat tugas selesai.

| Atribut | Nilai |
|---|---|
| Versi | 1.0 |
| Tanggal | 30 Desember 2026 |
| Proyek target | folder repo ini |
| Cakupan | v1.0 — hardening visual Poin 1, tanpa QR/tanda tangan digital |
| Jumlah tugas | 32 tugas implementasi + 1 tugas dokumen |

**Konvensi:**

- Status: `[ ]` belum, `[~]` sedang dikerjakan, `[x]` selesai.
- Ukuran: **S** ≤ ±0,5 hari-orang ideal · **M** ±1 hari · **L** ±2 hari. Ini bobot relatif untuk urutan kerja, bukan tenggat kalender.
- **Dep** = tugas prasyarat. **Trace** = fitur/requirement terkait.
- **Definition of Done global:** deliverable ada; seluruh AC tugas lulus; test terkait lulus tanpa di-skip; tidak menambah izin/jaringan/dependensi terlarang; tidak ada log data sensitif; dokumen diperbarui bila perilaku berubah.
- **Status per 30 Desember 2026:** seluruh 33 tugas (`T-000`, `T-101`–`T-605`) **selesai** dan dicentang; ringkasan serah terima ada di bagian [Serah Terima (T-605)](#serah-terima-t-605).

---

## Ringkasan Fase

| Fase | Fokus | Tugas |
|---|---|---|
| 1 | Fondasi proyek & guard privasi | T-101 … T-105 |
| 2 | Domain, layout, dan mesin stempel | T-201 … T-206 |
| 3 | Pipeline gambar, preview controller, penyimpanan | T-301 … T-304 |
| 4 | UI, state, alur simpan, aksesibilitas | T-401 … T-407 |
| 5 | Pengujian, E2E, QA visual | T-501 … T-505 |
| 6 | Rilis, audit, dokumentasi, serah terima | T-601 … T-605 |

---

## Fase 0 — Dokumen Perencanaan

- [x] **T-000 — PRD, spesifikasi fitur, dan rencana tugas** · `S`
  - Deliverable: `docs/PRD.md`, `docs/FITUR.md`, `docs/TASKS.md` di folder repo ini.
  - AC: ketiga dokumen dipindahkan dari folder plan dan konsisten; hanya Poin 1 yang tercakup; tidak ada klaim "kebal edit".

---

## Fase 1 — Fondasi Proyek

- [x] **T-101 — Scaffold proyek & baseline build** · `M` · Dep: — · Trace: semua
  - Deliverable: proyek Gradle Kotlin DSL di folder repo ini; satu modul `:app`; paket `com.stempeldokumen.app`; label **Stempel Dokumen**; minSdk 29, compileSdk/targetSdk 36; Jetpack Compose + Material 3 via version catalog; Gradle wrapper; `.gitignore` (build, `.gradle`, `local.properties`, keystore, `keystore.properties`); JDK 21 Android Studio dipakai lewat konfigurasi lokal yang tidak di-commit; ketiga dokumen sudah tersedia di `docs/`.
  - AC: `assembleDebug` sukses; APK terpasang dan terbuka di AVD `Medium_Phone_API_36.1`; tidak ada dependensi jaringan/analytics.

- [x] **T-102 — Konfigurasi manifest privasi & backup** · `S` · Dep: T-101 · Trace: F-09, NFR-01, NFR-02, NFR-03
  - Deliverable: manifest tanpa `<uses-permission>`; `android:allowBackup="false"`, `android:fullBackupContent="false"`, `android:dataExtractionRules` yang mengecualikan seluruh data; tidak ada `usesCleartextTraffic` yang diperlukan.
  - AC: manifest debug & rilis tidak mendeklarasikan izin apa pun; aturan backup terpasang dan terbaca di merged manifest.

- [x] **T-103 — Guard build: verifikasi nol izin** · `S` · Dep: T-101, T-102 · Trace: F-09, NFR-01
  - Deliverable: task Gradle `verifyNoPermissions` yang membaca merged manifest rilis dan gagal bila ada `<uses-permission>` (khususnya `INTERNET`); terhubung ke `check` atau didokumentasikan sebagai gate rilis.
  - AC: lulus pada baseline; terbukti gagal saat izin dummy ditambahkan sementara (lalu dikembalikan).

- [x] **T-104 — Resource dasar: copy, tema, ikon, font** · `S` · Dep: T-101 · Trace: F-01, F-10
  - Deliverable: seluruh teks FITUR §6 di `res/values/strings.xml`; tema Material 3 terang/gelap dengan palet hijau-teal netral berkontras ≥4.5:1; ikon aplikasi vektor lokal; font **Roboto Bold** dibundel di `res/font` beserta lisensi Apache 2.0 di `licenses/`; tanpa aset remote.
  - AC: resource terkompilasi; tidak ada teks UI yang di-hardcode di composable; tema terang & gelap dapat dipratinjau.

- [x] **T-105 — Lingkungan uji & skrip emulator** · `S` · Dep: T-101 · Trace: NFR-09
  - Deliverable: AVD API 36.1 siap; skrip di `scripts/` untuk push/pull media uji, memicu media scan, dan mengambil hasil; dependensi unit/instrumented/Compose UI test terpasang; path SDK/ADB tidak di-hardcode di repo.
  - AC: `connectedDebugAndroidTest` dasar berjalan di AVD; gambar uji yang di-push muncul di Photo Picker.

---

## Fase 2 — Domain & Mesin Stempel

- [x] **T-201 — Model domain, validasi teks, tanggal, penamaan file** · `S` · Dep: T-101 · Trace: F-03, F-04, F-07
  - Deliverable: `StampFields`, `StampData`, `SavedStamp`; filter charset + batas 60; kanonikalisasi trim/ringkas spasi; validator; formatter tanggal Indonesia dengan jam terinjeksi (`Clock`/`LocalDate` provider); generator nama file `Stempel_yyyyMMdd_HHmmss` + aturan suffix kolisi.
  - AC: unit test untuk karakter terlarang, spasi saja, spasi berlebih, panjang 60/61, semua nama bulan, pergantian hari/tahun, nama file dan kolisi lulus.

- [x] **T-202 — Layout logis & pembungkusan teks** · `M` · Dep: T-201 · Trace: F-03, F-06
  - Deliverable: mesin layout pada kanvas logis sisi terpanjang 1000 unit; pembungkusan per kata, pemecahan kata panjang, maks. 3 baris per kelompok, penyusutan font `0.030S → 0.022S` bertahap `0.001S`, jarak baris 1.20F, jarak kelompok 0.25F, tanpa pemotongan; keluaran berupa baris terukur + dimensi blok (Bw, Bh) dan faktor skala.
  - AC: unit test teks normal, 60×`W` di kedua kolom, tanda baca campuran, kata sangat panjang, dan rasio potret/lanskap; tidak pernah ada elipsis/teks hilang; hasil layout deterministik.

- [x] **T-203 — Renderer inti: dua lapis saling silang** · `L` · Dep: T-202 · Trace: F-06
  - Deliverable: `WatermarkStyle.kt` (parameter FITUR §4.3) dan `WatermarkRenderer` untuk menggambar Lapis A (−30°) dan Lapis B (+30°) di atas bitmap: grid bertingkat, stagger, jitter deterministik per `(lapis, baris, kolom)`, stroke lalu fill, clip ke batas gambar, cakupan melewati tepi; tanpa I/O dan tanpa state global.
  - AC: test instrumentasi/Robolectric membuktikan kedua lapis hadir di 4 kuadran/tepi/sudut; render dua kali identik; alpha/sudut sesuai rentang; tidak ada piksel di luar batas yang bocor; tidak crash untuk dimensi 64×64 hingga 4096 px dan rasio 3:1.

- [x] **T-204 — Pita bingkai tepi** · `M` · Dep: T-202, T-203 · Trace: F-06
  - Deliverable: renderer pita bingkai 4 sisi searah jarum jam dengan teks `HANYA UNTUK: … • KEPADA: … • {tanggal}`, pengulangan, clipping sisi & sudut, ukuran/alpha sesuai FITUR §4.4.
  - AC: pita ada di keempat tepi dan sudut pada potret, lanskap, dan rasio ekstrem; tidak menutupi bidang dengan latar solid; clipping rapi di sudut.

- [x] **T-205 — Generator dokumen sintetis** · `M` · Dep: T-105 · Trace: F-06, F-11
  - Deliverable: skrip/artefak di `tools/` + `testdata/samples/` untuk dokumen **palsu** bertanda "CONTOH": KTP sintetis potret, KK sintetis lanskap, dokumen gelap, dokumen putih, foto EXIF 90°/180°/270°, PNG/WEBP transparan, ukuran 800×600, 1000×1000, 8000×6000, rasio 3:1 dan 1:3, file rusak. Tidak boleh memakai data/scan KTP asli.
  - AC: semua kelas sampel FITUR §4.6 tersedia; metadata & isi jelas fiktif; total ukuran fixture wajar untuk repo.

- [x] **T-206 — Kalibrasi parameter & gerbang keterbacaan/hardening** · `M` · Dep: T-203, T-204, T-205 · Trace: F-05, F-06
  - Deliverable: harness render (test/CLI) yang menghasilkan contact sheet untuk semua sampel; penyetelan parameter dalam rentang FITUR §4.3–§4.4; uji simulasi kompresi chat (1280 px, JPEG 70%) dan crop 6%; catatan `docs/qa/kalibrasi-stempel.md` berisi nilai final, contact sheet, dan sign-off.
  - AC: gerbang keterbacaan & hardening FITUR §4.6 lulus; konstanta final dikunci di `WatermarkStyle.kt`; tidak ada data pribadi asli dalam artefak.

---

## Fase 3 — Pipeline Gambar & Penyimpanan

- [x] **T-301 — ImagePipeline: decode & normalisasi** · `M` · Dep: T-101, T-201 · Trace: F-11, F-02
  - Deliverable: pembaca gambar berbasis `ImageDecoder` dari URI: orientasi EXIF, frame pertama untuk animasi, format yang didukung OS, perataan latar transparan ke putih, sampling ke sisi terpanjang ≤1600 px (pratinjau) atau ≤4096 px (ekspor), tanpa upscale, pemetaan error (`DecodeException`, `IOException`, `OutOfMemoryError`, `SecurityException`), dan pelepasan bitmap eksplisit.
  - AC: test dengan fixture T-205: EXIF 90°/180°/270° benar; PNG transparan berlatar putih; 8000×6000 → 4096 px; 800×600 tidak diperbesar; file rusak → error terklasifikasi; sumber tidak berubah.

- [x] **T-302 — Encoder JPEG & fallback memori** · `M` · Dep: T-301, T-203, T-204 · Trace: F-07, F-11, NFR-03, NFR-06
  - Deliverable: fungsi ekspor yang menggambar stempel ke bitmap ekspor, encode JPEG kualitas 92, dan melepas bitmap; verifikasi output tanpa EXIF/GPS/XMP; fallback sekali ke batas 3072 px bila alokasi 4096 px gagal karena memori (lepas bitmap dulu, lalu render ulang); tidak pernah menulis file sementara.
  - AC: dimensi & kualitas sesuai; parser EXIF mengonfirmasi tidak ada metadata; fallback teruji lewat test hook; kegagalan memori menghasilkan error memori yang benar; hash foto sumber tetap.

- [x] **T-303 — MediaStoreStampSaver** · `M` · Dep: T-101, T-102, T-201, T-302 · Trace: F-07, F-08, F-09
  - Deliverable: antarmuka `StampSaver` + implementasi `MediaStoreStampSaver`: `RELATIVE_PATH = Pictures/StempelDokumen`, `MIME = image/jpeg`, `IS_PENDING` 1→0, pengecekan kolisi nama + suffix `_2`, `_3`, …, penghapusan URI bila gagal, pengembalian `SavedStamp`; implementasi fake untuk test.
  - AC: uji instrumentasi di AVD API 36.1: file muncul di MediaStore dan bisa dibaca; dua simpan berturut-turut tidak menimpa; kegagalan tulis yang disimulasikan tidak meninggalkan entri/file yatim; tidak ada izin baru.

- [x] **T-304 — PreviewRenderController** · `M` · Dep: T-203, T-204, T-301 · Trace: F-05
  - Deliverable: pengendali render pratinjau berbasis coroutine: debounce 150 ms, pembatalan/penggabungan pekerjaan, eksekusi di `Dispatchers.Default`, decode pratinjau ≤1600 px + render mesin yang sama, mempertahankan pratinjau lama sampai yang baru siap, melepas bitmap lama, memancarkan state `Idle/Rendering/Ready/Error`.
  - AC: test dengan dispatcher palsu: ketikan cepat hanya menghasilkan render terbaru; bitmap lama dilepas; error ditangani; tanggal terbaru dipakai.

---

## Fase 4 — UI & Alur

- [x] **T-401 — StampViewModel & state machine** · `M` · Dep: T-201, T-303, T-304, T-301 · Trace: F-02–F-09, F-12, NFR-02
  - Deliverable: `StampViewModel` dengan `StateFlow` state sesi (foto sumber, pratinjau, teks mentah/kanonik, tanggal, status decode/render/save, error, hasil sukses); aksi pengguna; navigasi Home ↔ Editor ↔ Sukses; pemanggilan pipeline + saver lewat abstraksi yang dapat di-fake; pembersihan bitmap/state saat reset; **tanpa** `SavedStateHandle` untuk data sesi.
  - AC: unit test transisi state (batal pilih, ganti foto sukses/gagal, double save, error → retry, sukses → Buat Lagi/Selesai, buang); ViewModel baru setelah simulasi proses mati = state bersih; tidak ada penulisan disk selain lewat saver.

- [x] **T-402 — HomeScreen** · `S` · Dep: T-104, T-401 · Trace: F-01, F-10
  - Deliverable: UI Home sesuai F-01 dan copy FITUR §6; badge privasi, 3 langkah, catatan keterbatasan, CTA **Pilih Foto**; tata letak potret/lanskap, tema terang/gelap, scroll, semantics.
  - AC: tampil benar di potret/lanskap dan font 200%; CTA memicu picker satu kali; tidak ada teks "kebal edit".

- [x] **T-403 — Integrasi Photo Picker & Ganti Foto** · `M` · Dep: T-301, T-401 · Trace: F-02, F-11
  - Deliverable: `PhotoPickerLauncher` produksi dengan `PickVisualMedia` `ImageOnly` tanpa izin; alur pilih/ganti foto lewat ViewModel; indikator memuat; double-tap guard; kegagalan mempertahankan sesi lama; pesan error decode.
  - AC: di emulator, memilih foto dari Photo Picker membuka editor; batal tidak mengubah state; ganti foto gagal mempertahankan foto/isian lama; tidak ada permintaan izin.

- [x] **T-404 — EditorScreen** · `L` · Dep: T-104, T-401, T-403 · Trace: F-03, F-04, F-05, F-10
  - Deliverable: UI editor lengkap: area pratinjau `ContentScale.Fit` + lapisan petunjuk sebelum valid + indikator render; dua field dengan filter charset, counter `n/60`, supporting/error text, IME Next/Done, autocorrect off; baris tanggal read-only; tombol **Ganti Foto**; tombol **Simpan Hasil** dengan aturan aktif/nonaktif; IME insets & scroll; potret/lanskap; tema terang/gelap.
  - AC: aturan F-03/F-04/F-05 terpenuhi; error field tidak hanya bergantung warna; tombol simpan terjangkau saat keyboard terbuka; pratinjau tidak terpotong.

- [x] **T-405 — Alur simpan, sheet sukses, error & Coba Lagi** · `M` · Dep: T-302, T-303, T-304, T-401, T-404 · Trace: F-04, F-07, F-08
  - Deliverable: wiring tombol **Simpan Hasil** → refresh tanggal → ekspor → saver; status "Menyimpan…" + guard anti-dobel; bottom sheet modal non-dismissible dengan lokasi, nama file, **Buat Lagi** (buka picker) dan **Selesai** (Home); pemetaan error ke pesan FITUR §6 + **Coba Lagi** tanpa menghapus isian; pembersihan sesi setelah keluar sheet.
  - AC: satu tekanan = satu file; double-tap tidak menggandakan; sheet tidak bisa ditutup dengan back/tap luar/swipe; error dapat di-retry; reset benar-benar melepas bitmap dan mengosongkan isian.

- [x] **T-406 — Back handling & dialog buang perubahan** · `S` · Dep: T-401, T-404, T-405 · Trace: F-12
  - Deliverable: `BackHandler` di editor: dialog **Buang perubahan?** saat ada foto/isian; **Buang** membersihkan sesi ke Home; **Tetap di Sini** menutup dialog; back diabaikan saat menyimpan dan saat sheet sukses; back dari Home keluar aplikasi.
  - AC: seluruh kondisi F-12 teruji; tidak ada jalur kembali yang menyisakan state.

- [x] **T-407 — Hardening runtime & aksesibilitas** · `M` · Dep: T-402–T-406 · Trace: F-09, F-10, NFR-04, NFR-08
  - Deliverable: `FLAG_SECURE` di build rilis (flag debug untuk QA screenshot, terdokumentasi, tidak didistribusikan); penghapusan log data sensitif; semantics, `contentDescription`, `liveRegion`, urutan fokus, target sentuh ≥48dp, kontras; penyesuaian font 200%, lanskap, TalkBack; verifikasi tidak ada file sesi di `files/`, `cache/`, `databases/`.
  - AC: uji TalkBack manual alur utama; font 200% & lanskap tanpa kontrol hilang; screenshot/recent apps kosong di build rilis; tidak ada log sensitif di source.

---

## Fase 5 — Pengujian, E2E, QA Visual

- [x] **T-501 — Unit test suite domain & logika** · `M` · Dep: T-201, T-202 · Trace: F-03, F-04, F-06, F-07, F-11, NFR-09
  - Deliverable: unit test lengkap untuk filter charset, kanonikalisasi, batas 60, validasi, formatter tanggal (bulan, kabisat, tengah malam), nama file + kolisi, layout/wrap/shrink/lantai font, batas geometri, determinisme seed.
  - AC: seluruh aturan FITUR yang relevan punya test; `testDebugUnitTest` hijau; tidak ada test di-skip/dinonaktifkan.

- [x] **T-502 — Instrumented test renderer, pipeline, saver** · `M` · Dep: T-203, T-204, T-206, T-301, T-302, T-303 · Trace: F-06, F-07, F-11, NFR-06
  - Deliverable: test di AVD untuk determinisme render, cakupan 4 kuadran/tepi/sudut, paritas pratinjau–ekspor, orientasi EXIF, transparansi → putih, batas 4096/1600 tanpa upscale, tanpa EXIF di output, fallback 3072 px, saver sukses/kolisi/cleanup.
  - AC: `connectedDebugAndroidTest` hijau di AVD API 36.1; tidak ada test di-skip.

- [x] **T-503 — Compose UI tests** · `M` · Dep: T-401–T-407 · Trace: F-01–F-12, NFR-08, NFR-09
  - Deliverable: test UI dengan fake picker/saver/clock: CTA Home, batal picker, tombol simpan nonaktif/aktif, petunjuk pratinjau, error field, error simpan + Coba Lagi, isi sheet sukses, aksi Buat Lagi/Selesai, dialog buang, reset state, smoke font 200%/lanskap.
  - AC: seluruh skenario lulus di AVD; tidak ada.flaky yang diabaikan tanpa catatan.

- [x] **T-504 — E2E manual mode pesawat di emulator** · `M` · Dep: T-501, T-502, T-503, T-407 · Trace: F-01–F-12, NFR-01, NFR-02, NFR-03, NFR-07
  - Deliverable: checklist & bukti di `docs/qa/e2e.md`: push sampel sintetis, aktifkan mode pesawat, jalankan seluruh alur via Photo Picker sistem (pilih, isi, ganti foto, simpan, Buat Lagi, buang), verifikasi file di MediaStore, tarik file, cek dimensi/EXIF/keterbacaan, cek SHA-256 sumber, cek tidak ada file sesi di `files/`, `cache/`, `databases/`, cek proses mati = sesi hilang.
  - AC: semua langkah lulus; bukti (hash, tangkapan layar debug, log) tercatat; tidak memakai dokumen pribadi asli.

- [x] **T-505 — QA visual final & verifikasi hardening** · `M` · Dep: T-206, T-502, T-504 · Trace: F-05, F-06
  - Deliverable: verifikasi ulang file ekspor final (bukan hanya harness) pada seluruh kelas sampel: keterbacaan 100% + simulasi chat (1280 px, JPEG 70%), crop 6% tetap menyisakan kedua lapis, pita bingkai di 4 tepi, contact sheet final, perbandingan dengan kalibrasi T-206; catat sign-off di `docs/qa/kalibrasi-stempel.md`.
  - AC: tidak ada regresi keterbacaan/hardening; nilai final di kode = nilai tercatat; keterbatasan terhadap inpainting dicatat.

---

## Fase 6 — Rilis, Audit, Dokumentasi

- [x] **T-601 — Konfigurasi rilis, R8, signing lokal, build APK** · `M` · Dep: T-504 · Trace: NFR-10
  - Deliverable: build type rilis dengan R8 minify + shrink resources; keystore lokal dibuat di luar VCS, `keystore.properties` di-ignore; `assembleRelease`; `apksigner verify`; cek ukuran APK ≤15 MB; simpan SHA-256 APK.
  - AC: APK rilis bertanda tangan valid, dapat dipasang di AVD API 36.1, ukuran memenuhi target.

- [x] **T-602 — Audit privasi APK rilis** · `S` · Dep: T-103, T-601 · Trace: F-09, NFR-01, NFR-02, NFR-03, NFR-04, NFR-10
  - Deliverable: `docs/qa/audit-privasi.md`: hasil `verifyNoPermissions`, `aapt2 dump permissions app-release.apk` (harus kosong), inventaris dependensi, scan kode untuk API jaringan/analytics/WebView/log sensitif, verifikasi `allowBackup=false` + aturan backup, ukuran APK.
  - AC: tidak ada izin, tidak ada dependensi/API jaringan, tidak ada log sensitif; laporan ditandatangani pemeriksa.

- [x] **T-603 — Uji asap rilis, performa, dan proteksi layar** · `M` · Dep: T-601, T-504 · Trace: F-09, F-10, NFR-04, NFR-05, NFR-07, NFR-10
  - Deliverable: `docs/qa/uji-rilis.md`: pasang APK rilis di AVD, mode pesawat, ulang alur utama; ukur cold start, latensi pratinjau, durasi ekspor; verifikasi screenshot gagal/kosong & cuplikan recent apps kosong (`FLAG_SECURE`); uji proses mati; bila HP fisik terhubung via USB debugging, ulangi alur utama dan catat hasilnya.
  - AC: seluruh alur rilis lulus; target NFR-05 terpenuhi atau dicatat deviasi; bukti `FLAG_SECURE` ada.

- [x] **T-604 — README, panduan build, dan lisensi** · `S` · Dep: T-505, T-602 · Trace: NFR-09, semua
  - Deliverable: `README.md` berbahasa Indonesia: fitur, cara pasang APK, cara pakai, jaminan privasi & cara memverifikasi izin, cara build/test, struktur proyek, tautan dokumen QA, lisensi Roboto Apache 2.0, dan batasan yang diakui (bukan kebal edit; catatan Photo Picker cloud; tanggal mengikuti perangkat; cakupan uji emulator/perangkat fisik).
  - AC: pengguna baru dapat memasang & memahami batasan tanpa membaca kode; semua tautan dokumen valid.

- [x] **T-605 — Serah terima & checklist rilis** · `S` · Dep: T-601–T-604 · Trace: semua
  - Deliverable: checklist PRD §13 terisi; perbaiki blocker yang tersisa; catat path `app-release.apk`, SHA-256, ringkasan hasil test/audit, dan status tiap task di dokumen ini.
  - AC: tidak ada kriteria rilis yang belum terpenuhi tanpa persetujuan eksplisit; semua task dicentang atau diberi catatan; APK siap dipasang.

---

## Jalur Kritis & Paralelisasi

**Jalur kritis:**
`T-101 → T-102/T-103 → T-201 → T-202 → T-203 → T-204 → T-205 → T-206 → T-301 → T-302 → T-303 → T-401 → T-404 → T-405 → T-504 → T-601 → T-602/T-603 → T-605`

**Dapat berjalan paralel:**
- T-104, T-105 segera setelah T-101.
- T-205 (sampel) dan T-303 (saver) setelah fondasi; T-304 setelah renderer + pipeline.
- T-402/T-403 sebagian dapat disiapkan setelah T-401; T-503 dimulai setelah UI stabil.
- T-604 (dokumentasi) disusun sambil menunggu audit rilis.

---

## Matriks Traceability Fitur → Tugas

| Fitur | Tugas utama |
|---|---|
| F-01 Layar utama | T-104, T-402, T-503, T-504 |
| F-02 Pemilihan/ganti foto | T-301, T-403, T-503, T-504 |
| F-03 Formulir dua kolom | T-201, T-202, T-401, T-404, T-501, T-503 |
| F-04 Tanggal otomatis | T-201, T-401, T-404, T-405, T-501, T-503 |
| F-05 Pratinjau WYSIWYG | T-206, T-304, T-401, T-404, T-502, T-505 |
| F-06 Mesin stempel hardened | T-202, T-203, T-204, T-205, T-206, T-502, T-505 |
| F-07 Simpan ke galeri | T-201, T-302, T-303, T-405, T-502, T-504 |
| F-08 Sukses/reset/error | T-303, T-401, T-405, T-503, T-504 |
| F-09 Proteksi privasi runtime | T-102, T-103, T-303, T-401, T-407, T-602, T-603 |
| F-10 Aksesibilitas & responsif | T-104, T-402, T-404, T-407, T-503, T-603 |
| F-11 Penanganan gambar khusus | T-205, T-301, T-302, T-403, T-502, T-504 |
| F-12 Buang perubahan | T-401, T-406, T-503, T-504 |

**NFR → tugas:** NFR-01: T-102, T-103, T-504, T-602, T-603 · NFR-02: T-102, T-401, T-407, T-504, T-602 · NFR-03: T-102, T-302, T-504, T-602 · NFR-04: T-407, T-602, T-603 · NFR-05: T-603 · NFR-06: T-301, T-302, T-502 · NFR-07: T-404, T-504, T-603 · NFR-08: T-407, T-503 · NFR-09: T-501–T-504, T-604 · NFR-10: T-601, T-603, T-605.

**Ringkasan bobot:** 32 tugas implementasi; total bobot relatif ±29 hari-orang ideal (bukan tenggat kalender). Build agent dapat mengeksekusi berurutan per fase sambil mencentang tracker ini.

---

## Serah Terima (T-605)

| Item | Nilai |
|---|---|
| Tanggal serah terima | 30 Desember 2026 |
| APK rilis | `dist/stempel-dokumen-release.apk` (salinan `app/build/outputs/apk/release/app-release.apk`) |
| Ukuran APK | 2.500.324 byte (**2,38 MB**) — target ≤ 15 MB |
| SHA-256 APK | `ab4d2a1158a0c0c59eb706ae087f32c257212597108bd3877d7befe22c24b64d` |
| Versi | `versionCode=1`, `versionName=1.0`, `applicationId=com.stempeldokumen.app` |
| Tanda tangan | APK Signature Scheme v2; sertifikat `CN=Stempel Dokumen Lokal, OU=QA, O=Lokal, L=Contoh, ST=Contoh, C=ID`; SHA-256 sertifikat `67479246f7dd984468c0b694225555147c1c02a8400364f7cf8e6ef784120594` |
| Izin APK rilis | **0 izin** (tanpa `INTERNET`); manifest debug juga 0 izin |
| Status checklist PRD §13 | 7/7 kriteria tercentang (lihat `docs/PRD.md` §13) |

### Ringkasan hasil verifikasi

| Area | Hasil | Bukti |
|---|---|---|
| Unit test | **113** test / 12 kelas, lulus semua, 0 gagal, 0 skip | `app/build/test-results/testDebugUnitTest/` |
| Instrumented test (AVD API 36.1) | **36** test (10 pipeline, 4 ekspor, 6 saver, 16 UI Compose), lulus semua, 0 gagal, 0 skip | `artifacts/test-results/instrumented/` |
| Guard izin | `:app:verifyNoPermissions` lulus; uji negatif dengan `INTERNET` sementara gagal sesuai harapan | `docs/qa/audit-privasi.md` §2, `docs/qa/evidence/privacy/verify-no-permissions-*.txt` |
| Audit privasi | **DISETUJUI** — 0 izin, 0 API/dependensi jaringan, 0 log, backup mati, sesi hanya di memori | `docs/qa/audit-privasi.md` |
| Kalibrasi & hardening visual | **DISETUJUI** — 19 kasus sampel, gerbang L1–L3/H1–H4 lulus, 19 ekspor final identik byte dengan harness T-206 | `docs/qa/kalibrasi-stempel.md` |
| E2E mode pesawat | **LULUS** — seluruh alur utama via Photo Picker sistem, 0 crash | `docs/qa/e2e.md` |
| Uji rilis, performa, `FLAG_SECURE`, TalkBack | **DISETUJUI** — cold start 414–513 ms, pratinjau 12 MP median 254,7 ms, ekspor+simpan 12 MP median 960,8 ms (2.987 ms lewat UI rilis), screenshot/Recents kosong, TalkBack alur utama lulus | `docs/qa/uji-rilis.md` |
| Harness QA (di luar gerbang) | `QaCalibrationHarnessTest` (T-206, T-505) + `QaPerformanceHarnessTest` (T-603): lulus | `artifacts/qa/`, `docs/qa/evidence/release/perf.txt` |

### Catatan & batasan yang diserahkan

- **Pengujian hanya di emulator** AVD `Medium_Phone_API_36.1` (API 36.1); tidak ada HP fisik terhubung via USB debugging selama pengerjaan, sehingga alur utama pada perangkat fisik belum diulang (tercatat di `docs/qa/uji-rilis.md` §8 dan `README.md`).
- **Build debug vs rilis**: `FLAG_SECURE` hanya aktif di build rilis (`!BuildConfig.DEBUG`); build debug mematikannya untuk keperluan tangkapan layar QA dan tidak didistribusikan.
- **Tanda tangan rilis** memakai keystore lokal di luar repositori (`..\stempel-keystore\stempel-release.jks`) melalui `keystore.properties` yang di-ignore; build ulang tanpa keystore tersebut akan menghasilkan APK tidak bertanda tangan dan SHA-256 berbeda.
- **Keterbatasan produk** (bukan blocker): stempel visual bukan solusi anti-inpainting; Photo Picker sistem dapat mengakses sumber cloud sebelum berkas dipilih; tanggal mengikuti jam perangkat; v1.0 hanya menyimpan ke galeri tanpa bagikan/riwayat.
- **Tidak ada blocker tersisa**; semua kriteria rilis PRD §13 terpenuhi.

### Status task

| Fase | Task | Status |
|---|---|---|
| 0 | T-000 | selesai |
| 1 | T-101, T-102, T-103, T-104, T-105 | selesai |
| 2 | T-201, T-202, T-203, T-204, T-205, T-206 | selesai |
| 3 | T-301, T-302, T-303, T-304 | selesai |
| 4 | T-401, T-402, T-403, T-404, T-405, T-406, T-407 | selesai |
| 5 | T-501, T-502, T-503, T-504, T-505 | selesai |
| 6 | T-601, T-602, T-603, T-604, T-605 | selesai |
