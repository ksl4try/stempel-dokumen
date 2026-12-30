# E2E Manual Mode Pesawat (T-504)

Bukti uji end-to-end alur utama **Stempel Dokumen** di emulator Android dengan **mode pesawat aktif** dan hanya **dokumen sintetis "CONTOH"** dari `testdata/samples/`. Tidak ada dokumen pribadi asli yang dipakai.

| Item | Nilai |
|---|---|
| Tanggal uji | 30 Desember 2026 |
| Perangkat | AVD `Medium_Phone_API_36.1` (Android 16, API 36.1), 1080x2400, density 420, `emulator-5554` |
| APK | `app-debug.apk` (build debug, commit kerja saat T-504) |
| Paket | `com.stempeldokumen.app` |
| Mode pesawat | **AKTIF** selama seluruh alur (`settings get global airplane_mode_on` = `1`) |
| Animasi | skala jendela/transisi/animator = 0 (hanya untuk kestabilan tangkapan layar) |
| Alat bantu | `scripts/push-samples.ps1`, `scripts/ui.ps1` (lihat `scripts/README.md`) |

> Catatan build debug: `FLAG_SECURE` sengaja dimatikan di build debug agar tangkapan layar QA bisa diambil. Build rilis mengaktifkan `FLAG_SECURE` dan dibuktikan terpisah di `docs/qa/uji-rilis.md`.

## 1. Persiapan

| Langkah | Perintah | Hasil |
|---|---|---|
| Reset data aplikasi | `adb shell pm clear com.stempeldokumen.app` | `Success` |
| Push 1 sampel sintetis (KTP) + scan MediaStore | `scripts\push-samples.ps1 -Clean -Names ktp_contoh.jpg` | `Pushed 1 sample(s) to /sdcard/Pictures/StempelUji; MediaStore indexed 1 readable image(s).` |
| Aktifkan mode pesawat | `adb shell cmd connectivity airplane-mode enable` | `airplane_mode_on=1` (ikon pesawat tampil di tangkapan layar) |
| Jalankan aplikasi | `adb shell am start -W -n com.stempeldokumen.app/.MainActivity` | `Status: ok`, `LaunchState: COLD`, `TotalTime: 1077` ms |

## 2. Alur yang dijalankan

| # | Aksi pengguna | Yang diharapkan | Hasil | Bukti |
|---|---|---|---|---|
| 1 | Beranda → **Pilih Foto** | Photo Picker sistem terbuka, hanya menampilkan foto yang di-push | LULUS — `com.google.android.photopicker/.MainActivity` di depan; banner "Stempel Dokumen will only have access to the photos you select"; 1 thumbnail `ktp_contoh.jpg` | `evidence/e2e/01-picker-ktp.png` |
| 2 | Pilih thumbnail KTP | Kembali ke editor, pratinjau foto tampil, kolom kosong, tombol **Simpan Hasil** nonaktif | LULUS — `content-desc="Foto dokumen"`, petunjuk "Isi kedua kolom untuk melihat pratinjau stempel.", `0/60` di kedua kolom, tombol Simpan `enabled=false` | `evidence/e2e/03-editor-awal-petunjuk.png` |
| 3 | Isi **Untuk keperluan** = `Persyaratan pembukaan rekening`, **Dikirim kepada** = `PT Bank Contoh` (via `adb shell input text`) | Penghitung `30/60` dan `14/60`, pratinjau stempel muncul (content-desc `Pratinjau foto dengan stempel`), tombol Simpan aktif | LULUS — lihat tangkapan layar; tanggal otomatis "30 Desember 2026" + "Otomatis mengikuti tanggal hari ini" | `evidence/e2e/02-editor-dua-kolom-terisi.png` |
| 4 | **Ganti Foto** → batalkan picker dengan tombol Back sistem | Tetap di editor; foto, kedua kolom, dan pratinjau tidak berubah | LULUS — aktivitas teratas kembali `com.stempeldokumen.app/.MainActivity`; field tetap `Persyaratan pembukaan rekening` / `PT Bank Contoh`; `Pratinjau foto dengan stempel` tetap ada (dump UI identik dengan langkah 3) | `evidence/e2e/02-editor-dua-kolom-terisi.png` |
| 5 | **Ganti Foto** → pilih sampel sintetis KK (`kk_contoh.jpg`, di-push dengan `scripts\push-samples.ps1 -Clean -Names kk_contoh.jpg`) | Foto diganti ke KK, kedua kolom & tanggal tetap, pratinjau di-render ulang untuk KK | LULUS — pratinjau menampilkan KK bertanda "CONTOH"; field tetap `Persyaratan pembukaan rekening` / `PT Bank Contoh` | `evidence/e2e/05-foto-diganti-kk.png` |
| 6 | **Simpan Hasil** | Lembar sukses muncul: judul, lokasi, nama file, tombol **Buat Lagi** dan **Selesai** | LULUS — "Stempel tersimpan", "Tersimpan di Galeri (Pictures/StempelDokumen)", "Nama file: `Stempel_20261230_012406.jpg`" | `evidence/e2e/06-lembar-sukses.png` |
| 7 | **Buat Lagi** → pilih foto dari picker (thumbnail `12:47 AM`, yaitu `kk_contoh.jpg`) | Picker terbuka; setelah memilih, editor **bersih**: kedua kolom kosong, `0/60`, tombol Simpan nonaktif, foto baru dimuat | LULUS — editor menampilkan `Foto dokumen` + petunjuk pratinjau + `0/60`; tidak ada sisa isian/pratinjau sesi sebelumnya | `evidence/e2e/07-buat-lagi-editor-bersih.png` |
| 8 | Tombol **Back** sistem di editor yang berisi foto | Dialog "Buang perubahan?" dengan "Tetap di Sini" dan "Buang" | LULUS — teks "Buang perubahan?" / "Foto dan isian ini tidak disimpan." | `evidence/e2e/08-dialog-buang-perubahan.png` |
| 9 | **Buang** | Kembali ke Beranda; sesi dibuang | LULUS — Beranda tampil lengkap ("Pilih Foto" dan seluruh teks) | `evidence/e2e/09-kembali-ke-beranda.png` |

Catatan: jalur **Selesai** pada lembar sukses diuji di `StampAppUiTest` (Compose UI test, T-503) dan diulang pada uji rilis (`docs/qa/uji-rilis.md`).

## 3. Verifikasi MediaStore & berkas hasil

Sebelum ekspor, MediaStore hanya berisi foto sumber milik `com.android.shell`:

```
Row: 0 _display_name=kk_contoh.jpg, relative_path=Pictures/StempelUji/, width=1600, height=1100, _size=246252, owner_package_name=com.android.shell
```

Setelah **Simpan Hasil**:

```
Row: 0 _display_name=kk_contoh.jpg, relative_path=Pictures/StempelUji/, width=1600, height=1100, _size=246252, owner_package_name=com.android.shell
Row: 1 _display_name=Stempel_20261230_012406.jpg, relative_path=Pictures/StempelDokumen/, width=1600, height=1100, _size=539488, owner_package_name=com.stempeldokumen.app
```

Berkas hasil ditarik dengan `adb pull /sdcard/Pictures/StempelDokumen/Stempel_20261230_012406.jpg` (salinan ada di `evidence/e2e/Stempel_20261230_012406.jpg`) lalu diperiksa dengan Pillow 11.3.0:

| Pemeriksaan | Hasil |
|---|---|
| Format | `JPEG` |
| Dimensi | `1600x1100` — sama dengan sisi terpanjang sumber (≤ 4096 px, tanpa upscale) |
| Mode warna | `RGB` (datar, tanpa alfa) |
| Tag EXIF | **0 tag** — tidak ada GPS, tanggal, model kamera, XMP |
| Kunci `info` JPEG | hanya `jfif*`, `dpi`, `icc_profile` (profil sRGB statis yang ditulis encoder Android; bukan metadata dokumen) |
| Ukuran | 539.488 byte |
| SHA-256 berkas hasil | `c164f9ac5e84160e66b344bc5c20268c6c827c11220e8db27d195202eec0a98b` (sama dengan hasil `scripts\pull-outputs.ps1`) |
| Pola nama file | `Stempel_YYYYMMDD_HHMMSS.jpg` mengikuti jam perangkat saat menyimpan |

## 4. Integritas foto sumber

| Pemeriksaan | Nilai |
|---|---|
| SHA-256 `testdata/samples/kk_contoh.jpg` (repo) | `47e00ef1758f87d695554d685b350e71e11d1ffd0021041c38f27a1d0d9f22a1` |
| SHA-256 `/sdcard/Pictures/StempelUji/kk_contoh.jpg` (sebelum ekspor) | `47e00ef1758f87d695554d685b350e71e11d1ffd0021041c38f27a1d0d9f22a1` |
| SHA-256 `/sdcard/Pictures/StempelUji/kk_contoh.jpg` (sesudah ekspor, sebelum force-stop) | `47e00ef1758f87d695554d685b350e71e11d1ffd0021041c38f27a1d0d9f22a1` |

Foto sumber tidak diubah: ekspor selalu membuat berkas baru di `Pictures/StempelDokumen/`.

## 5. Tidak ada berkas sesi & proses mati = sesi hilang

Sesudah **Buang** (dan sesudah ekspor sebelumnya), isi direktori privat aplikasi diperiksa via `adb shell run-as com.stempeldokumen.app ls -laR files cache databases`:

```
cache
files
```

- `files/` dan `cache/` **kosong** (tidak ada salinan foto, bitmap, atau JSON sesi).
- `databases/` **tidak ada** (aplikasi tidak memakai database).
- Tidak ada `SharedPreferences`/`DataStore` sesi; sesi hanya hidup di memori ViewModel.

Proses dimatikan paksa lalu dijalankan ulang:

```
adb shell am force-stop com.stempeldokumen.app
adb shell am start -W -n com.stempeldokumen.app/.MainActivity
  Status: ok
  LaunchState: COLD
  TotalTime: 904
```

Aplikasi terbuka bersih di Beranda — tidak ada sisa foto, isian, atau lembar sukses (`evidence/e2e/10-setelah-force-stop-bersih.png`).

## 6. Yang tidak dapat diuji lewat Photo Picker sistem (dan di mana diuji)

| Skenario | Alasan | Cakupan pengganti |
|---|---|---|
| Memilih foto rusak (`rusak.jpg`) | Berkas rusak sengaja tidak diindeks MediaStore, sehingga tidak muncul di Photo Picker | `ImagePipelineInstrumentedTest` (decode `SampleAssets.CORRUPT` → error yang ramah), `StampViewModelTest` (error muat/ganti foto), `StampAppUiTest` |
| Error simpan + **Coba Lagi** | MediaStore di emulator tidak dapat dipaksa gagal secara andal tanpa mengubah sistem | `StampViewModelTest`, `StampAppUiTest` (FakeSaver gagal → pesan error → Coba Lagi berhasil) |
| Rotasi/lanskap/font 200% | Diuji di `StampAppUiTest.landscapeWith200PercentFontStillReachesFieldsSaveAndSheet` | T-503 |
| `FLAG_SECURE` | Build debug mematikannya untuk QA | `docs/qa/uji-rilis.md` (build rilis) |

## 7. Kesimpulan T-504

- [x] Sampel sintetis di-push dan muncul di Photo Picker sistem.
- [x] Mode pesawat aktif selama seluruh alur.
- [x] Seluruh alur via Photo Picker sistem berjalan: pilih, isi, ganti foto (batal & ganti), simpan, Buat Lagi, buang perubahan.
- [x] Berkas hasil terverifikasi di MediaStore dan setelah ditarik (dimensi, RGB, tanpa EXIF/GPS, pola nama).
- [x] SHA-256 foto sumber tidak berubah.
- [x] Tidak ada berkas sesi di `files/`, `cache/`, `databases/`; proses mati menghilangkan sesi.
- [x] Bukti berupa tangkapan layar debug, dump UI, keluaran MediaStore, dan hash tercatat di dokumen ini.
- [x] Tidak memakai dokumen pribadi asli.

**Status: LULUS.**
