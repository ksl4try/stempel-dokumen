# Uji Asap Rilis, Performa, Proteksi Layar & Aksesibilitas (T-407, T-601, T-603)

Dokumen ini mencatat bukti build rilis, pemasangan APK rilis di emulator referensi, pengulangan alur utama dalam mode pesawat, pengukuran performa NFR-05, verifikasi `FLAG_SECURE`, uji proses mati, serta hardening runtime & aksesibilitas (T-407). Hanya **dokumen sintetis "CONTOH"** dari `testdata/samples/` yang dipakai.

| Item | Nilai |
|---|---|
| Tanggal uji | 30 Desember 2026 |
| Perangkat | AVD `Medium_Phone_API_36.1` (Android 16, API 36.1), 1080x2400, density 420, `emulator-5554` |
| APK | `dist/stempel-dokumen-release.apk` (salinan `app/build/outputs/apk/release/app-release.apk`), **2.500.324 byte (2,38 MB)** |
| SHA-256 APK | `ab4d2a1158a0c0c59eb706ae087f32c257212597108bd3877d7befe22c24b64d` |
| Tanda tangan | v2 valid; `CN=Stempel Dokumen Lokal, OU=QA, O=Lokal, L=Contoh, ST=Contoh, C=ID`; SHA-256 sertifikat `67479246…0594` |
| Mode pesawat | **AKTIF** selama seluruh alur (`settings get global airplane_mode_on` = `1`) |
| Animasi | skala jendela/transisi/animator = 0 (kestabilan pengukuran) |
| Perangkat fisik | **Tidak ada** — `adb devices -l` hanya menampilkan `emulator-5554` (lihat §8) |
| Alat bantu | `scripts/ui.ps1`, `scripts/package.ps1`, `scripts/push-samples.ps1` (lihat `scripts/README.md`) |

## 1. Build rilis & tanda tangan (T-601)

- `app/build.gradle.kts`: build type `release` dengan `isMinifyEnabled = true`, `isShrinkResources = true`, `proguard-android-optimize.txt` + `app/proguard-rules.pro`; signing config `release` dibaca dari `keystore.properties` (gitignored). Keystore lokal berada di luar repositori (mis. `..\stempel-keystore\stempel-release.jks`).
- Perintah: `powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\package.ps1 -Build release` → `BUILD SUCCESSFUL` (R8 + resource shrink + package + `apksigner verify` + salin ke `dist\`).
- Keluaran lengkap: `docs/qa/evidence/privacy/rilis-package.txt`; verifikasi tanda tangan & izin: `docs/qa/evidence/privacy/rilis-apk-audit.txt`.

| Pemeriksaan | Hasil |
|---|---|
| `apksigner verify` | `Verifies`; v2 = `true`; 1 penanda tangan; v1/v3/v4 = `false` |
| Ukuran APK | 2.500.324 byte (2,38 MB) ≤ 15 MB (NFR-05) |
| `aapt2 dump permissions` | hanya `package: com.stempeldokumen.app` (0 izin) |
| `dumpsys package` setelah dipasang | `versionName=1.0`, `versionCode=1`, `apkSigningVersion=2`, `flags=[ HAS_CODE ALLOW_CLEAR_USER_DATA ]` (tanpa `DEBUGGABLE`), `runtime permissions:` kosong, `primaryCpuAbi=x86_64` |

## 2. Pemasangan & alur utama rilis (T-603)

Persiapan: APK debug & test dicopot lebih dulu (`adb uninstall com.stempeldokumen.app.test`, `adb uninstall com.stempeldokumen.app`) karena kunci tanda tangannya berbeda; lalu `adb install dist\stempel-dokumen-release.apk` → `Success`. Mode pesawat diaktifkan; hanya `ktp_contoh.jpg` yang tersisa di `/sdcard/Pictures/StempelUji` (hasil debug sebelumnya dibersihkan dari perangkat).

| # | Aksi | Hasil | Bukti |
|---|---|---|---|
| 1 | Luncurkan aplikasi (cold, `am start -W`) | `Status: ok`, `LaunchState: COLD`, `TotalTime: 513 / 414 / 415 ms` (3× setelah `force-stop`); 1.210 ms pada peluncuran pertama setelah instal ulang bersih | `evidence/release/cold-start.txt` |
| 2 | Beranda → **Pilih Foto** | Photo Picker sistem terbuka; 1 thumbnail `Photo taken on Dec 30, 2026 12:47 AM` (hanya `ktp_contoh.jpg`) | `evidence/release/ui-00-picker.xml` |
| 3 | Pilih thumbnail KTP | Kembali ke editor; `EditText` kosong; petunjuk "Isi kedua kolom untuk melihat pratinjau stempel."; penghitung `0/60` keduanya; `content-desc="Foto dokumen"` | `evidence/release/ui-01-editor-kosong.xml` |
| 4 | Isi **Untuk keperluan** = `Persyaratan pembukaan rekening`, **Dikirim kepada** = `PT Bank Contoh` | Field terisi; penghitung `30/60` & `14/60`; pratinjau `content-desc="Pratinjau foto dengan stempel"` muncul; tanggal otomatis `30 Desember 2026`; tombol **Ganti Foto** & **Simpan Hasil** tersedia | `evidence/release/ui-02-editor-terisi.xml` |
| 5 | **Simpan Hasil** | Lembar sukses muncul: "Stempel tersimpan", "Tersimpan di Galeri (Pictures/StempelDokumen)", "Nama file: `Stempel_20261230_083131.jpg`", tombol **Buat Lagi** dan **Selesai**. Terdeteksi **2.987 ms** setelah tap (termasuk overhead `input tap` + `uiautomator dump`) | `evidence/release/ui-03-lembar-sukses.xml` |
| 6 | **Selesai** | Kembali ke Beranda bersih; tidak ada `EditText`; sesi dibuang | `evidence/release/ui-04-home-setelah-selesai.xml` |
| 7 | Periksa MediaStore & berkas | 1 baris baru: `Stempel_20261230_083131.jpg`, `Pictures/StempelDokumen/`, `1200x1600`, `506880` byte, `owner_package_name=com.stempeldokumen.app`; foto sumber tetap `ktp_contoh.jpg` milik `com.android.shell` | keluaran `content query` (lihat di bawah) |
| 8 | Tarik & periksa berkas hasil | JPEG 1200×1600 RGB, **0 tag EXIF**, info hanya `icc_profile`, `jfif*`; SHA-256 `ba3cd80ed6e46c6807c64ca5dee578fc1fe877f6f76c394c5bc3c2a653ae0466` — **identik byte-per-byte** dengan ekspor harness T-206 (`ktp_contoh_jpg.jpg`) dan ekspor final T-505 | `evidence/release/Stempel_20261230_083131.jpg` |
| 9 | Integritas sumber | SHA-256 `/sdcard/Pictures/StempelUji/ktp_contoh.jpg` di perangkat = `4e96a8d177024776a519f8593b2822208a2ec2d816491f23f7bdf8fe3d9f6a2c` = `testdata/samples/ktp_contoh.jpg` (tidak berubah) | keluaran `sha256sum` (lihat di bawah) |

Keluaran MediaStore setelah **Simpan Hasil**:

```text
Row: 0 _display_name=ktp_contoh.jpg, relative_path=Pictures/StempelUji/, width=1200, height=1600, _size=196536, owner_package_name=com.android.shell
Row: 1 _display_name=Stempel_20261230_083131.jpg, relative_path=Pictures/StempelDokumen/, width=1200, height=1600, _size=506880, owner_package_name=com.stempeldokumen.app
```

Catatan: karena `FLAG_SECURE` aktif di build rilis, tangkapan layar tidak dapat dipakai sebagai bukti visual; bukti alur rilis berupa dump hierarki UI (`uiautomator`, tetap berfungsi karena berbasis aksesibilitas), keluaran MediaStore, berkas hasil yang ditarik, serta status jendela sistem.

## 3. Performa (NFR-05)

Target NFR-05 (emulator referensi API 36.1): cold start ≤ 2,5 dtk; pratinjau ≤ 300 ms setelah debounce 150 ms (foto 12 MP); ekspor+simpan ≤ 5 dtk; APK rilis ≤ 15 MB.

Harness performa: `app/src/androidTest/java/com/stempeldokumen/app/qa/QaPerformanceHarnessTest.kt` (`measurePreviewAndExportOn12MegapixelPhoto`) membuat JPEG **12 MP (3000×4000)** sintetis dari `ktp_contoh.jpg`, lalu mengukur:

- pratinjau: `ImagePipeline.decodeForPreview` (≤1600 px) + `WatermarkRenderer.render` — yang terjadi **setelah** debounce 150 ms;
- jalur controller penuh: `PreviewRenderController.submit` → `Ready` (termasuk debounce 150 ms);
- ekspor: `StampExporter.export` produksi (decode ≤4096 px → render → JPEG 92) + `MediaStoreStampSaver` (tulis ke `Pictures/StempelDokumen` + publish).

Hasil (`docs/qa/evidence/release/perf.txt`, build debug, emulator, 5 iterasi setelah 1 pemanasan):

| Metrik | Target | Terukur | Status |
|---|---|---|---|
| Cold start (rilis, `am start -W` setelah `force-stop`) | ≤ 2.500 ms | 513 / 414 / 415 ms; 1.210 ms pada peluncuran pertama setelah instal ulang | **LULUS** |
| Pratinjau 12 MP setelah debounce (decode ≤1600 + render) | ≤ 300 ms | 242,1–271,9 ms; **median 254,7 ms** | **LULUS** |
| Jalur controller pratinjau penuh (termasuk debounce 150 ms) | 150 ms + ≤ 300 ms | 440,1–465,3 ms; median 441,7 ms | **LULUS** |
| Ekspor + simpan 12 MP (produksi, ke MediaStore) | ≤ 5.000 ms | 737,4–1.093,1 ms; **median 960,8 ms** | **LULUS** |
| Ekspor rilis lewat UI (tap → lembar sukses terdeteksi) | ≤ 5.000 ms | 2.987 ms termasuk overhead `adb input tap` + `uiautomator dump` (± 2 dtk) | **LULUS** |
| Ukuran APK rilis | ≤ 15 MB | 2,38 MB | **LULUS** |

Catatan metodologi: harness instrumentasi hanya dapat berjalan pada build debug (build rilis non-debuggable). Angka pratinjau build debug berada di bawah target; build rilis memakai kode yang sama dengan R8 yang lebih ramping. Angka ekspor rilis diukur langsung pada APK rilis lewat alur UI.

## 4. Uji proses mati (NFR-02)

| Langkah | Hasil | Bukti |
|---|---|---|
| Buka picker dari Beranda, pilih `ktp_contoh.jpg`, isi **Untuk keperluan** = `Sesi uji proses mati` (sebelum proses mati) | Editor memuat foto + teks `Sesi uji proses mati` | `evidence/release/ui-05-sebelum-proses-mati.xml` |
| `adb shell am force-stop com.stempeldokumen.app` | Proses berhenti (`pidof` → exit code 1) | `evidence/release/proses-mati.txt` |
| Jalankan ulang `am start -W` | `LaunchState: COLD`, `TotalTime: 965 ms` | `evidence/release/proses-mati.txt` |
| Periksa tampilan | Beranda bersih: "Stempel foto dokumen sebelum dikirim." + "Pilih Foto"; 0 `EditText`; teks `Sesi uji proses mati` tidak ada; dump identik dengan kondisi setelah **Selesai** (SHA-256 `2FA9F1BA…6CF6` untuk `ui-04` dan `ui-06`) | `evidence/release/ui-06-setelah-proses-mati.xml` |
| Berkas eksternal aplikasi | `ls /sdcard/Android/data/com.stempeldokumen.app` → `No such file or directory` (aplikasi rilis tidak pernah menulis ke sana) | `evidence/release/proses-mati.txt` |
| Penyimpanan privat | Build rilis non-debuggable sehingga `run-as` tidak tersedia (by design); verifikasi `files/`, `cache/`, `databases/` lewat `run-as` dilakukan pada build debug di `docs/qa/e2e.md` (hanya `cache/` dan `files/` kosong). Pemindaian kode: tidak ada API persistensi (`docs/qa/audit-privasi.md` §5) | `docs/qa/e2e.md`, `docs/qa/audit-privasi.md` |

## 5. Proteksi layar `FLAG_SECURE` (NFR-04)

| Pemeriksaan | Hasil | Bukti |
|---|---|---|
| Flag jendela (`dumpsys window windows`) | `fl=LAYOUT_IN_SCREEN SECURE LAYOUT_INSET_DECOR SPLIT_TOUCH HARDWARE_ACCELERATED DRAWS_SYSTEM_BAR_BACKGROUNDS` pada `com.stempeldokumen.app/com.stempeldokumen.app.MainActivity` | keluaran `dumpsys window` (lihat di bawah) |
| `screencap` saat aplikasi di depan | Area konten aplikasi (y=63..2337, 2.455.920 piksel): **0 piksel tidak hitam** (extrema (0,0) di ketiga kanal). Hanya status bar sistem (di luar jendela aplikasi) yang tergambar (ikon baterai) | `evidence/release/01-screencap-app-release.png`, `evidence/release/flag-secure-analysis.txt` |
| Cuplikan recent apps | Kartu aplikasi di layar Recents hampir seluruhnya hitam: **974.438 dari 1.008.000 piksel (96,7%)** pada area kartu; yang tersisa hanya chip judul sistem "Stempel Dok…" (label + ikon aplikasi), tanpa isi dokumen | `evidence/release/02-recents-release.png` |
| Build debug | `FLAG_SECURE` sengaja tidak dipasang di build debug agar QA dapat mengambil tangkapan layar (lihat `MainActivity.kt:25-26`); build debug tidak didistribusikan | `app/src/main/java/com/stempeldokumen/app/MainActivity.kt` |

```text
Window #8 Window{… u0 com.stempeldokumen.app/com.stempeldokumen.app.MainActivity}:
mAttrs={(0,0)(fillxfill) … ty=BASE_APPLICATION …}
fl=LAYOUT_IN_SCREEN SECURE LAYOUT_INSET_DECOR SPLIT_TOUCH HARDWARE_ACCELERATED DRAWS_SYSTEM_BAR_BACKGROUNDS
```

Status bar (jam, ikon pesawat, baterai) adalah jendela sistem di luar aplikasi sehingga tetap terekam; tidak ada satu piksel pun dari isi aplikasi yang bocor.

## 6. Hardening runtime & aksesibilitas (T-407)

### 6.1 Semantics, label, pengumuman, target sentuh

- **Label & deskripsi**: tombol kembali `contentDescription="Kembali"`; gambar editor `contentDescription="Foto dokumen"` atau `"Pratinjau foto dengan stempel"` (terverifikasi di dump UI debug & rilis); overlay memuat `clearAndSetSemantics { contentDescription = … }` untuk status memuat/galat; penghitung karakter memakai `contentDescription` mis. `0/60`; ikon dekoratif memakai `contentDescription = null` agar tidak diumumkan ganda.
- **Live region**: `Polite` untuk petunjuk/status memuat, blok tanggal, petunjuk pratinjau, galat beranda, status menyimpan; `Assertive` untuk banner galat decode, galat field kosong setelah fokus hilang, galat simpan, judul lembar sukses ("Stempel tersimpan"), dan judul dialog "Buang perubahan?" (`heading()`).
- **Judul & fokus**: `heading()` pada judul beranda dan dialog; urutan fokus mengikuti urutan baca alami (TopAppBar → pratinjau → field 1 → field 2 → tanggal → Ganti Foto → Simpan Hasil); aksi utama memakai `Button` Material 3.
- **Target sentuh**: tombol teks memakai `heightIn(min = 48.dp)` (Kembali, Coba Lagi, Ganti Foto, tombol dialog), tombol utama `heightIn(min = 56.dp)`, tombol lembar sukses `heightIn(min = 52.dp)` — memenuhi NFR-08 (≥ 48dp) di atas ukuran minimum komponen Material 3.

### 6.2 Kontras warna (NFR-08)

`tools/check_contrast.py` menghitung rasio kontras WCAG 2.1 untuk seluruh pasangan warna yang dipakai layar, pada tema terang dan gelap. Keluaran lengkap: `docs/qa/evidence/a11y/kontras-tema.txt` — **HASIL: SEMUA LULUS** (0 pasangan gagal).

| Kategori | Tema terang | Tema gelap |
|---|---|---|
| 15 pasangan teks/ikon (minimum 4,5:1) | terendah **6,19:1** (`error` pada `background`), 6,01:1 untuk ikon aksen `primary` pada kartu | terendah **7,24:1** (`onSecondaryContainer`/`onErrorContainer`), 7,28:1 `onPrimaryContainer` |
| Non-teks (garis tepi field, indikator fokus; minimum 3:1) | `outline` 4,30:1; `primary` 6,33:1 | `outline` 5,83:1; `primary` 10,82:1 |

### 6.3 Skala font 200% & lanskap

Diuji di `StampAppUiTest` (Compose UI test, T-503; 16/16 lulus, 0 skip):

- `fontScale200KeepsHomeEditorWithErrorsAndSuccessSheetReachable`
- `landscapeHomeUsesWideLayoutAndEditorShowsPreviewBesideFormThroughSuccess`
- `landscapeWith200PercentFontStillReachesFieldsSaveAndSheet`

Ketiganya membuktikan Beranda, editor (termasuk galat), tombol **Ganti Foto**/**Simpan Hasil**, dan lembar sukses tetap dapat dijangkau tanpa kontrol hilang pada font 200% dan/atau lanskap.

### 6.4 Uji TalkBack manual alur utama

TalkBack (`com.google.android.marvin.talkback`) tersedia di AVD. Diaktifkan lewat `settings put secure enabled_accessibility_services com.google.android.marvin.talkback/…TalkBackService` + `accessibility_enabled 1`; `dumpsys accessibility` menunjukkan `Bound services:{Service[label=TalkBack, …]}`. Dialog izin notifikasi Android Accessibility Suite ditutup dengan `pm grant com.google.android.marvin.talkback android.permission.POST_NOTIFICATIONS`. Karena `FLAG_SECURE` dimatikan di build debug, tangkapan layar dapat diambil. Alur yang dijalankan (jelajah-sentuh + ketuk-dua / tombol Enter pada item terfokus):

| # | Aksi TalkBack | Hasil | Bukti |
|---|---|---|---|
| 1 | Beranda: fokus ke tombol **Pilih Foto** lalu aktifkan | Photo Picker sistem terbuka | — |
| 2 | Pilih thumbnail foto dokumen sintetis | Kembali ke editor; fokus pada pratinjau (`content-desc="Foto dokumen"`) dan petunjuk pratinjau | `evidence/a11y/01-talkback-pilih-foto-editor.png` |
| 3 | Fokus & aktifkan field **Untuk keperluan**, ketik `Uji Selesai`; fokus & aktifkan field **Dikirim kepada**, ketik `PT Contoh` | Kedua kolom terisi, penghitung `10/60` dan `9/60`, pratinjau stempel muncul (`content-desc="Pratinjau foto dengan stempel"`), tanggal terbaca | `evidence/a11y/02-talkback-kedua-kolom-terisi.png` |
| 4 | Fokus ke **Simpan Hasil**, aktifkan | Lembar sukses muncul: "Stempel tersimpan", "Tersimpan di Galeri (Pictures/StempelDokumen)", "Nama file: `Stempel_20261230_082118.jpg`", tombol **Buat Lagi** & **Selesai**; baris MediaStore baru tercatat | `evidence/a11y/03-talkback-lembar-sukses.png` |
| 5 | Fokus ke **Selesai** | Fokus terlihat pada tombol **Selesai** | `evidence/a11y/04-talkback-fokus-selesai.png` |
| 6 | Aktifkan **Selesai** | Kembali ke Beranda bersih ("Stempel foto dokumen sebelum dikirim." + "Pilih Foto"); tidak ada sisa isian | `evidence/a11y/05-talkback-kembali-beranda.png` |

Catatan: pada uji ini, ketuk-dua beruntun melalui `adb shell input tap` sekali waktu terdaftar ganda oleh TalkBack (membuka picker lagi); aktivasi item terfokus dengan tombol Enter (`keyevent 66`) berjalan konsisten dan dipakai untuk langkah 4–6. Setelah pengujian, TalkBack dinonaktifkan kembali (`accessibility_enabled=0`, `enabled_accessibility_services=null`, `Bound services:{}`).

### 6.5 Tidak ada log data sensitif

Pemindaian 46 berkas `app/src/main` (`docs/qa/evidence/privacy/scan-kode.txt`): `Log.` 0, `println(` 0, `printStackTrace` 0, `System.out` 0, `System.err` 0. Aplikasi tidak menulis log sama sekali, baik di debug maupun rilis.

## 7. Ringkasan hasil uji suite

| Suite | Jumlah | Lulus | Gagal | Skip | Bukti |
|---|---|---|---|---|---|
| Unit test (`:app:testDebugUnitTest`) | 113 (12 kelas) | 113 | 0 | 0 | `app/build/test-results/testDebugUnitTest/` (dijalankan ulang 30 Des 2026) |
| Instrumented test (`:app:connectedDebugAndroidTest`) | 36 | 36 | 0 | 0 | `artifacts/test-results/instrumented/` (run T-503, 71,6 dtk; 20 test pipeline/ekspor/saver + 16 test UI Compose) |
| Harness QA (dijalankan terpisah di AVD, bukan gerbang utama) | 3 | 3 | 0 | 0 | `QaCalibrationHarnessTest` (T-206, T-505) + `QaPerformanceHarnessTest` (T-603) |
| Total | **149** test gerbang + 3 harness | semua | 0 | 0 | — |

Tidak ada crash selama seluruh skenario uji rilis, E2E, kalibrasi, dan TalkBack.

## 8. Perangkat fisik

`adb devices -l` selama pengujian hanya menampilkan `emulator-5554` (AVD `Medium_Phone_API_36.1`). **Tidak ada HP fisik yang terhubung via USB debugging**, sehingga pengulangan alur utama di perangkat fisik **tidak dilakukan** dan dicatat sebagai keterbatasan (lihat `README.md`). Semua hasil di dokumen ini berlaku untuk emulator referensi API 36.1.

## 9. Daftar bukti

| Berkas | Isi |
|---|---|
| `evidence/release/cold-start.txt` | 3× pengukuran cold start APK rilis |
| `evidence/release/perf.txt` | Hasil harness performa 12 MP (pratinjau, controller, ekspor) |
| `evidence/release/ui-00-picker.xml` | Dump hierarki Photo Picker sistem (hanya `ktp_contoh.jpg`) |
| `evidence/release/ui-01-editor-kosong.xml` … `ui-06-setelah-proses-mati.xml` | Dump hierarki UI rilis pada tiap langkah |
| `evidence/release/Stempel_20261230_083131.jpg` | Berkas hasil ekspor APK rilis (identik byte dengan harness) |
| `evidence/release/01-screencap-app-release.png` | `screencap` saat aplikasi rilis di depan (konten hitam) |
| `evidence/release/02-recents-release.png` | Layar Recents (kartu aplikasi hitam) |
| `evidence/release/flag-secure-analysis.txt` | Analisis piksel kedua tangkapan layar di atas |
| `evidence/release/proses-mati.txt` | Ringkasan uji proses mati APK rilis |
| `evidence/a11y/01`…`05-talkback-*.png` | Tangkapan layar alur TalkBack (build debug) |
| `evidence/a11y/kontras-tema.txt` | Keluaran `tools/check_contrast.py` |
| `evidence/privacy/rilis-package.txt`, `evidence/privacy/rilis-apk-audit.txt` | Build rilis, tanda tangan, izin, manifest |

## 10. Sign-off

| Peran | Nama | Tanggal | Keputusan |
|---|---|---|---|
| QA rilis, performa, `FLAG_SECURE`, TalkBack & aksesibilitas (T-407, T-601, T-603) | Build agent — QA otomatis | 30 Desember 2026 | **DISETUJUI** — seluruh alur rilis lulus dalam mode pesawat; seluruh target NFR-05 terpenuhi; bukti `FLAG_SECURE` ada; tidak ada perangkat fisik terhubung (tercatat sebagai keterbatasan) |
