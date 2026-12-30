# Audit Privasi APK Rilis (T-102, T-103, T-602)

Audit ini memverifikasi jaminan privasi **Stempel Dokumen v1.0** pada APK rilis: nol izin, tanpa `INTERNET`, tanpa pustaka/API jaringan, tanpa log sensitif, tanpa penyimpanan sesi, serta backup yang dimatikan. Seluruh bukti perintah tersimpan di `docs/qa/evidence/privacy/`.

| Item | Nilai |
|---|---|
| Tanggal audit | 30 Desember 2026 |
| APK yang diaudit | `dist/stempel-dokumen-release.apk` (salinan dari `app/build/outputs/apk/release/app-release.apk`) |
| Ukuran APK | 2.500.324 byte (**2,38 MB**) — target NFR-05: ≤ 15 MB |
| SHA-256 APK | `ab4d2a1158a0c0c59eb706ae087f32c257212597108bd3877d7befe22c24b64d` |
| Versi | `versionCode=1`, `versionName=1.0`, `applicationId=com.stempeldokumen.app` |
| Tanda tangan | APK Signature Scheme v2 valid; sertifikat `CN=Stempel Dokumen Lokal, OU=QA, O=Lokal, L=Contoh, ST=Contoh, C=ID`; SHA-256 sertifikat `67479246f7dd984468c0b694225555147c1c02a8400364f7cf8e6ef784120594` |
| Pemeriksa | Build agent — QA otomatis |
| Status | **DISETUJUI** — semua kriteria audit lulus |

## 1. Ringkasan hasil

| # | Pemeriksaan | Hasil | Bukti |
|---|---|---|---|
| 1 | `:app:verifyNoPermissions` (guard Gradle pada `check`) | **LULUS** — `verifyNoPermissions: OK - no <uses-permission>` pada merged manifest rilis | `evidence/privacy/verify-no-permissions-positif.txt` |
| 2 | Uji negatif guard (menambah sementara `<uses-permission android:name="android.permission.INTERNET" />`) | **LULUS** — build gagal dengan `Release manifest must declare zero permissions, found: <uses-permission android:name="android.permission.INTERNET" />`; baris uji dihapus kembali dan guard kembali lulus | `evidence/privacy/verify-no-permissions-negatif.txt` |
| 3 | `aapt2 dump permissions` pada APK rilis | **LULUS** — hanya `package: com.stempeldokumen.app`; **0 izin** | `evidence/privacy/rilis-apk-audit.txt` |
| 4 | Atribut manifest rilis (`aapt2 dump xmltree AndroidManifest.xml`) | **LULUS** — `allowBackup=false`, `fullBackupContent=false`, `dataExtractionRules=@0x7f0d0000`; tidak ada `usesCleartextTraffic`, `debuggable` tidak ada, tidak ada `<uses-permission>` | `evidence/privacy/rilis-apk-audit.txt` |
| 5 | Aturan ekstraksi data (`res/xml/data_extraction_rules.xml`) | **LULUS** — seluruh domain dikecualikan dari `cloud-backup` dan `device-transfer` (`root`, `file`, `database`, `sharedpref`, `external`, dan varian `device_*`) | `app/src/main/res/xml/data_extraction_rules.xml` |
| 6 | Inventaris dependensi `releaseRuntimeClasspath` | **LULUS** — hanya Kotlin stdlib, AndroidX Core/Activity/Lifecycle/Compose UI/Material 3, kotlinx-coroutines-android; **0** pustaka jaringan/analytics/penyimpanan | `evidence/privacy/dependensi-release.txt` |
| 7 | Pemindaian kode `app/src/main` (46 berkas `.kt`/`.xml`) | **LULUS** — 0 API jaringan, 0 WebView, 0 analytics, 0 `SharedPreferences`/`DataStore`/SQLite/Room, 0 file I/O langsung, 0 `Log`/`println`/`printStackTrace`/`System.out`/`System.err` | `evidence/privacy/scan-kode.txt` |
| 8 | Inventaris isi APK + pemindaian string `classes.dex` | **LULUS** — 103 entri, 1 dex, tanpa `okhttp`/`retrofit`/`firebase`/`WebView`/`java/net`/`SharedPreferences`/`SQLite`/`datastore`; URL di dex hanya namespace XML Android dan pesan galat framework Compose/Kotlin | `evidence/privacy/inventaris-apk.txt` |
| 8b | APK debug (AC T-102: manifest debug & rilis 0 izin) | **LULUS** — `aapt2 dump permissions app-debug.apk` hanya `package: com.stempeldokumen.app`; merged manifest debug 0 `<uses-permission>` | `evidence/privacy/izin-debug-apk.txt` |
| 9 | `FLAG_SECURE` | **LULUS** — hanya dipasang saat `!BuildConfig.DEBUG` di `MainActivity.kt:25-26`; dibuktikan pada APK rilis di `docs/qa/uji-rilis.md` §5 | `docs/qa/evidence/release/` |
| 10 | Sesi tidak tersimpan di disk | **LULUS** — tidak ada API persistensi di kode; `run-as ... ls -laR files cache databases` pada build debug setelah E2E hanya berisi `cache/` dan `files/` kosong; build rilis setelah proses mati kembali ke Beranda bersih | `docs/qa/e2e.md`, `docs/qa/evidence/release/proses-mati.txt` |

## 2. Guard build `verifyNoPermissions` (T-103)

`app/build.gradle.kts` mendaftarkan task `verifyNoPermissions` yang membaca manifest rilis hasil merge (`build/intermediates/merged_manifests/release/**/AndroidManifest.xml`) dan melempar `GradleException` bila menemukan `<uses-permission ...>`. Task ini di-`dependsOn` oleh `check` dan otomatis berjalan saat `assembleRelease`/`package.ps1 -Build release`.

Konfigurasi manifest (`app/src/main/AndroidManifest.xml`):

- Tidak ada `<uses-permission>` apa pun.
- `androidx.core` menyuntikkan `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` saat manifest merge; deklarasi `<permission>` dan `<uses-permission>` untuk izin tersebut dihapus dengan `tools:node="remove"` sehingga manifest merge dan `aapt2 dump permissions` tetap kosong.
- `android:allowBackup="false"`, `android:fullBackupContent="false"`, `android:dataExtractionRules="@xml/data_extraction_rules"`.

Hasil:

```text
$ .\gradlew.bat :app:verifyNoPermissions --console=plain
> Task :app:verifyNoPermissions
verifyNoPermissions: OK - no <uses-permission> in build\intermediates\merged_manifests\release\processReleaseManifest\AndroidManifest.xml
BUILD SUCCESSFUL
```

Uji negatif: dengan sementara menambahkan `<uses-permission android:name="android.permission.INTERNET" />` ke manifest, task gagal (`exit=1`) dan mencetak daftar izin yang ditemukan. Baris tersebut sudah dihapus kembali; manifest final tidak memuatnya (diverifikasi ulang dengan `Select-String` dan `aapt2 dump permissions`).

## 3. APK rilis (T-601)

```text
$ apksigner verify --verbose --print-certs dist/stempel-dokumen-release.apk
Verifies
Verified using v2 scheme (APK Signature Scheme v2): true
Number of signers: 1
Signer #1 certificate DN: CN=Stempel Dokumen Lokal, OU=QA, O=Lokal, L=Contoh, ST=Contoh, C=ID
Signer #1 certificate SHA-256 digest: 67479246f7dd984468c0b694225555147c1c02a8400364f7cf8e6ef784120594

$ aapt2 dump permissions dist/stempel-dokumen-release.apk
package: com.stempeldokumen.app
```

Bukti lengkap: `evidence/privacy/rilis-apk-audit.txt` dan `evidence/privacy/rilis-package.txt` (keluaran `scripts/package.ps1 -Build release`: ukuran, SHA-256, `apksigner verify`).

- Build rilis: `isMinifyEnabled = true`, `isShrinkResources = true`, `proguard-android-optimize.txt` + `app/proguard-rules.pro`.
- Keystore lokal berada **di luar repositori** (`..\stempel-keystore\stempel-release.jks`); `keystore.properties` ada di root proyek dan di-ignore oleh `.gitignore` bersama `*.jks`, `*.keystore`, `local.properties`, `build/`, `artifacts/`, `dist/`.
- `dumpsys package com.stempeldokumen.app` pada APK terpasang: `versionName=1.0`, `versionCode=1`, `apkSigningVersion=2`, `flags=[ HAS_CODE ALLOW_CLEAR_USER_DATA ]` (tanpa `DEBUGGABLE`), `runtime permissions:` kosong.

## 4. Dependensi rilis

Dependensi langsung pada `releaseRuntimeClasspath` (`:app:dependencies --configuration releaseRuntimeClasspath`):

```text
+--- org.jetbrains.kotlin:kotlin-stdlib:2.2.21
+--- androidx.core:core-ktx:1.18.0
+--- androidx.activity:activity-compose:1.12.4
+--- androidx.lifecycle:lifecycle-runtime-ktx:2.10.0
+--- androidx.lifecycle:lifecycle-runtime-compose:2.10.0
+--- androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0
+--- androidx.compose:compose-bom:2026.01.01
+--- androidx.compose.ui:ui -> 1.10.2
+--- androidx.compose.ui:ui-graphics -> 1.10.2
+--- androidx.compose.ui:ui-tooling-preview -> 1.10.2
+--- androidx.compose.material3:material3 -> 1.4.0
\--- org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2
```

Pemindaian seluruh pohon dependensi (687 baris, termasuk transitif) untuk kata kunci `okhttp`, `retrofit`, `ktor`, `grpc`, `firebase`, `play-services`, `analytics`, `volley`, `gson`, `moshi`, `room`, `datastore`, `sqlite`, `work-runtime`, `browser`, `webkit`, `media3`, `exoplayer`, `ads`, `adjust`, `sentry`, `bugsnag`, `amplitude`, `mixpanel`, `segment`, `facebook`, `appsflyer`, `onesignal`: **0 cocok**.

Catatan: AndroidX Activity/Compose membawa `androidx.profileinstaller` (receiver lokal `ProfileInstallReceiver` untuk baseline profile) dan pustaka native `androidx.graphics.path` (`libandroidx.graphics.path.so` untuk 4 ABI). Keduanya lokal, tidak memiliki izin, dan tidak melakukan komunikasi jaringan. Semua komponen berada di dalam paket `com.stempeldokumen.app` (`PackageManager` tidak melaporkan izin apa pun).

## 5. Pemindaian kode sumber

Cakupan: 46 berkas `.kt` dan `.xml` di `app/src/main` (lihat `evidence/privacy/scan-kode.txt` untuk tabel lengkap).

| Kategori | Pola yang dicari | Temuan |
|---|---|---|
| Jaringan | `java.net.`, `okhttp`, `retrofit`, `ktor`, `HttpURLConnection`, `URL(`, `Socket`, `InetAddress`, `WebView`, `loadUrl`, `android.webkit` | 0 |
| Analytics/telemetri | `Firebase`, `Analytics`, `Telemetry`, `Crashlytics`, `Sentry` | 0 |
| Penyimpanan | `SharedPreferences`, `getSharedPreferences`, `DataStore`, `getPreferences`, `SQLite`, `Room`, `openOrCreateDatabase`, `SavedStateHandle` | 0 penggunaan; `SavedStateHandle` hanya muncul di 2 komentar yang menegaskan sesi tidak dipersistensi (`StampUiState.kt:17`, `StampViewModel.kt:44`) |
| Berkas langsung | `File(`, `FileOutputStream`, `FileWriter`, `writeText`, `writeBytes`, `createTempFile`, `cacheDir`, `getExternalFilesDir`, `filesDir`, `deleteFile` | 0 — satu-satunya penulisan adalah `MediaStoreStampSaver` melalui `ContentResolver.openOutputStream` ke `Pictures/StempelDokumen` (aksi eksplisit pengguna) |
| Log | `Log.`, `println(`, `printStackTrace`, `System.out`, `System.err` | 0 |
| Lain-lain | `usesCleartextTraffic`, `setWebContentsDebuggingEnabled` | 0 |
| Keamanan layar | `BuildConfig.DEBUG` / `FLAG_SECURE` | hanya `MainActivity.kt:25-26`: `if (!BuildConfig.DEBUG) window.addFlags(FLAG_SECURE)` |

## 6. Isi APK rilis

`evidence/privacy/inventaris-apk.txt` — 103 entri:

| Kelompok | Jumlah | Keterangan |
|---|---|---|
| `classes.dex` | 1 | seluruh kode aplikasi + dependensi setelah R8 |
| `res/` + `resources.arsc` + `AndroidManifest.xml` | 16 | resource terkompresi/shrink |
| `META-INF/` | 70 | tanda tangan v2 (v1 JAR signing tidak dipakai: `false`) |
| `lib/` | 4 | hanya `libandroidx.graphics.path.so` (arm64-v8a, armeabi-v7a, x86, x86_64) |
| `assets/` | 2 | `dexopt/baseline.prof`, `baseline.profm` |
| `kotlin/` + metadata | 10 | metadata toolchain Kotlin |

Pemindaian string pada `classes.dex`:

| String | Jumlah |
|---|---|
| `okhttp`, `retrofit`, `firebase`, `google-analytics`, `WebView`, `HttpURLConnection`, `java/net/`, `Socket`, `SharedPreferences`, `SQLite`, `datastore` | 0 |
| URL yang tersisa | `http://schemas.android.com/apk/res/android` (namespace XML), `https://goo.gle/compose-feedback` (pesan galat Compose), `https://youtrack.jetbrains.com/issue/KT-55980` (pesan galat Kotlin) — bukan endpoint aplikasi |

## 7. Backup, metadata, dan sesi

- **Backup**: `allowBackup=false`, `fullBackupContent=false`, dan `dataExtractionRules` yang mengecualikan seluruh domain dari cloud backup maupun device-to-device transfer (terverifikasi di manifest rilis hasil `aapt2 dump xmltree`).
- **Metadata output**: file hasil `Stempel_20261230_083131.jpg` dari uji rilis memiliki **0 tag EXIF**, mode RGB, hanya kunci `jfif*`, `dpi`, `icc_profile` (Pillow 11.3.0). Hash foto sumber `ktp_contoh.jpg` di perangkat identik dengan `testdata/samples/ktp_contoh.jpg` (`4e96a8d1…6a2c`) sebelum/sesudah ekspor.
- **Sesi di memori**: `StampViewModel` tidak memakai `SavedStateHandle`; tidak ada database, prefs, cache foto, atau file sementara. Setelah `am force-stop` di APK rilis (editor berisi foto + isian `Sesi uji proses mati`), peluncuran ulang kembali ke Beranda bersih tanpa `EditText` dan tanpa sisa teks (`docs/qa/evidence/release/proses-mati.txt`).
- **Direktori privat pada build rilis**: build rilis non-debuggable sehingga `run-as` tidak tersedia (memang disengaja). Pemeriksaan `run-as ... ls -laR files cache databases` dilakukan pada build debug di `docs/qa/e2e.md` (hasil: hanya `cache/` dan `files/` kosong). Direktori berkas eksternal aplikasi (`/sdcard/Android/data/com.stempeldokumen.app`) tidak ada pada build rilis.

## 8. Batasan & catatan residual (bukan temuan)

- **Photo Picker sistem**: pemilihan foto memakai `PickVisualMedia` (Photo Picker Android). Jika pengguna memilih sumber cloud di dalam picker sistem, penjelajahan dan pengunduhan dilakukan oleh proses sistem/penyedia cloud; aplikasi hanya menerima berkas yang dipilih. Aplikasi sendiri tidak memiliki izin internet.
- **Galeri**: hasil ekspor memang ditulis ke `Pictures/StempelDokumen` lewat MediaStore agar pengguna dapat mengirimkannya; ini adalah tindakan eksplisit pengguna (tombol **Simpan Hasil**).
- **Papan ketik (IME)**: teks yang diketik pengguna diproses oleh aplikasi papan ketik sistem yang dipilih pengguna; aplikasi tidak menyimpan atau mencatatnya.
- **Debug build**: `FLAG_SECURE` dimatikan di build debug agar QA dapat mengambil tangkapan layar; build debug tidak pernah didistribusikan. APK rilis mengaktifkan `FLAG_SECURE` (lihat `docs/qa/uji-rilis.md` §5).

## 9. Daftar bukti

| Berkas | Isi |
|---|---|
| `evidence/privacy/verify-no-permissions-positif.txt` | Keluaran guard saat manifest bersih (exit 0) |
| `evidence/privacy/izin-debug-apk.txt` | `aapt2 dump permissions app-debug.apk` + jumlah `<uses-permission>` merged manifest debug = 0 |
| `evidence/privacy/verify-no-permissions-negatif.txt` | Keluaran guard saat manifest sementara diberi `INTERNET` (exit 1) |
| `evidence/privacy/rilis-package.txt` | Keluaran `scripts/package.ps1 -Build release` (build R8, ukuran, SHA-256, `apksigner verify`) |
| `evidence/privacy/rilis-apk-audit.txt` | `apksigner verify --print-certs`, `aapt2 dump permissions`, atribut manifest rilis |
| `evidence/privacy/dependensi-release.txt` | Dependensi langsung + pemindaian pohon dependensi |
| `evidence/privacy/scan-kode.txt` | Pemindaian 46 berkas sumber utama |
| `evidence/privacy/inventaris-apk.txt` | Isi APK dan pemindaian string `classes.dex` |
| `evidence/release/proses-mati.txt` | Uji proses mati pada APK rilis |
| `docs/qa/e2e.md` | E2E mode pesawat + pemeriksaan `files/`, `cache/`, `databases/` |

## 10. Sign-off

| Peran | Nama | Tanggal | Keputusan |
|---|---|---|---|
| Pemeriksa audit privasi (T-602) | Build agent — QA otomatis | 30 Desember 2026 | **DISETUJUI** — APK rilis 0 izin, tanpa `INTERNET`, tanpa dependensi/API jaringan, tanpa log sensitif, backup mati, sesi hanya di memori |
