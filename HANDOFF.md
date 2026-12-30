# HANDOFF.md — Status Terkini & Serah Terima Sesi

> **Untuk agen AI berikutnya:** baca [AGENTS.md](AGENTS.md) dulu (aturan keras, perintah, jebakan), lalu file ini untuk mengetahui posisi pekerjaan terakhir. File ini wajib diperbarui setiap kali sesi berakhir atau berpindah agen.

| Item | Nilai |
|---|---|
| Status keseluruhan | **SELESAI — v1.0 tuntas, tidak ada pekerjaan tertunda** |
| Terakhir diperbarui | 30 Desember 2026 |
| Sesi terakhir | Implementasi penuh v1.0 + rilis + audit + dokumentasi |
| APK rilis | `dist/stempel-dokumen-release.apk` (2.500.324 byte / 2,38 MB) |
| SHA-256 APK | `ab4d2a1158a0c0c59eb706ae087f32c257212597108bd3877d7befe22c24b64d` |
| Tracker | `docs/TASKS.md` — 33/33 `[x]`; `docs/PRD.md` §13 — 7/7 `[x]` |
| Test | 113 unit + 36 instrumented lulus, 0 gagal, 0 skip |

## 0. Status kerja berjalan (WAJIB dibaca lebih dulu)

> Bagian ini diperbarui **setiap kali ada langkah progres** oleh agen yang sedang bekerja — bukan hanya di akhir sesi. Jika sesi terputus karena limit, bagian inilah yang memberi tahu agen berikutnya posisi terakhir.

| Field | Nilai |
|---|---|
| Diperbarui | 30 Desember 2026 — publikasi ulang ke repo GitHub baru selesai |
| Tugas aktif | **Tidak ada** — repo publik `https://github.com/ksl4try/stempel-dokumen` berisi 1 commit bersih (`main` = `1262d59`) + tag `v1.0`; Release `v1.0` (label None) terbit dengan 2 aset terverifikasi |
| Aktivitas terakhir | Pengguna menerbitkan ulang Release `v1.0` (tag `v1.0` → `1262d59`, target `main`, draft=false, prerelease=false); aset `stempel-dokumen-release.apk` (2.500.324 byte) + `stempel-dokumen-release.apk.sha256` (95 byte) diunduh ulang via HTTPS dan SHA-256 cocok dengan build lokal |
| Langkah terverifikasi terakhir | GitHub API: visibility=public, commits=1 (author/committer noreply), releases=1; `git ls-remote origin`: `main` + tag `v1.0` = `1262d59`; SHA-256 APK terunduh = `ab4d2a11…b64d` = checksum rilis = build lokal; audit ulang: 0 email pribadi/kata sandi/token/path username |
| Sedang dikerjakan | — |
| Langkah berikutnya | — (opsional: tambahkan `LICENSE` bila ingin kode bebas dipakai/dimodifikasi; lihat §4) |
| File berubah belum tercatat | — |
| Jebakan baru | `gh` CLI tidak terpasang; credential helper Git for Windows = `manager` (push non-interaktif); PowerShell menganggap output stderr `git push` sebagai error padahal push berhasil — cek `git ls-remote origin` / `git status -sb`; repo kosong di GitHub kadang mengembalikan 404 di REST API beberapa saat setelah dibuat, `git ls-remote` tetap bisa merespons |
| Kondisi emulator | APK rilis di Beranda, mode pesawat aktif, TalkBack off, `Pictures/StempelDokumen` kosong |
| Risiko / blocker | Tidak ada |

**Aturan pengisian:** tulis satu baris ringkas setiap selesai satu langkah bermakna (mis. "T-60x: X selesai, verifikasi Y lulus, lanjut Z") di tabel di atas dan/atau di log singkat di bawah. Sebelum memulai tugas panjang, tulis dulu rencana langkahnya di sini agar titik putus diketahui.

### Log progres terakhir

- `30 Des 2026` — v1.0 selesai penuh: T-601 build rilis, T-602 audit privasi, T-603 uji asap/performa/FLAG_SECURE, T-604 README, T-605 checklist PRD §13 + serah terima `docs/TASKS.md`.
- `30 Des 2026` — membuat `AGENTS.md`, `HANDOFF.md`, memperbarui tautan `README.md`; verifikasi tautan 35/35 valid, unit test 113 lulus, `verifyNoPermissions` OK.
- `30 Des 2026` — menambahkan bagian "Status kerja berjalan" ini + aturan pencatatan progres di `AGENTS.md`.
- `30 Des 2026` — inisialisasi git (`main`), tambah `.gitattributes`, commit awal 177 berkas (kode, dokumen, bukti QA, sampel sintetis); berkas sensitif & artefak build tetap di-ignore; belum ada remote/push.
- `30 Des 2026` — repo GitHub `https://github.com/ksl4try/stempel-dokumen` dibuat pengguna; remote `origin` ditambahkan; `main` di-push dan terverifikasi di remote.
- `30 Des 2026` — audit kesiapan publik: tidak ada kata sandi/keystore/berkas lokal di riwayat; path username lokal dan penyebutan kredensial lokal dihapus dari AGENTS/HANDOFF; email penulis/committer commit diganti `114921179+ksl4try@users.noreply.github.com` (noreply GitHub), riwayat ditulis ulang lalu di-force-push; `git config user.email` repo-lokal diset ke noreply. `git ls-remote origin` = HEAD `4ea35af…`; repo siap dipublikasikan (menunggu pengguna mengubah visibilitas + mengunggah APK ke Releases).
- `30 Des 2026` — pengguna menjadikan repo **Public** dan menerbitkan rilis **`v1.0`** (target `994ee32`; aset `stempel-dokumen-release.apk` 2.500.324 byte, SHA-256 `ab4d2a11…b64d`, + `stempel-dokumen-release.apk.sha256`). Audit ulang pasca-publik via GitHub API: `visibility=public`, `prerelease=false`, `draft=false`, 1 branch (`main`) + 1 tag (`v1.0`), 0 fork/watch. Pemindaian 177 berkas pohon aktif + bukti: **bersih** (tanpa kata sandi/keystore/token/IP/username lokal/gmail). Catatan residual: commit lama hasil rewrite `8d08cdd` dan `b5b9486` masih dapat diakses lewat URL SHA di GitHub (tidak terjangkau dari branch); isinya hanya alamat email pribadi penulis (sudah lama publik di repo GitHub lain) dan path folder lokal di AGENTS/HANDOFF/dokumen, tanpa rahasia. Opsi pembersihan: hapus & buat ulang repo, atau minta GitHub Support purge.
- `30 Des 2026` — pengguna **menghapus repo GitHub lama**; audit ulang pasca-hapus: tidak ada data pribadi/rahasia di 177 berkas (email hanya noreply di HANDOFF; metadata gambar bersih; isi APK bersih; DN sertifikat APK fiktif `CN=Stempel Dokumen Lokal, OU=QA, O=Lokal, L=Contoh, ST=Contoh, C=ID`). Sanitasi sisa path lokal mesin pengembang di AGENTS/HANDOFF/PRD/TASKS. Riwayat lokal di-squash menjadi 1 commit bersih + tag `v1.0`; reflog dihapus dan objek lama di-prune. Menunggu repo GitHub baru untuk push ulang.
- `30 Des 2026` — pengguna membuat ulang repo `https://github.com/ksl4try/stempel-dokumen`; `main` (1 commit bersih) + tag `v1.0` di-push dan terverifikasi di remote (`git ls-remote origin`). Tidak ada riwayat lama yang terbawa. Menunggu pengguna menerbitkan Release `v1.0` + mengunggah 2 aset.
- `30 Des 2026` — pengguna menerbitkan ulang **Release `v1.0`** (judul `Stempel Dokumen v1.0`, label None, target `main`, publik 02:36:34Z) dengan aset `stempel-dokumen-release.apk` (2.500.324 byte) + `stempel-dokumen-release.apk.sha256` (95 byte). Verifikasi: unduhan HTTPS aset cocok byte-per-byte (SHA-256 `ab4d2a11…b64d`), API repo `visibility=public`, `commits=1`, `releases=1`. Publikasi ulang selesai.

## 1. Yang sudah selesai (jangan diulang)

| Area | Status | Bukti |
|---|---|---|
| Fase 0–1: scaffold Gradle, manifest privasi, guard izin, resource, lingkungan uji | selesai | `docs/TASKS.md`, `docs/qa/evidence/privacy/` |
| Fase 2: domain, layout, renderer dua lapis + pita, sampel sintetis, kalibrasi | selesai | `docs/qa/kalibrasi-stempel.md`, `docs/qa/evidence/kalibrasi/` |
| Fase 3: pipeline gambar, encoder JPEG + fallback memori, MediaStore saver, preview controller | selesai | unit + instrumented test |
| Fase 4: ViewModel, Home, Photo Picker, Editor, alur simpan + sheet, back handling, hardening & aksesibilitas | selesai | `docs/qa/uji-rilis.md` §6, `docs/qa/e2e.md` |
| Fase 5: unit suite (113), instrumented (36), UI Compose (16), E2E mode pesawat, QA visual final | selesai | `docs/qa/e2e.md`, `docs/qa/evidence/e2e/` |
| Fase 6: build rilis R8 + signing, audit privasi, uji asap & performa rilis, README, serah terima | selesai | `docs/qa/audit-privasi.md`, `docs/qa/uji-rilis.md`, `README.md` |

Rincian per task ada di `docs/TASKS.md` (termasuk bagian **Serah Terima (T-605)**).

## 2. Kondisi lingkungan saat sesi berakhir

- **Emulator** `Medium_Phone_API_36.1` (`emulator-5554`) menyala, menampilkan **Beranda** APK **rilis** (`com.stempeldokumen.app` v1.0 terpasang). Build debug & test **tidak** terpasang.
- **Mode pesawat AKTIF** (`airplane_mode_on=1`); skala animasi 0; TalkBack nonaktif; keyboard IME normal.
- Perangkat: `/sdcard/Pictures/StempelUji/ktp_contoh.jpg` (sampel), `/sdcard/Pictures/StempelDokumen/` kosong (berkas hasil uji rilis sudah ditarik ke `docs/qa/evidence/release/Stempel_20261230_083131.jpg` lalu dihapus dari perangkat).
- **Tidak ada HP fisik** terhubung via USB debugging.
- Repo **adalah git repository** (`main`; commit awal 30 Des 2026) dengan remote `origin` = `https://github.com/ksl4try/stempel-dokumen.git`. `local.properties` dan `keystore.properties` ada di root (di-ignore). Keystore: berkas `.jks` di luar repo (mis. `..\stempel-keystore\stempel-release.jks`). APK `dist/` tidak ikut ke GitHub (di-ignore); unggah manual ke GitHub Releases bila perlu.
- `artifacts/` dan `dist/` ada di disk tapi **di-ignore**; jika hilang, build ulang via `scripts/package.ps1 -Build release` (SHA-256 akan berubah kecuali build deterministik — perbarui dokumen bila rebuild).
- Catatan hasil test di `artifacts/test-results/instrumented/` adalah run T-503 (36 test) dan **tidak** tertimpa oleh run harness terpisah. `app/build/outputs/androidTest-results/connected/` saat ini hanya berisi run harness terakhir (`QaPerformanceHarnessTest`, 1 test) — jangan salah membaca sebagai suite gerbang.

## 3. Cara verifikasi ulang dari nol (bila perlu)

```powershell
Set-Location '<folder-repo>'
$env:JAVA_HOME='C:\path\ke\jdk-21'
$env:ANDROID_HOME='C:\path\ke\Android\Sdk'

# 1. Unit test + guard izin
.\gradlew.bat :app:testDebugUnitTest :app:verifyNoPermissions --console=plain
#    harapkan: 113 test, 0 gagal, 0 skip; verifyNoPermissions: OK

# 2. Instrumented test (copot APK rilis dulu karena signature berbeda)
. .\scripts\common.ps1
#    adb uninstall com.stempeldokumen.app  (bila rilis terpasang)
.\gradlew.bat :app:connectedDebugAndroidTest --console=plain
#    harapkan: 36 test, 0 gagal, 0 skip

# 3. Build & verifikasi rilis
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\package.ps1 -Build release
#    harapkan: BUILD SUCCESSFUL, ukuran ~2,38 MB, apksigner v2 valid, 0 izin
```

Hasil yang diharapkan bila semuanya utuh: lihat tabel di `docs/TASKS.md` bagian **Serah Terima (T-605)** dan `docs/qa/uji-rilis.md` §7.

## 4. Pekerjaan berikutnya

**Tidak ada tugas yang tertunda untuk v1.0.** Jangan memulai fitur baru tanpa instruksi eksplisit pengguna.

Opsi lanjutan (hanya jika diminta pengguna):

1. **Uji di HP fisik** — hubungkan perangkat via USB debugging, `adb uninstall com.stempeldokumen.app` bila perlu, lalu `scripts/package.ps1 -Build release -Install -Launch`; ulangi alur utama, `FLAG_SECURE`, dan catat hasil di `docs/qa/uji-rilis.md` (ganti catatan "tidak ada perangkat fisik").
2. **Inisialisasi git** — `git init` + commit awal (pastikan `keystore.properties`, `local.properties`, `*.jks`, `dist/`, `artifacts/` tetap ter-ignore) agar progres antar-agen bisa dilacak lewat commit.
3. **Backlog v2** — lihat `docs/PRD.md` §15 (mis. QR/tanda tangan digital, riwayat); wajib memperbarui PRD/FITUR/TASKS lebih dulu dan menjaga aturan privasi.

## 5. Batasan & risiko yang diketahui

- Pengujian hanya di emulator AVD API 36.1; belum ada pengujian perangkat fisik.
- `FLAG_SECURE` nonaktif di build debug (untuk screenshot QA); rilis non-debuggable sehingga `run-as` tidak tersedia di rilis.
- Stempel adalah penanda visual, bukan solusi anti-inpainting; jangan pernah mengklaim "kebal edit".
- Tanggal mengikuti jam perangkat; Photo Picker sistem dapat menjangkau sumber cloud atas nama proses sistem (aplikasi tetap 0 izin).
- Tidak ada CI; semua gate dijalankan lokal.

## 6. Template pembaruan saat sesi terputus / berpindah agen

Sebelum sesi berakhir (atau segera saat memulai pekerjaan baru), perbarui bagian berikut di file ini:

```markdown
## Status kerja berjalan (per <tanggal/jam>)

- Tugas aktif   : <ID tugas / deskripsi> — status: <belum / setengah jalan / selesai>
- File berubah  : <daftar file yang belum tercatat di TASKS.md/evidence>
- Langkah sudah : <ringkas apa yang sudah dikerjakan & diverifikasi>
- Langkah belum : <langkah berikutnya, berurutan>
- Perintah verifikasi : <perintah spesifik yang harus dijalankan berikutnya>
- Jebakan baru  : <hal yang ditemukan dan belum tercatat di AGENTS.md §7>
- Kondisi emulator : <APK terpasang, mode pesawat, layar terakhir, berkas di perangkat>
```

Setelah memperbarui, centang task terkait di `docs/TASKS.md`, salin bukti ke `docs/qa/evidence/`, dan perbarui angka/SHA-256 di `README.md` serta dokumen QA bila build rilis berubah.
