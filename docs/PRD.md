# PRD — Stempel Dokumen

> **Ringkasan:** Aplikasi Android offline untuk membubuhkan stempel tujuan pada foto KTP dan dokumen penting sebelum dikirim. Pengguna memilih foto, mengisi *untuk keperluan* dan *dikirim kepada*, tanggal terisi otomatis, lalu menyimpan salinan berstempel ke galeri. Seluruh proses terjadi di HP; build rilis tidak memiliki izin internet. Versi ini hanya mencakup **hardening visual (Poin 1)** — tanpa QR, tanda tangan digital, atau verifikasi keaslian.

| Atribut | Nilai |
|---|---|
| Nama produk | Stempel Dokumen (nama kerja) |
| Versi dokumen | 1.0 |
| Tanggal | 30 Desember 2026 |
| Status | Final untuk implementasi v1.0 |
| Platform | Android native — Kotlin + Jetpack Compose |
| Minimum OS | Android 10 (API 29) |
| Compile / Target SDK | 36 |
| Bahasa | Indonesia |
| Lokasi proyek target | folder repo ini |
| Dokumen terkait | [FITUR.md](./FITUR.md) · [TASKS.md](./TASKS.md) |

---

## 1. Ringkasan Produk

Stempel Dokumen adalah utilitas Android yang membantu pengguna menandai fotokopi KTP, KK, NPWP, dan dokumen penting lain sebelum dibagikan. Stempel memuat **keperluan**, **penerima**, dan **tanggal hari ini**; ditulis miring, diulang memenuhi seluruh foto dengan dua lapis pola saling silang, diberi pita bingkai di keempat tepi, dan dibakar langsung ke piksel gambar.

Aplikasi ditujukan bagi pengguna yang peduli privasi: tidak ada unggahan, akun, analytics, iklan, atau riwayat. Aplikasi harus berfungsi penuh dalam mode pesawat.

> **Batasan yang diakui:** stempel ini dirancang *sulit dihapus tanpa merusak dokumen*, bukan *kebal edit*. Tidak ada teks di aplikasi yang menjanjikan stempel mustahil diedit.

---

## 2. Latar Belakang & Masalah

1. **Penyalahgunaan fotokopi identitas.** KTP dan dokumen penting sering diminta pihak lain tanpa penanda tujuan, sehingga sulit ditelusuri bila disalahgunakan.
2. **Risiko aplikasi stempel online.** Aplikasi berbasis web atau cloud mengharuskan foto sensitif diunggah ke server pihak ketiga. Ini bertentangan dengan tujuan melindungi data.
3. **Kebutuhan praktis.** Pengguna butuh proses cepat: pilih foto, isi dua kolom, simpan. Tidak perlu akun, tutorial panjang, atau koneksi internet.
4. **Stempel pasaran mudah dihapus.** Stempel tunggal yang tipis dan hanya di tengah foto mudah di-crop atau ditimpa. Diperlukan pola berlapis yang menutupi seluruh bidang tanpa membuat isi dokumen tidak terbaca.

---

## 3. Tujuan & Non-Tujuan

### 3.1 Tujuan

| ID | Tujuan | Indikator keberhasilan |
|---|---|---|
| G-01 | Membuat dan menyimpan foto berstempel dengan cepat | Selesai dalam 3 aksi utama: pilih foto → isi 2 kolom → simpan |
| G-02 | Menjamin privasi pemrosesan | Build rilis 0 izin; berjalan penuh dalam mode pesawat; tidak ada data sesi tersimpan |
| G-03 | Menghasilkan stempel yang jelas dan sulit dihapus bersih | Dua lapis saling silang + pita bingkai memenuhi bidang; seluruh field uji pada dokumen sintetis tetap terbaca |
| G-04 | Menjaga keutuhan dokumen asli | Foto sumber tidak berubah; output berupa JPEG datar tanpa EXIF/GPS |
| G-05 | Menghindari klaim berlebihan | Tidak ada klaim "kebal edit"; keterbatasan dijelaskan di UI dan README |

### 3.2 Non-Tujuan (v1.0)

- Menjamin foto kebal edit, mencegah screenshot oleh penerima, atau menerapkan DRM.
- QR code, tanda tangan digital, verifikasi keaslian, atau server pencatatan.
- Tombol bagikan langsung (*share sheet*); v1.0 hanya menyimpan ke galeri.
- Cloud, akun, sinkronisasi, riwayat, batch, PDF, crop/rotate manual, editor foto.
- Aplikasi iOS, web, atau desktop.
- Meniru desain instansi resmi, bank, atau pemerintah.
- Analytics, pelacakan penggunaan, atau crash reporting pihak ketiga.

---

## 4. Pengguna & Skenario

**Persona utama — Rina (28), pekerja kantoran.** Sesekali diminta menyerahkan fotokopi KTP atau KK untuk pembukaan rekening, sewa kontrakan, atau pendaftaran. Ia ingin melindungi fotonya tetapi tidak mau repot dan tidak percaya situs stempel gratis.

**Job stories:**

- Saat diminta KTP oleh bank, saya ingin menstempel tujuan agar fotokopi saya tidak dipakai untuk hal lain.
- Saat mengirim KK ke pemilik kontrakan, saya ingin prosesnya selesai dalam satu menit tanpa membuat akun.
- Saat koneksi buruk atau sedang hemat kuota, saya ingin aplikasi tetap berfungsi penuh.

**Skenario utama:** Rina membuka aplikasi → memilih foto KTP dari galeri → mengetik "Persyaratan pembukaan rekening" dan "PT Bank Contoh" → tanggal `30 Desember 2026` terisi otomatis → melihat pratinjau → menekan **Simpan Hasil** → foto tersimpan di `Pictures/StempelDokumen` → mengirim sendiri lewat aplikasi chat dari galeri.

---

## 5. Prinsip Produk

1. **Privasi tanpa kompromi.** Tidak ada izin internet, tidak ada jaringan, tidak ada penyimpanan sesi.
2. **Offline total.** Semua fitur berfungsi tanpa koneksi; dependensi hanya diunduh saat build, bukan saat aplikasi dipakai.
3. **Sederhana.** Satu alur linear, dua kolom, satu tombol simpan. Tanpa pengaturan yang membingungkan.
4. **WYSIWYG.** Pratinjau memakai mesin render yang sama dengan hasil ekspor.
5. **Jujur.** Aplikasi menyebut bahwa stempel mempersulit penyalahgunaan, bukan mencegahnya secara mutlak.
6. **Deterministik & dapat diuji.** Pola, posisi, dan tanggal tidak bergantung pada waktu acak saat render; hasil dapat direproduksi.

---

## 6. Ruang Lingkup v1.0

Semua fitur berprioritas **Wajib** untuk rilis 1.0. Spesifikasi rinci tiap fitur ada di [FITUR.md](./FITUR.md).

| ID | Fitur | Deskripsi singkat |
|---|---|---|
| F-01 | Layar utama & informasi privasi | Nilai jual offline, langkah singkat, tombol **Pilih Foto** |
| F-02 | Pemilihan & penggantian foto | Android Photo Picker `ImageOnly`, tombol **Ganti Foto**, tanpa izin galeri |
| F-03 | Formulir dua kolom | **Untuk keperluan** dan **Dikirim kepada**, wajib, maks. 60 karakter, charset terbatas |
| F-04 | Tanggal otomatis | Tanggal lokal hari ini, format Indonesia, read-only, dihitung ulang saat simpan |
| F-05 | Pratinjau langsung | Pratinjau WYSIWYG dengan debounce, sebelum valid menampilkan petunjuk |
| F-06 | Mesin stempel hardened | Dua lapis saling silang, pita bingkai, jitter deterministik, menyatu di piksel |
| F-07 | Simpan ke galeri | JPEG ke `Pictures/StempelDokumen` via MediaStore, tanpa izin penyimpanan |
| F-08 | Sukses, reset, dan error | Lembar sukses dengan **Buat Lagi** / **Selesai**, error jelas, tombol anti-dobel |
| F-09 | Proteksi privasi runtime | 0 izin, tanpa backup, tanpa log sensitif, `FLAG_SECURE` di rilis |
| F-10 | Aksesibilitas & responsif | Target sentuh 48dp, TalkBack, kontras, font 200%, potret/lanskap, terang/gelap |
| F-11 | Penanganan gambar khusus | Orientasi EXIF, transparansi jadi putih, batas resolusi, error format/ukuran |
| F-12 | Konfirmasi buang perubahan | Dialog saat kembali dari editor bila ada foto/isian |

**Ditunda ke versi berikutnya (tidak dikerjakan di v1.0):** tombol bagikan, multi-foto, PDF, kustom tanggal, QR/tanda tangan digital, verifikasi keaslian, versi iOS.

---

## 7. Alur Pengguna

### 7.1 Alur utama

1. **Beranda** → pengguna menekan **Pilih Foto**.
2. **Photo Picker sistem** → pengguna memilih satu foto. Bila batal, tetap di beranda.
3. **Editor** → foto tampil; pratinjau menampilkan petunjuk sampai kedua kolom valid.
4. Pengguna mengisi **Untuk keperluan** dan **Dikirim kepada**. Tanggal otomatis tampil. Pratinjau diperbarui.
5. Pengguna menekan **Simpan Hasil** → status `Menyimpan…`; tombol terkunci.
6. **Lembar sukses** → menampilkan lokasi & nama file. **Buat Lagi** membuka pemilih foto; **Selesai** kembali ke beranda. Sesi dihapus.

### 7.2 Alur alternatif & state

| Situasi | Perilaku |
|---|---|
| Batal memilih foto dari beranda | Tetap di beranda; tidak ada perubahan state |
| **Ganti Foto**, lalu batal | Foto dan isian lama dipertahankan |
| **Ganti Foto**, foto baru gagal dibaca | Pesan error; foto dan isian lama tetap dipakai |
| Salah satu kolom kosong/spasi saja | **Simpan Hasil** nonaktif; pratinjau menampilkan petunjuk |
| Simpan gagal (penyimpanan penuh, error tak terduga) | Pesan error + **Coba Lagi**; isian & foto tetap; entri MediaStore setengah jadi dihapus |
| Kembali dari editor saat ada foto/isian | Dialog **Buang perubahan?** → **Buang** (ke beranda) atau **Tetap di Sini** |
| Kembali saat `Menyimpan…` | Diabaikan; proses simpan tidak diinterupsi |
| Tanggal berganti saat aplikasi terbuka | Tanggal dihitung ulang saat `ON_RESUME` dan tepat sebelum ekspor |
| Proses aplikasi dimatikan OS | Sesi hilang tanpa draft; pengguna memilih foto ulang |

---

## 8. Kebutuhan Fungsional

| ID | Kebutuhan | Fitur |
|---|---|---|
| FR-01 | Aplikasi menampilkan beranda berisi penjelasan privasi, tiga langkah singkat, catatan keterbatasan stempel, dan tombol **Pilih Foto** | F-01 |
| FR-02 | Pengguna dapat memilih satu foto dari Photo Picker tanpa izin penyimpanan, dan mengganti foto tanpa kehilangan isian bila pemilihan baru dibatalkan/gagal | F-02, F-11 |
| FR-03 | Pengguna dapat mengisi dua kolom wajib; input dibatasi 60 karakter dan charset yang didukung font; spasi berlebih dirapikan saat dirender | F-03 |
| FR-04 | Tanggal stempel terisi otomatis dari tanggal lokal perangkat dalam format `d MMMM yyyy` berbahasa Indonesia, tidak dapat diedit manual, dan dihitung ulang saat ekspor | F-04 |
| FR-05 | Pratinjau menampilkan stempel yang sama dengan hasil ekspor setelah kedua kolom valid, diperbarui otomatis saat mengetik | F-05 |
| FR-06 | Stempel terdiri atas dua lapis teks saling silang, pita bingkai di empat tepi, jitter deterministik, semi-transparan, dibakar ke piksel, dan memenuhi seluruh foto | F-06 |
| FR-07 | **Simpan Hasil** menulis satu file JPEG baru ke `Pictures/StempelDokumen` melalui MediaStore, tidak menimpa file, dan tidak mengubah foto sumber | F-07, F-11 |
| FR-08 | Setelah sukses, tampil lokasi & nama file; **Buat Lagi** membuka pemilih foto; **Selesai** kembali ke beranda; error dapat dicoba ulang tanpa kehilangan isian | F-08 |
| FR-09 | Aplikasi tidak meminta izin apa pun, tidak memiliki akses jaringan, tidak menyimpan sesi ke disk, dan tidak menulis data sensitif ke log | F-09 |
| FR-10 | Seluruh layar dapat digunakan dengan TalkBack, target sentuh ≥48dp, kontras teks ≥4.5:1, skala font 200%, serta orientasi potret dan lanskap | F-10 |
| FR-11 | Gambar dengan EXIF miring, transparansi, atau resolusi besar diproses dengan benar; output tegak, latar transparan menjadi putih, sisi terpanjang ≤4096 px, tanpa EXIF/GPS | F-11 |
| FR-12 | Menekan kembali dari editor saat ada foto/isian memunculkan dialog konfirmasi; saat menyimpan, aksi kembali diabaikan | F-12 |

---

## 9. Kebutuhan Non-Fungsional

| ID | Kategori | Ketentuan | Cara verifikasi |
|---|---|---|---|
| NFR-01 | Offline mutlak | Manifest rilis tidak mendeklarasikan izin apa pun (termasuk `INTERNET`); tidak ada pustaka/API jaringan | Gradle guard + `aapt2 dump permissions` + uji mode pesawat |
| NFR-02 | Minimisasi data | Sesi hanya di memori; tidak ada database, SharedPreferences/DataStore, cache foto, atau riwayat; proses mati = sesi hilang | Audit kode + inspeksi `files/`, `cache/`, `databases/` setelah E2E |
| NFR-03 | Metadata & backup | Output tanpa EXIF/GPS; foto sumber tidak berubah; `allowBackup=false` dan aturan backup mengecualikan semua data | Uji hash sumber + parser EXIF + audit manifest |
| NFR-04 | Permukaan aman | `FLAG_SECURE` aktif di build rilis (mencegah screenshot & cuplikan recent apps); tanpa log data sensitif | Uji rilis di emulator + pencarian kode log |
| NFR-05 | Performa | Target pada emulator referensi API 36.1: cold start ≤2,5 dtk; pratinjau ≤300 ms setelah debounce 150 ms (foto 12 MP); ekspor+simpan ≤5 dtk; APK rilis ≤15 MB | Pengukuran build rilis |
| NFR-06 | Keandalan memori | Foto besar di-downsample sesuai batas; fallback sekali ke 3072 px bila 4096 px gagal dialokasikan; tidak crash pada matriks uji | Uji gambar besar + log |
| NFR-07 | Kompatibilitas | Android 10+ (API 29+), compile/target 36; potret & lanskap; tema terang/gelap mengikuti sistem | Uji emulator API 36.1 + tinjauan konfigurasi |
| NFR-08 | Aksesibilitas | Target sentuh ≥48dp; kontras teks ≥4.5:1; label TalkBack; error diumumkan; skala font 200% pada formulir tanpa kehilangan akses tombol | Uji Compose + TalkBack manual |
| NFR-09 | Maintainability | Logika domain/geometri terpisah dari UI dan dapat diuji; teks UI di `strings.xml`; tanpa dependensi jaringan/pihak ketiga yang tidak perlu | Tinjauan kode + test suite |
| NFR-10 | Rilis | APK rilis ditandatangani kunci lokal, R8 aktif, dapat dipasang di Android 10+ | `apksigner verify` + instalasi emulator |

---

## 10. Spesifikasi Stempel (Ringkas)

Contoh isi satu blok stempel:

```text
HANYA UNTUK: Persyaratan pembukaan rekening
KEPADA: PT Bank Contoh
30 Desember 2026
```

- **Hardening visual (Poin 1) saja:** dua lapis teks saling silang (−30° dan +30°), masing-masing memenuhi seluruh bidang dengan tile bertingkat dan jitter deterministik; lapis kedua lebih tipis.
- **Pita bingkai** di keempat tepi berisi teks stempel yang diulang searah jarum jam; crop untuk membuang bingkai ikut memotong isi dokumen.
- **Semi-transparan dua warna:** isi putih + garis tepi gelap, supaya terbaca di latar terang maupun gelap tanpa menutupi teks dokumen.
- **Dibakar ke piksel:** bukan layer terpisah, bukan metadata; file output adalah JPEG datar.
- **Tidak ada jaminan kebal edit.** Hardening menaikkan usaha yang diperlukan untuk menghapus stempel bersih; editor mahir/AI inpainting tetap mungkin.
- Parameter awal, rentang kalibrasi, dan kriteria keterbacaan diatur di [FITUR.md](./FITUR.md) §4.

---

## 11. Arsitektur & Aliran Data

```text
Photo Picker ──► URI read-only ──► ImagePipeline ──► WatermarkRenderer ──► JPEG ──► MediaStore
 (sistem)         (tanpa salinan)    (memori)          (Canvas Android)     (92)    Pictures/StempelDokumen
                                                             ▲
                         StampFields + tanggal ──────────────┘
                         (ViewModel, hanya di memori)
```

- **Satu modul `:app`**, paket `com.stempeldokumen.app`, dipisah menjadi `ui/`, `domain/`, `imaging/`, `storage/`.
- **UI:** Jetpack Compose + Material 3; `StampViewModel` memegang state sesi di memori (tanpa `SavedStateHandle` untuk data sensitif).
- **Mesin stempel:** Kotlin + `android.graphics` (Canvas, Paint, Bitmap), bundel font Roboto Bold; tidak memakai Compose untuk rendering akhir.
- **Pipeline gambar:** `ImageDecoder` (orientasi EXIF, sampling), komposit latar putih, encode JPEG, lepas bitmap setelah dipakai.
- **Penyimpanan:** `StampSaver` berbasis MediaStore; antarmuka dapat diganti fake untuk UI test.
- **Tanpa modul jaringan:** tidak ada OkHttp/Ktor/Retrofit/WebView/Firebase/analytics di dependensi.

---

## 12. Asumsi, Ketergantungan, Risiko

**Asumsi:** pengguna memiliki foto lokal yang dapat diakses Photo Picker; tanggal perangkat dianggap benar; APK dipasang manual (*sideload*) untuk penggunaan pribadi.

**Ketergantungan build:** Android SDK 36 + build-tools, JDK 21 dari Android Studio, AVD `Medium_Phone_API_36.1`, font Roboto Bold (Apache 2.0). Dependensi Gradle diunduh saat build; aplikasi tidak membutuhkan internet saat berjalan.

| Risiko | Dampak | Mitigasi | Status |
|---|---|---|---|
| Stempel dihapus dengan editor/AI | Penyalahgunaan tetap mungkin | Hardening dua lapis + bingkai; kalibrasi keterbacaan; komunikasi jujur di UI/README | Risiko residual diterima |
| Photo Picker menampilkan media dari penyedia cloud (mis. Google Photos) | Foto yang hanya ada di cloud diambil oleh sistem | Aplikasi tetap tidak mengunggah apa pun; jelaskan di README agar pengguna memilih file lokal untuk kepastian penuh | Diterima & didokumentasikan |
| Foto sangat besar / memori terbatas | Gagal decode/ekspor | Batas 4096 px, pratinjau 1600 px, fallback 3072 px, pesan error ramah | Ditangani |
| Kompresi chat berulang | Teks stempel/dokumen kabur | JPEG 92, batas 4096 px, uji keterbacaan setelah resize 1280 px + JPEG 70% | Diuji |
| Penyimpanan penuh / MediaStore OEM berbeda | Gagal simpan / file yatim | `IS_PENDING` + hapus entri saat gagal + pesan error; uji emulator; perangkat fisik bila tersedia | Diuji terbatas |
| Tanggal perangkat salah | Tanggal stempel keliru | Tidak ada server; tanggal read-only; pengguna harus memastikan tanggal HP benar | Diterima |
| Hanya diuji di emulator | Bug spesifik perangkat lolos | Uji AVD API 36.1; uji perangkat fisik bila pengguna menghubungkan HP | Terbuka (opsional) |

---

## 13. Metrik Keberhasilan & Kriteria Rilis

Tidak ada telemetry; metrik diukur lewat QA dan artefak build.

| Metrik | Target |
|---|---|
| Izin pada APK rilis | 0 izin, tidak ada `INTERNET` |
| E2E mode pesawat | 100% alur utama lulus di AVD API 36.1 |
| Matriks keterbacaan dokumen sintetis | Semua field kunci terbaca pada pratinjau/ekspor 100% dan setelah kompresi simulasi |
| Cakupan pola | Kedua lapis + pita bingkai ada di 4 kuadran, 4 tepi, dan 4 sudut |
| Integritas foto sumber | SHA-256 sumber identik sebelum/sesudah |
| Kebocoran metadata | Output tanpa EXIF/GPS |
| Sesi tersimpan di disk | 0 file berisi isian/foto sesi |
| Test suite | Semua unit, instrumented, dan UI test lulus; tidak ada yang di-skip |
| Stabilitas | 0 crash pada seluruh skenario uji |

**Kriteria rilis (centang saat verifikasi):**

- [x] Seluruh FR dan kriteria penerimaan di FITUR.md lulus.
- [x] E2E mode pesawat lulus; APK rilis 0 izin dan tidak ada `INTERNET`.
- [x] Kalibrasi stempel disetujui; pratinjau = ekspor; hardening terverifikasi.
- [x] Foto sumber utuh; output tanpa EXIF; sesi tidak tersimpan di disk.
- [x] `FLAG_SECURE`, `allowBackup=false`, dan larangan log sensitif terverifikasi di rilis.
- [x] `app-release.apk` bertanda tangan, terpasang, dan lulus uji asap.
- [x] README, audit privasi, dan catatan kalibrasi tersedia.

---

## 14. Keputusan yang Ditetapkan & Pertanyaan Terbuka

| ID | Keputusan |
|---|---|
| D-01 | Hardening visual Poin 1 dipakai; Poin 2 (tanda tangan digital/verifikasi) tidak dikerjakan |
| D-02 | Native Kotlin + Jetpack Compose; minimum Android 10 (API 29); target 36 |
| D-03 | Nama kerja **Stempel Dokumen**; paket `com.stempeldokumen.app` |
| D-04 | Dua kolom wajib, maks. 60 karakter, charset terbatas, tanpa emoji |
| D-05 | Tanggal otomatis read-only format Indonesia, dihitung ulang saat ekspor |
| D-06 | v1.0 hanya simpan ke galeri; tanpa tombol bagikan |
| D-07 | Tanpa riwayat/draft; sesi hanya di memori |
| D-08 | Copy aplikasi tidak boleh menjanjikan "kebal edit" |

**Pertanyaan terbuka:** tidak ada yang memblokir implementasi. Satu item opsional: pengujian pada HP fisik bila pengguna menghubungkannya via USB debugging.

---

## 15. Rencana Masa Depan (Di Luar v1.0)

Belum dikomitmenkan; hanya kemungkinan arah pengembangan: tombol bagikan setelah simpan, stempel batch, output PDF, tanggal manual, QR/tanda tangan digital dengan mode "Periksa Stempel", dan dukungan iOS. Setiap penambahan harus melalui PRD terpisah dan tidak boleh melanggar prinsip offline/privacy.
