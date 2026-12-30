# Stempel Dokumen

Aplikasi Android **offline** untuk membubuhkan stempel visual pada foto dokumen (mis. KTP, KK, surat) sebelum dikirim. Anda mengisi dua kolom — **Untuk keperluan** dan **Dikirim kepada** — lalu aplikasi menggambar stempel dua lapis saling silang beserta pita bingkai bertanggal di sekeliling foto, menampilkan pratinjau WYSIWYG, dan menyimpan hasilnya ke galeri.

> **Penting:** Stempel ini adalah penanda visual (hardening Poin 1) dan **bukan** jaminan "kebal edit". Siapa pun yang mahir menyunting gambar tetap dapat memanipulasi foto. Aplikasi juga tidak meniru identitas instansi resmi mana pun dan tidak memakai logo/garuda/teks pejabat.

| | |
|---|---|
| Versi | 1.0 (`versionCode` 1) |
| Paket | `com.stempeldokumen.app` |
| Android minimum | Android 10 (API 29) |
| Target | Android 16 (API 36) |
| Teknologi | Kotlin 2.2.21, Jetpack Compose + Material 3, satu modul `:app` |
| APK rilis | `dist/stempel-dokumen-release.apk` — 2,38 MB, bertanda tangan |
| SHA-256 APK | `ab4d2a1158a0c0c59eb706ae087f32c257212597108bd3877d7befe22c24b64d` |

## Fitur v1.0

| Kode | Fitur |
|---|---|
| F-01 | **Beranda** dengan badge privasi, 3 langkah penggunaan, catatan keterbatasan, dan tombol **Pilih Foto** |
| F-02 | **Pemilihan & ganti foto** lewat Photo Picker sistem (`PickVisualMedia`) — tanpa izin penyimpanan/kamera |
| F-03 | **Formulir dua kolom wajib** (maks. 60 karakter, charset terbatas, tanpa emoji, spasi dirapikan) dengan penghitung `n/60` |
| F-04 | **Tanggal otomatis** (read-only, format Indonesia, mis. `30 Desember 2026`), dihitung ulang saat ekspor |
| F-05 | **Pratinjau WYSIWYG** — pratinjau memakai mesin render yang sama dengan ekspor (debounce 150 ms, bitmap lama dilepas) |
| F-06 | **Mesin stempel hardened** — Lapis A (−30°) dan Lapis B (+30°) saling silang dengan variasi deterministik, plus pita bingkai 4 sisi `HANYA UNTUK: … • KEPADA: … • {tanggal}` |
| F-07 | **Simpan ke galeri** — JPEG kualitas 92 di `Pictures/StempelDokumen` dengan nama `Stempel_yyyyMMdd_HHmmss.jpg` (suffix `_2`, `_3`, … bila bentrok), tanpa EXIF/GPS |
| F-08 | **Lembar sukses** (lokasi, nama file, **Buat Lagi**, **Selesai**), pesan galat terklasifikasi + **Coba Lagi**, reset sesi tuntas |
| F-09 | **Proteksi privasi** — 0 izin, tanpa `INTERNET`, `FLAG_SECURE` di build rilis, backup mati, tanpa log, sesi hanya di memori |
| F-10 | **Aksesibilitas & responsif** — label/live region TalkBack, target sentuh ≥ 48dp, kontras WCAG AA, font 200%, potret & lanskap, tema terang/gelap |
| F-11 | **Penanganan gambar khusus** — orientasi EXIF, PNG/WEBP transparan → latar putih, animasi frame pertama, downscale ≤ 4096 px (tanpa upscale), fallback memori 3072 px, galat file rusak |
| F-12 | **Buang perubahan** — back di editor memunculkan dialog **Buang perubahan?**; back diabaikan saat menyimpan/lembar sukses |

Rincian lengkap ada di [docs/FITUR.md](docs/FITUR.md), [docs/PRD.md](docs/PRD.md), dan [docs/TASKS.md](docs/TASKS.md).

## Cara memasang APK

APK rilis siap pasang ada di `dist/stempel-dokumen-release.apk` (tidak di-commit; build ulang dengan `scripts/package.ps1 -Build release`).

**Lewat ADB (emulator / HP dengan USB debugging):**

```powershell
adb install dist\stempel-dokumen-release.apk
```

**Lewat berkas:** salin APK ke perangkat, buka dari aplikasi Files, izinkan "Instal aplikasi tidak dikenal" untuk aplikasi Files bila diminta.

Catatan:

- Jika sebelumnya terpasang build debug (tanda tangan berbeda), copot dulu: `adb uninstall com.stempeldokumen.app`.
- Verifikasi tanda tangan:

  ```powershell
  apksigner verify --verbose --print-certs dist\stempel-dokumen-release.apk
  ```

  Sertifikat: `CN=Stempel Dokumen Lokal, OU=QA, O=Lokal, L=Contoh, ST=Contoh, C=ID` (SHA-256 `67479246f7dd984468c0b694225555147c1c02a8400364f7cf8e6ef784120594`).
- APK rilis **tidak dapat di-debug** (`debuggable=false`) dan memakai `FLAG_SECURE`; build debug hanya untuk QA dan tidak untuk didistribusikan.

## Cara pakai

1. Buka aplikasi → tekan **Pilih Foto**.
2. Pilih foto dokumen dari Photo Picker sistem (aplikasi hanya menerima foto yang Anda pilih).
3. Di editor, isi **Untuk keperluan** (mis. `Persyaratan pembukaan rekening`) dan **Dikirim kepada** (mis. `PT Bank Contoh`). Pratinjau stempel muncul setelah kedua kolom valid; tanggal terisi otomatis.
4. Periksa pratinjau. Tekan **Ganti Foto** bila ingin memilih foto lain (isian dipertahankan; bila foto baru gagal dibaca, sesi lama tetap utuh).
5. Tekan **Simpan Hasil**. Aplikasi menampilkan "Menyimpan…", lalu lembar sukses berisi lokasi **Galeri (Pictures/StempelDokumen)** dan nama berkas, mis. `Stempel_20261230_083131.jpg`.
6. Pilih **Buat Lagi** (kembali ke pemilih foto) atau **Selesai** (kembali ke Beranda dengan sesi dibersihkan). Tekan back di editor untuk memunculkan dialog **Buang perubahan?**.

Berkas hasil tersimpan di galeri dalam folder `Pictures/StempelDokumen` dan siap Anda kirim lewat aplikasi lain. Aplikasi ini sendiri tidak memiliki tombol bagikan dan tidak bisa mengunggah apa pun.

## Jaminan privasi & cara memverifikasi

| Jaminan | Cara memverifikasi sendiri |
|---|---|
| **0 izin** — manifest rilis maupun debug tidak punya `<uses-permission>` (termasuk `INTERNET`) | `aapt2 dump permissions dist\stempel-dokumen-release.apk` → hanya `package: com.stempeldokumen.app`; atau `.\gradlew.bat :app:verifyNoPermissions` (juga terpasang di task `check`) |
| **Tanpa jaringan** — tidak ada pustaka/API jaringan, WebView, analytics, atau iklan | `.\gradlew.bat :app:dependencies --configuration releaseRuntimeClasspath`; pemindaian kode & `classes.dex` ada di [docs/qa/audit-privasi.md](docs/qa/audit-privasi.md) |
| **Backup dimatikan** — `allowBackup=false`, `fullBackupContent=false`, `dataExtractionRules` mengecualikan semua data | `aapt2 dump xmltree --file AndroidManifest.xml dist\stempel-dokumen-release.apk`; lihat `app/src/main/res/xml/data_extraction_rules.xml` |
| **Sesi hanya di memori** — tanpa prefs, database, atau berkas sementara; proses mati = sesi hilang | Isi editor lalu `adb shell am force-stop com.stempeldokumen.app` dan buka lagi → Beranda bersih; lihat [docs/qa/uji-rilis.md](docs/qa/uji-rilis.md) §4 |
| **`FLAG_SECURE` di build rilis** — tangkapan layar & kartu Recents kosong | `adb shell dumpsys window windows` menampilkan `SECURE` pada `MainActivity`; tangkapan layar konten hitam; lihat [docs/qa/uji-rilis.md](docs/qa/uji-rilis.md) §5 |
| **Tanpa log** — tidak ada `Log`, `println`, atau stack trace di kode aplikasi | `docs/qa/evidence/privacy/scan-kode.txt` |
| **Output tanpa metadata** — JPEG hasil tidak membawa EXIF/GPS | Periksa `exiftool foto.jpg` atau Pillow `Image.getexif()` → 0 tag |
| **Foto sumber utuh** — berkas sumber tidak diubah | Bandingkan SHA-256 sumber sebelum/sesudah ekspor |

Detail lengkap dan bukti perintah: [docs/qa/audit-privasi.md](docs/qa/audit-privasi.md).

## Struktur proyek

```text
stempel-dokumen/
├─ app/
│  ├─ build.gradle.kts              # modul tunggal :app, signing rilis, verifyNoPermissions
│  ├─ proguard-rules.pro
│  └─ src/
│     ├─ main/java/com/stempeldokumen/app/
│     │  ├─ MainActivity.kt          # FLAG_SECURE saat !DEBUG
│     │  ├─ StampApp.kt              # navigasi & perakitan dependensi
│     │  ├─ domain/                  # StampFields/StampData, validasi teks, tanggal Indonesia, nama file, StampUiState
│     │  ├─ imaging/                 # ImagePipeline, WatermarkRenderer, WatermarkStyle, StampExporter, JpegEncoder,
│     │  │                           # PreviewRenderController, BitmapReclaimer
│     │  ├─ storage/                 # StampSaver, MediaStoreStampSaver
│     │  └─ ui/                      # StampViewModel, HomeScreen, EditorScreen, tema Material 3, komponen
│     ├─ main/res/                   # strings.xml (semua teks UI), tema, ikon vektor, font Roboto Bold, aturan backup
│     ├─ test/                       # unit test JVM/Robolectric (12 kelas, 113 test)
│     ├─ androidTest/                # instrumented test AVD (pipeline, ekspor, saver, UI) + harness QA
│     └─ sharedTest/                 # fake bersama untuk unit & instrumented test
├─ docs/
│  ├─ PRD.md, FITUR.md, TASKS.md, WORKFLOW.md
│  └─ qa/                            # laporan QA + evidence/
├─ scripts/                          # skrip PowerShell 5.1 (emulator, sampel, hasil, paket) + README.md
├─ testdata/samples/                 # 18 sampel dokumen sintetis "CONTOH" untuk QA
├─ tools/                            # generate_samples.py, check_contrast.py, build_contact_sheets.py
├─ licenses/Roboto-LICENSE.txt       # lisensi Apache 2.0 Roboto Bold
├─ gradle/libs.versions.toml         # version catalog
└─ dist/                             # APK hasil build (di-ignore)
```

## Cara build & test

### Prasyarat

- **JDK 21** (mis. `jbr` dari Android Studio) → set `JAVA_HOME`.
- **Android SDK** dengan Platform 36 dan Build-Tools 36.1.0 → set `ANDROID_HOME` atau tulis `sdk.dir` di `local.properties` (berkas lokal, di-ignore).
- **AVD** `Medium_Phone_API_36.1` (API 36.1, x86_64) untuk instrumented test dan E2E.
- Tidak ada path SDK/ADB yang di-hardcode di repo; skrip QA membaca `ANDROID_HOME`, `local.properties`, atau `PATH` (lihat [scripts/README.md](scripts/README.md)).

Contoh di PowerShell:

```powershell
$env:JAVA_HOME    = 'C:\path\ke\jdk-21'
$env:ANDROID_HOME = 'C:\path\ke\Android\Sdk'
```

### Perintah Gradle

```powershell
.\gradlew.bat :app:assembleDebug                 # APK debug
.\gradlew.bat :app:testDebugUnitTest             # 113 unit test (JVM + Robolectric)
.\gradlew.bat :app:verifyNoPermissions           # guard: merged manifest rilis harus 0 izin
.\gradlew.bat :app:check                         # unit test + lint + verifyNoPermissions
.\gradlew.bat :app:connectedDebugAndroidTest     # 36 instrumented test di emulator/HP (harus terhubung)
```

Hasil XML unit test ada di `app/build/test-results/testDebugUnitTest/`, instrumented di `app/build/outputs/androidTest-results/connected/`. Ringkasan cepat:

```powershell
.\scripts\fetch-results.ps1 -Suite unit -Run
.\scripts\fetch-results.ps1 -Suite instrumented -Run
```

### Build rilis bertanda tangan

Tanda tangan rilis dibaca dari `keystore.properties` di akar repo (di-ignore bersama `*.jks`/`*.keystore`). Berkas ini **tidak** disertakan di repositori:

```properties
storeFile=..\\stempel-keystore\\stempel-release.jks
storePassword=…
keyAlias=stempel
keyPassword=…
```

Tanpa `keystore.properties`, `assembleRelease` tetap berjalan tetapi menghasilkan APK tidak bertanda tangan. Dengan berkas tersebut, gunakan skrip paket:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\package.ps1 -Build release
# opsional: -Install -Launch  (pasang ke perangkat aktif lalu buka)
```

Skrip mencetak ukuran + SHA-256, memverifikasi tanda tangan (`apksigner`) dan izin (`aapt2`), lalu menyalin APK ke `dist/`.

### Skrip QA & emulator

Semua skrip ada di `scripts/` dan didokumentasikan di [scripts/README.md](scripts/README.md): `start-emulator.ps1`, `push-samples.ps1` (mendorong `testdata/samples/` ke emulator), `scan-media.ps1`, `pull-outputs.ps1`, `fetch-results.ps1`, `package.ps1`, `ui.ps1` (helper `adb`).

### Harness QA (opsional, di luar gerbang test)

- `QaCalibrationHarnessTest` (`:app:connectedDebugAndroidTest --tests ...` atau via `am instrument`) menghasilkan contact sheet & ekspor seluruh 19 kasus kalibrasi di `/sdcard/Android/data/com.stempeldokumen.app/files/qa/`.
- `QaPerformanceHarnessTest` mengukur pratinjau & ekspor pada JPEG 12 MP sintetis dan menulis `qa/perf.txt`.

## Dokumen QA & perencanaan

| Dokumen | Isi |
|---|---|
| [AGENTS.md](AGENTS.md) | Panduan agen AI / pengembang baru: aturan keras, perintah, peta arsitektur, jebakan yang diketahui |
| [HANDOFF.md](HANDOFF.md) | Status terkini & serah terima sesi: kondisi emulator, cara verifikasi ulang, template pembaruan saat serah terima |
| [docs/PRD.md](docs/PRD.md) | Product requirements, NFR, metrik & kriteria rilis (§13) |
| [docs/FITUR.md](docs/FITUR.md) | Spesifikasi fitur F-01…F-12, parameter stempel, copy UI |
| [docs/TASKS.md](docs/TASKS.md) | Tracker 33 tugas + ringkasan serah terima T-605 |
| [docs/WORKFLOW.md](docs/WORKFLOW.md) | Urutan skill & resolusi konflik selama pengerjaan |
| [docs/qa/kalibrasi-stempel.md](docs/qa/kalibrasi-stempel.md) | Kalibrasi parameter stempel, gerbang keterbacaan/hardening, 19 kasus sampel, contact sheet, sign-off T-206/T-505 |
| [docs/qa/e2e.md](docs/qa/e2e.md) | E2E manual mode pesawat di emulator (T-504) |
| [docs/qa/audit-privasi.md](docs/qa/audit-privasi.md) | Audit privasi APK rilis: izin, dependensi, scan kode, backup, ukuran, sign-off T-602 |
| [docs/qa/uji-rilis.md](docs/qa/uji-rilis.md) | Build & uji asap rilis, performa NFR-05, `FLAG_SECURE`, proses mati, TalkBack & aksesibilitas, sign-off T-407/T-601/T-603 |
| [docs/qa/evidence/](docs/qa/evidence/) | Bukti perintah, tangkapan layar, dump UI, berkas hasil, laporan kontras |

### Ringkasan hasil QA

| Pemeriksaan | Hasil |
|---|---|
| Unit test | 113 / 113 lulus, 0 gagal, 0 skip (12 kelas) |
| Instrumented test di AVD API 36.1 | 36 / 36 lulus, 0 gagal, 0 skip (10 pipeline, 4 ekspor, 6 saver, 16 UI) |
| Izin APK rilis & debug | 0 izin; guard `verifyNoPermissions` lulus dan terbukti gagal saat `INTERNET` ditambahkan sementara |
| Ukuran APK rilis | 2.500.324 byte (2,38 MB) ≤ 15 MB |
| Cold start rilis (emulator) | 414–513 ms (target ≤ 2.500 ms) |
| Pratinjau 12 MP (setelah debounce) | median 254,7 ms (target ≤ 300 ms) |
| Ekspor + simpan 12 MP | median 960,8 ms; 2.987 ms lewat UI rilis termasuk overhead QA (target ≤ 5.000 ms) |
| `FLAG_SECURE` rilis | `SECURE` aktif; tangkapan layar konten 0 piksel tidak hitam; kartu Recents 96,7% hitam |
| TalkBack alur utama | Lulus pada build debug (pilih foto → isi dua kolom → simpan → Selesai → Beranda) |

## Lisensi & atribusi

- **Font Roboto Bold** (`app/src/main/res/font/roboto_bold.ttf`) — © The Android Open Source Project, lisensi **Apache License 2.0**; salinan lisensi di [licenses/Roboto-LICENSE.txt](licenses/Roboto-LICENSE.txt).
- Pustaka pihak ketiga: Kotlin stdlib, AndroidX (Core, Activity, Lifecycle, Compose UI, Material 3), kotlinx-coroutines — semuanya Apache License 2.0.
- Ikon aplikasi & ikon UI adalah vektor lokal buatan proyek; tidak ada aset remot.

## Batasan yang diakui

- **Bukan "kebal edit".** Stempel adalah lapisan visual yang mempersulit penyalahgunaan kasual; aplikasi tidak mengklaim dan tidak dapat menjamin dokumen kebal terhadap penyuntingan gambar (inpainting). Tidak ada QR, tanda tangan digital, atau verifikasi kriptografis di v1.0.
- **Bukan identitas resmi.** Aplikasi tidak meniru tampilan, logo, atau bahasa instansi/pejabat resmi mana pun.
- **Photo Picker sistem & cloud.** Jika Anda memilih foto dari penyedia cloud di dalam Photo Picker, penjelajahan/pengunduhan dilakukan oleh proses sistem/penyedia tersebut. Aplikasi Stempel Dokumen sendiri tidak memiliki izin internet; ia hanya menerima berkas yang Anda pilih.
- **Tanggal mengikuti perangkat.** Tanggal stempel diambil dari jam/zona waktu perangkat saat pratinjau dan dihitung ulang saat ekspor; tanggal yang salah di perangkat akan tercetak apa adanya.
- **Hanya simpan ke galeri.** v1.0 tidak punya tombol bagikan, riwayat, draft, batch, PDF, kamera, atau akun; sesi hilang bila aplikasi ditutup/dimatikan.
- **Cakupan pengujian: emulator.** Seluruh verifikasi rilis, performa, aksesibilitas, dan E2E dijalankan pada AVD `Medium_Phone_API_36.1` (Android 16). **Tidak ada HP fisik** yang terhubung via USB debugging selama pengujian, sehingga pengulangan di perangkat fisik belum dilakukan. Performa aktual dapat berbeda antarperangkat.
- **Debug vs rilis.** `FLAG_SECURE` sengaja dinonaktifkan di build debug agar QA dapat mengambil tangkapan layar; build debug tidak didistribusikan. Build rilis non-debuggable sehingga `run-as` tidak tersedia (pemeriksaan isi penyimpanan privat dilakukan pada build debug).
- **Kompatibilitas.** Memerlukan Android 10 (API 29) atau lebih baru dengan Photo Picker sistem (Android 11+; di Android 10 Photo Picker memakai fallback sistem).
- **Ukuran sampel QA.** Sampel di `testdata/samples/` seluruhnya dokumen sintetis bertanda "CONTOH"; jangan pernah memakai data pribadi asli untuk pengujian.
