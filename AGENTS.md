# AGENTS.md — Panduan Agen AI untuk Proyek Stempel Dokumen

Dokumen ini ditujukan untuk **agen AI / pengembang baru** yang melanjutkan pekerjaan di repositori ini. Baca file ini lebih dulu, lalu ikuti urutan baca di bawah. Status pekerjaan terkini ada di [HANDOFF.md](HANDOFF.md).

## 1. Urutan baca wajib

1. `HANDOFF.md` — status terakhir, kondisi emulator, langkah berikutnya (jika ada).
2. `docs/TASKS.md` — tracker 33 tugas (`[x]` selesai) + **Serah Terima (T-605)**.
3. `docs/PRD.md` — ruang lingkup, NFR, kriteria rilis §13.
4. `docs/FITUR.md` — spesifikasi fitur F-01…F-12, parameter stempel §4.3–4.4, copy UI §6.
5. `docs/WORKFLOW.md` — urutan skill & resolusi konflik yang dipakai.
6. `README.md` — ringkasan produk, cara build/test, batasan.
7. Dokumen QA bila menyentuh area terkait: `docs/qa/kalibrasi-stempel.md`, `docs/qa/e2e.md`, `docs/qa/audit-privasi.md`, `docs/qa/uji-rilis.md`.

## 2. Status baseline (per 30 Desember 2026)

- **v1.0 selesai**: semua 33 tugas selesai, 7/7 kriteria rilis PRD §13 terpenuhi, tidak ada blocker.
- Jangan mengulang pekerjaan yang sudah bertanda `[x]` tanpa alasan; bila memverifikasi ulang, jalankan perintah verifikasi di §6, bukan menulis ulang dari nol.
- Pekerjaan baru di luar v1.0 (mis. QR, tanda tangan digital, bagikan, riwayat) **di luar ruang lingkup** dan memerlukan instruksi eksplisit pengguna serta pembaruan PRD/FITUR/TASKS lebih dulu. Lihat `docs/PRD.md` §15.
- Repositori ini **sudah berupa git repo** (`main`, commit awal berisi kode + dokumen + bukti QA; `keystore.properties`, `local.properties`, `*.jks`, `dist/`, `artifacts/`, `build/` di-ignore). Sumber progres tetap file di disk (`HANDOFF.md` §0, `docs/TASKS.md`, dokumen QA, `docs/qa/evidence/`); jangan mengandalkan riwayat commit saja.

## 3. Aturan keras (tidak boleh dilanggar)

1. **Privasi = prioritas tertinggi.**
   - Manifest rilis **dan** debug harus tetap **0 `<uses-permission>`** (tidak ada `INTERNET`). Manifest utama tidak boleh menambah izin; `androidx.core` menyuntikkan `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` dan itu dihapus dengan `tools:node="remove"` — jangan dihapus aturan itu.
   - `allowBackup="false"`, `fullBackupContent="false"`, `dataExtractionRules` mengecualikan semua domain — jangan dilonggarkan.
   - Dilarang menambah pustaka/API jaringan, WebView, analytics, crash reporting, iklan, atau penyimpanan persisten (SharedPreferences/DataStore/Room/SQLite/file sesi).
   - Dilarang menambah `Log.*`, `println`, `printStackTrace`, `System.out/err` di kode aplikasi.
   - `FLAG_SECURE` hanya di build rilis (`MainActivity.kt`: `if (!BuildConfig.DEBUG)`); di build debug sengaja nonaktif untuk tangkapan layar QA. Jangan membalik logika ini.
   - Sesi hanya di memori (`StampViewModel` tanpa `SavedStateHandle`).
   - `:app:verifyNoPermissions` adalah gate; wajib lulus sebelum menyatakan pekerjaan selesai.
2. **Jangan pernah mengklaim "kebal edit"** di UI, dokumen, atau laporan. Stempel = hardening visual Poin 1; keterbatasan terhadap inpainting harus selalu disebut.
3. **Jangan meniru identitas instansi resmi** (logo, garuda, nama pejabat, bahasa resmi). Sampel QA hanya dari `testdata/samples/` (dokumen sintetis "CONTOH"); jangan pernah memakai data pribadi asli.
4. **Test tidak boleh di-skip/dinonaktifkan/dihapus.** Setiap perubahan perilaku harus disertai test; jalankan suite yang relevan dan pastikan 0 gagal, 0 skip. Jangan menurunkan ambang agar hijau.
5. **Tidak ada path SDK/ADB/JDK yang di-hardcode di repo.** Konfigurasi lokal (`local.properties`, `keystore.properties`) di-ignore; keystore ada di luar repo (mis. `..\stempel-keystore\stempel-release.jks`) dan **tidak boleh** disalin ke dalam repo atau ditulis password-nya di dokumen.
6. **Bahasa & lokalisasi:** seluruh teks UI ada di `app/src/main/res/values/strings.xml` (bahasa Indonesia), tidak ada teks UI yang di-hardcode di composable. Dokumen produk & QA berbahasa Indonesia.
7. **Parameter stempel dikunci** di `WatermarkStyle.kt` (nilai final di `docs/qa/kalibrasi-stempel.md`). Mengubahnya tanpa kalibrasi ulang + pembaruan dokumen kalibrasi = regresi.
8. **Manajemen memori bitmap:** setiap bitmap yang digantikan/dilepas harus di-recycle (`BitmapReclaimer`, `PreviewRenderController`, `StampViewModel.onUiStateApplied`/`onCleared`, `StampApp` `SideEffect`). Jangan menambah cache bitmap statis.
9. **Catat progres secara berkelanjutan (bukan hanya di akhir sesi).** Setiap kali menyelesaikan satu langkah bermakna — dan sebelum memulai tugas panjang — perbarui bagian **"Status kerja berjalan"** di `HANDOFF.md` §0: tugas aktif, apa yang sedang dikerjakan, apa yang sudah terverifikasi, langkah berikutnya, file yang berubah, kondisi emulator. Tambahkan satu baris di log progres. Ini wajib dilakukan **di tengah pekerjaan**, sehingga bila sesi terputus karena limit, agen berikutnya langsung tahu titik terakhir. Jangan menunda pencatatan sampai akhir sesi.
10. **Build debug vs rilis:** build debug (`FLAG_SECURE` off, debuggable) hanya untuk QA, tidak didistribusikan. Build rilis: `isMinifyEnabled = true`, `isShrinkResources = true`, `BuildConfig` aktif, non-debuggable.
11. **Skrip QA hanya PowerShell 5.1** (`powershell -NoProfile -ExecutionPolicy Bypass -File ...`), memakai `scripts/common.ps1` untuk resolusi alat.

## 4. Lingkungan & perintah

### Lingkungan referensi (mesin pengembangan saat ini)

| Variabel | Nilai yang dipakai |
|---|---|
| `JAVA_HOME` | `C:\path\ke\jdk-21` (JDK 21; Gradle/AGP memakai Java 17 bytecode target) |
| `ANDROID_HOME` | `C:\path\ke\Android\Sdk` (mis. `%LOCALAPPDATA%\Android\Sdk`) |
| Build-tools | 36.1.0 (`aapt2.exe`, `apksigner.bat` butuh `JAVA_HOME`) |
| AVD | `Medium_Phone_API_36.1` (Android 16 / API 36.1, x86_64), serial `emulator-5554` |
| Python | 3.10 + Pillow (untuk tool QA di `tools/`) |

### Perintah umum (PowerShell, dari akar repo)

```powershell
$env:JAVA_HOME    = 'C:\path\ke\jdk-21'
$env:ANDROID_HOME = 'C:\path\ke\Android\Sdk'

.\gradlew.bat :app:assembleDebug --console=plain
.\gradlew.bat :app:testDebugUnitTest --console=plain
.\gradlew.bat :app:verifyNoPermissions --console=plain
.\gradlew.bat :app:connectedDebugAndroidTest --console=plain   # butuh emulator/HP terhubung

powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\package.ps1 -Build release
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\fetch-results.ps1 -Suite unit -Run
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\fetch-results.ps1 -Suite instrumented -Run
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\start-emulator.ps1
```

- Saat menjalankan Gradle dari tool yang menangkap output, hindari `2>&1 |` di PowerShell 5.1 dengan `$ErrorActionPreference='Stop'`; gunakan `cmd /c "... > file 2>&1"` bila perlu menyimpan log.
- Jangan men-dump `dumpsys package` / `dumpsys activity` tanpa filter (output sangat besar di Windows); filter dalam satu string (`Invoke-AdbText ... | Select-String ...`) atau `grep` di perangkat.

## 5. Peta arsitektur singkat

- `app/src/main/java/com/stempeldokumen/app/`
  - `MainActivity.kt` — `FLAG_SECURE` saat `!BuildConfig.DEBUG`.
  - `ui/` — `StampApp.kt` (navigasi & perakitan), `StampUiState.kt`, `StampViewModel.kt`, `HomeScreen.kt`, `EditorScreen.kt`, `SuccessSheet.kt`, `PhotoPickerLauncher.kt`, `UiTags.kt`, `theme/`.
  - `domain/` — model (`StampModels.kt`: `StampFields`, `StampData`, `SavedStamp`, `DateTimeProvider`), `StampTextRules.kt` (charset, batas 60, kanonikalisasi, validasi), `StampLayout.kt` (layout logis & pembungkusan teks), `IndonesianDate.kt`, `FileNames.kt`.
  - `imaging/` — `ImagePipeline.kt` (`ImageDecoder`, ≤1600 pratinjau / ≤4096 ekspor, fallback 3072), `WatermarkRenderer.kt` + `WatermarkStyle.kt` (Lapis A/B + pita, nilai final), `StampExport.kt` (`StampExporter`), `JpegEncoder.kt` (kualitas 92, tanpa EXIF), `PreviewRenderController.kt` (debounce 150 ms, pembatalan, rilis bitmap), `BitmapReclaimer.kt`, `DeterministicRandom.kt`, `AndroidTextMetrics.kt`, `StampRenderer.kt`.
  - `storage/` — `StampSaver.kt` (antarmuka), `MediaStoreStampSaver.kt` (`Pictures/StempelDokumen`, `IS_PENDING`, suffix kolisi, cleanup saat gagal).
- Test:
  - `app/src/test/` — 12 kelas unit/Robolectric, **113 test**.
  - `app/src/androidTest/` — `ImagePipelineInstrumentedTest` (10), `StempelExportInstrumentedTest` (4), `MediaStoreStampSaverInstrumentedTest` (6), `StampAppUiTest` (16) = **36 test gerbang**; plus harness `qa/QaCalibrationHarnessTest` dan `qa/QaPerformanceHarnessTest` (**bukan** bagian gerbang, dijalankan terpisah dengan `am instrument -e class ...`).
  - `app/src/sharedTest/` — fake bersama unit & instrumented.
- `testdata/samples/` — 18 sampel (17 terbaca + `rusak.jpg`), dibuat `tools/generate_samples.py`.
- `tools/` — `generate_samples.py`, `check_contrast.py` (kontras WCAG tema terang/gelap), `build_contact_sheets.py`.
- `docs/qa/evidence/` — bukti mentah (`privacy/`, `release/`, `a11y/`, `kalibrasi/`, `e2e/`).
- `artifacts/` & `dist/` — **di-ignore**; artefak QA & APK hasil build. Jika hilang (clone bersih), build ulang lewat `scripts/package.ps1`.

## 6. Verifikasi sebelum menyatakan tugas selesai

1. `.\gradlew.bat :app:testDebugUnitTest :app:verifyNoPermissions --console=plain` → hijau, 0 gagal, 0 skip.
2. Jika menyentuh pipeline/UI/penyimpanan: `.\gradlew.bat :app:connectedDebugAndroidTest --console=plain` di AVD → 36/36 hijau, 0 skip.
3. Jika menyentuh tampilan stempel: jalankan harness kalibrasi (`QaCalibrationHarnessTest`) dan perbarui `docs/qa/kalibrasi-stempel.md` bila nilai/parameter berubah.
4. Jika rebuild rilis: `scripts/package.ps1 -Build release`, lalu **perbarui SHA-256 & ukuran APK** di `README.md`, `docs/TASKS.md` (Serah Terima), `docs/qa/audit-privasi.md`, `docs/qa/uji-rilis.md`.
5. Perbarui `docs/TASKS.md` (centang tugas, tambah catatan), tambah bukti ke `docs/qa/evidence/`, dan perbarui `HANDOFF.md` §0 **"Status kerja berjalan"** (tugas aktif, langkah terverifikasi, langkah berikutnya, kondisi emulator) — lakukan ini di setiap langkah, bukan hanya di akhir.
6. Jangan biarkan dokumen menjanjikan hal yang belum diverifikasi.

## 7. Jebakan yang sudah diketahui (hemat waktu)

- **Signature debug vs rilis berbeda.** Sebelum memasang APK rilis atau menjalankan `connectedDebugAndroidTest`, copot dulu paket lawan: `adb uninstall com.stempeldokumen.app` / `com.stempeldokumen.app.test`. Jika tidak: `INSTALL_FAILED_UPDATE_INCOMPATIBLE`.
- **Build rilis non-debuggable** → `adb shell run-as` tidak tersedia (by design). Pemeriksaan `files/`, `cache/`, `databases/` lewat `run-as` hanya di build debug.
- **`FLAG_SECURE` di rilis membuat screenshot hitam.** `uiautomator dump` tetap berfungsi di rilis. Tangkapan layar visual hanya dari build debug.
- **Screenshot `adb exec-out screencap -p > file` rusak di PowerShell** — gunakan `Save-Shot` di `scripts/ui.ps1` (menyimpan ke `/data/local/tmp` perangkat lalu `adb pull`).
- **File `screencap` di `/sdcard` terindeks MediaStore** dan muncul di Photo Picker sebagai foto sampah — simpan screenshot di `/data/local/tmp`, atau hapus + `content call --uri content://media --method scan_file --arg <path>`.
- **Scan media di API 36:** broadcast `MEDIA_SCANNER_SCAN_FILE` dibatasi; gunakan `content call --uri content://media --method scan_file --arg <path>` (sudah dibungkus `scripts/push-samples.ps1` / `scan-media.ps1`).
- **IME di emulator:** `keyevent 111` (ESC) tidak konsisten menutup keyboard; `keyevent 4` (back) menutup IME saat tampil tanpa memicu dialog buang. `Hide-Keyboard` di `ui.ps1` tidak selalu andal.
- **`am start -W` cold start:** ukur setelah `am force-stop` + jeda singkat; angka pertama setelah instal ulang bersih lebih lambat (codec/JIT).
- **TalkBack di emulator:** aktifkan via `settings put secure enabled_accessibility_services com.google.android.marvin.talkback/...TalkBackService` + `accessibility_enabled 1`; beri izin `POST_NOTIFICATIONS` ke TalkBack agar dialog izin tidak menghalangi; matikan kembali setelah selesai (`accessibility_enabled 0`, `delete secure enabled_accessibility_services`). Aktivasi item terfokus pakai `keyevent 66` (Enter) lebih andal daripada tap ganda.
- **Keystore & password** ada di `keystore.properties` (di-ignore) dan berkas keystore di luar repo (mis. `..\stempel-keystore\stempel-release.jks`). Jangan tulis nilainya ke dokumen/commit.
- **`artifacts/` dan `dist/` di-ignore** — bukti QA yang dirujuk dokumen ada di `docs/qa/evidence/` (di-commit); `artifacts/` hanya salinan kerja.

## 8. Referensi cepat

- APK rilis: `dist/stempel-dokumen-release.apk` — 2.500.324 byte, SHA-256 `ab4d2a1158a0c0c59eb706ae087f32c257212597108bd3877d7befe22c24b64d`.
- Keystore: berkas `.jks` di luar repo (mis. `..\stempel-keystore\stempel-release.jks`, alias `stempel`), `keystore.properties` di root repo (keduanya tidak masuk repo).
- Bukti & laporan: `docs/qa/audit-privasi.md`, `docs/qa/uji-rilis.md`, `docs/qa/kalibrasi-stempel.md`, `docs/qa/e2e.md`.
- Status & langkah berikutnya: [HANDOFF.md](HANDOFF.md).
