# Spesifikasi Fitur — Stempel Dokumen

> Dokumen ini menjabarkan perilaku, aturan, teks UI, dan kriteria penerimaan setiap fitur v1.0. Kebutuhan tingkat produk ada di [PRD.md](./PRD.md); urutan pengerjaan ada di [TASKS.md](./TASKS.md).

| Atribut | Nilai |
|---|---|
| Versi | 1.0 |
| Tanggal | 30 Desember 2026 |
| Status | Final untuk implementasi v1.0 |
| Platform | Android native, Kotlin + Jetpack Compose, minSdk 29, target 36 |
| Cakupan | Hardening visual Poin 1 saja; tanpa QR/tanda tangan digital/verifikasi |

---

## 1. Peta Fitur

| ID | Fitur | Requirement | Ringkasan kriteria penerimaan |
|---|---|---|---|
| F-01 | Layar utama & informasi privasi | FR-01 | Badge privasi, 3 langkah, catatan keterbatasan, CTA **Pilih Foto** |
| F-02 | Pemilihan & penggantian foto | FR-02 | Photo Picker `ImageOnly`; batal = state tetap; **Ganti Foto** mempertahankan isian |
| F-03 | Formulir dua kolom | FR-03 | Wajib, maks. 60 karakter, charset terbatas, counter, error & tombol simpan nonaktif bila belum valid |
| F-04 | Tanggal otomatis | FR-04 | Format `d MMMM yyyy` Indonesia, read-only, dihitung ulang saat `ON_RESUME` dan ekspor |
| F-05 | Pratinjau langsung | FR-05 | Petunjuk sebelum valid; setelah valid, pratinjau WYSIWYG dengan debounce 150 ms |
| F-06 | Mesin stempel hardened | FR-06 | Dua lapis saling silang, pita bingkai 4 sisi, jitter deterministik, menyatu di piksel |
| F-07 | Simpan ke galeri | FR-07 | JPEG 92 ke `Pictures/StempelDokumen` via MediaStore; nama unik; tanpa izin |
| F-08 | Sukses, reset, dan error | FR-08 | Lembar sukses non-dismissible, **Buat Lagi** / **Selesai**, error + **Coba Lagi**, anti-dobel |
| F-09 | Proteksi privasi runtime | FR-09 | 0 izin, tanpa jaringan, tanpa persistensi sesi, tanpa log sensitif, `FLAG_SECURE` rilis |
| F-10 | Aksesibilitas & responsif | FR-10 | 48dp, TalkBack, kontras, font 200%, potret/lanskap, terang/gelap |
| F-11 | Penanganan gambar khusus | FR-11 | EXIF, transparansi → putih, batas resolusi, fallback 3072 px, error format |
| F-12 | Konfirmasi buang perubahan | FR-12 | Dialog saat back dari editor bila ada foto/isian; back saat menyimpan diabaikan |

Semua fitur berprioritas **Wajib (P0)** untuk v1.0.

---

## 2. State, Navigasi, dan Aturan Global

### 2.1 Layar & state

```text
Home ──(Pilih Foto)──► [sistem: Photo Picker] ──(foto dipilih)──► Editor
  ▲                                                                  │
  │                                                       (Simpan sukses)
  │                                                                  ▼
  └────────────(Selesai)──────────── Sukses ◄──(Buat Lagi)──► [Photo Picker]
```

- **Home:** tanpa state sesi. Kembali dari Home keluar dari aplikasi.
- **Editor:** memegang foto sumber, bitmap pratinjau, `purpose`, `recipient`, `date`, status `decodingPreview`, `saving`, `error`.
- **Sukses:** modal bottom sheet yang tidak dapat ditutup dengan tap di luar, tombol back, atau swipe. Hanya **Buat Lagi** atau **Selesai**.
- **Buat Lagi:** bersihkan sesi lalu langsung buka Photo Picker; bila picker dibatalkan, pengguna berada di Home.
- **Selesai:** bersihkan sesi lalu kembali ke Home.
- Tidak ada layar riwayat, pengaturan, atau onboarding bertingkat.

### 2.2 Aturan global

1. **Bahasa Indonesia** untuk semua teks UI; seluruh teks berada di `res/values/strings.xml`.
2. **Tanpa data persisten:** isian, foto, pratinjau, dan tanggal tidak pernah ditulis ke database, SharedPreferences/DataStore, cache, atau file sementara. `ViewModel` tidak memakai `SavedStateHandle` untuk data sesi. Rotasi layar mempertahankan state; proses mati menghapus state.
3. **Tanpa jaringan:** tidak ada dependensi atau pemanggilan jaringan. Semua waktu tunggu adalah proses lokal.
4. **Satu foto per sesi.** Tidak ada antrean atau batch.
5. **Semua ukuran stempel dinormalisasi terhadap dimensi gambar**, sehingga pratinjau dan ekspor identik secara proporsional.

---

## 3. Detail Fitur

### F-01 — Layar Utama & Informasi Privasi

**Tujuan:** memberi kepercayaan dan satu jalan masuk yang jelas.

**Perilaku:**
1. App bar menampilkan nama **Stempel Dokumen** tanpa menu pengaturan/overflow di v1.0.
2. Hero singkat: judul "Stempel foto dokumen sebelum dikirim." dan subjudul untuk KTP, KK, NPWP, dan dokumen penting lain.
3. Badge privasi: **"100% offline · Tanpa izin internet"**, disertai satu kalimat "Semua diproses di HP ini. Foto tidak pernah dikirim ke mana pun."
4. Tiga langkah ringkas: (1) Pilih foto, (2) Isi keperluan & penerima, (3) Simpan hasil.
5. Catatan keterbatasan: **"Stempel dirancang sulit dihapus tanpa merusak dokumen."** Tidak boleh ada kata "kebal edit" atau janji sejenis.
6. Tombol utama lebar penuh: **Pilih Foto**.
7. Latar dan aksen netral (hijau-teal tenang); tidak meniru identitas instansi resmi.

**Kriteria penerimaan:**
- [ ] Semua elemen di atas tampil di potret dan lanskap tanpa terpotong; tombol tetap dapat dijangkau (scroll bila perlu).
- [ ] Tidak ada teks yang menjanjikan stempel kebal edit.
- [ ] Menekan **Pilih Foto** membuka Photo Picker; kembali tanpa memilih tetap di Home.

---

### F-02 — Pemilihan & Penggantian Foto

**Tujuan:** memilih satu foto dari galeri tanpa izin penyimpanan dan tanpa menyalin file ke penyimpanan aplikasi.

**Perilaku:**
1. Produksi memakai `ActivityResultContracts.PickVisualMedia` dengan `PickVisualMediaRequest(ImageOnly)`; tidak meminta `READ_MEDIA_IMAGES`, `READ_EXTERNAL_STORAGE`, atau `WRITE_EXTERNAL_STORAGE`.
2. URI hasil hanya dipakai untuk membaca selama sesi; tidak diambil izin persisten (`takePersistableUriPermission` tidak dipanggil).
3. Jika pengguna batal, tidak ada perubahan state.
4. Di editor tersedia tombol teks/ikon **Ganti Foto**. Saat memilih foto pengganti, foto lama tetap ditampilkan dengan indikator memuat; tombol **Simpan Hasil** nonaktif selama decode foto baru.
5. Jika foto baru berhasil di-decode, foto baru dipakai dan kedua isian dipertahankan. Jika gagal/dibatalkan, foto lama, pratinjau lama, dan isian tetap utuh; untuk kegagalan tampil pesan error.
6. Tidak ada fitur kamera di v1.0.
7. Untuk pengujian UI, pemanggilan picker diabstraksi (mis. `PhotoPickerLauncher`) agar dapat diganti fake; implementasi produksi tetap Photo Picker sistem.

**Pesan error decode:** "Foto tidak dapat dibuka. Coba pilih foto lain."

**Kriteria penerimaan:**
- [ ] Izin aplikasi tetap nol setelah memilih foto.
- [ ] Batal memilih tidak mengubah foto/isian.
- [ ] Ganti Foto yang gagal tidak menghapus sesi lama.
- [ ] Double-tap **Pilih Foto** tidak membuka dua picker.

---

### F-03 — Formulir Dua Kolom

**Tujuan:** mengumpulkan keperluan dan penerima dengan validasi ketat namun sederhana.

**Kolom:**

| Kolom | Label | Placeholder | Catatan |
|---|---|---|---|
| 1 | Untuk keperluan | Contoh: Persyaratan pembukaan rekening | Wajib; `imeAction = Next` |
| 2 | Dikirim kepada | Contoh: PT Bank Contoh | Wajib; `imeAction = Done` |

**Aturan input:**
1. Maksimum **60 karakter** per kolom (dihitung dari karakter yang lolos filter). Karakter ke-61 dan seterusnya ditolak; tidak ada pemotongan diam-diam saat render.
2. Charset yang diizinkan: huruf Latin `A-Z a-z`, angka `0-9`, spasi, dan tanda baca `. , & ' ( ) - / + : "`. Emoji, karakter kontrol, newline, dan karakter di luar daftar disaring saat diketik/di-paste. Tanda hubung minus ASCII (`-`) adalah satu-satunya tanda hubung yang diterima.
3. Autocorrect dan saran keyboard dimatikan untuk kedua kolom. Tidak ada autofill.
4. Case dipertahankan seperti yang diketik (tidak otomatis uppercase).
5. **Kanonikalisasi saat render:** trim awal/akhir, spasi berurutan (termasuk tab yang tersisa) diringkas menjadi satu spasi. Isian mentah di field tidak diubah saat pengguna masih mengetik.
6. Valid bila hasil kanonikalisasi kedua kolom tidak kosong.
7. Counter `n/60` tampil di sisi kanan supporting text. Supporting text default: "Huruf, angka, dan tanda baca umum." Bila field sudah disentuh lalu ditinggalkan kosong: error "Kolom ini wajib diisi." (bukan hanya warna).
8. Tombol **Simpan Hasil** nonaktif bila salah satu kolom tidak valid. Menekan **Done** di kolom kedua hanya menutup keyboard, tidak menyimpan.

**Kriteria penerimaan:**
- [ ] Kedua kolom wajib; spasi saja tidak valid.
- [ ] Karakter terlarang tidak dapat masuk (termasuk via paste); emoji tidak tampil sebagai kotak di stempel.
- [ ] 60 karakter "W" berturut-turut tetap dirender lengkap (lihat F-06), tidak terpotong.
- [ ] Counter dan error terbaca TalkBack serta tidak bergantung pada warna saja.
- [ ] Keyboard tidak menutupi tombol **Simpan Hasil** saat field kedua fokus (layout scroll/IME inset).

---

### F-04 — Tanggal Otomatis

**Tujuan:** membubuhkan tanggal hari ini tanpa input manual.

**Aturan:**
1. Sumber: `LocalDate.now(ZoneId.systemDefault())` dari jam perangkat. Tidak ada server, tidak ada koreksi NTP.
2. Format: `d MMMM yyyy` tanpa nol di depan, nama bulan Indonesia tetap: `Januari, Februari, Maret, April, Mei, Juni, Juli, Agustus, September, Oktober, November, Desember`. Contoh: `30 Desember 2026`. Tidak bergantung locale perangkat.
3. Tanggal ditampilkan read-only di editor dalam baris **Tanggal stempel** dengan keterangan "Otomatis mengikuti tanggal hari ini"; tidak ada date picker atau edit.
4. Tanggal di-refresh saat `ON_RESUME` dan tepat sebelum setiap render pratinjau/ekspor. Jika hari berganti saat aplikasi terbuka, ekspor memakai tanggal terbaru dan pratinjau mengikuti.
5. Tanggal yang sama dipakai di badan stempel dan pita bingkai.

**Kriteria penerimaan:**
- [ ] Semua nama bulan diuji dengan jam palsu, termasuk tahun kabisat dan pergantian hari 23:59 → 00:00.
- [ ] Tidak ada cara bagi pengguna mengubah tanggal di UI.
- [ ] Pratinjau, form, dan output memiliki tanggal identik.

---

### F-05 — Pratinjau Langsung (WYSIWYG)

**Tujuan:** pengguna melihat hasil persis sebelum menyimpan.

**Perilaku:**
1. Sebelum kedua kolom valid: foto sumber tampil (sudah tegak) dengan lapisan redup dan petunjuk **"Isi kedua kolom untuk melihat pratinjau stempel."** Tidak ada stempel setengah jadi.
2. Setelah kedua kolom valid: bitmap pratinjau dibuat dari foto sumber (sisi terpanjang ≤1600 px) + `WatermarkRenderer` yang sama dengan ekspor. Pratinjau **bukan** overlay teks Compose.
3. Perubahan isian memicu render ulang setelah debounce **150 ms**; pekerjaan sebelumnya dibatalkan/di-coalesce; render berjalan di luar main thread. Pratinjau lama boleh tetap tampil sampai yang baru siap, dengan indikator progres kecil.
4. Bitmap pratinjau lama di-recycle/dilepas setelah diganti; saat keluar editor semua bitmap dilepas.
5. Tanggal yang dirender adalah tanggal state terbaru (F-04).
6. Tampilan memakai `ContentScale.Fit` di atas latar netral; foto tidak pernah di-crop oleh UI. `contentDescription`: "Pratinjau foto dengan stempel".
7. Jika render pratinjau gagal: tampilkan "Pratinjau tidak dapat dibuat. Coba pilih foto lain." dan nonaktifkan **Simpan Hasil** sampai pratinjau valid kembali.

**Kriteria penerimaan:**
- [ ] Pada emulator referensi, setelah berhenti mengetik, pratinjau berubah ≤300 ms (di luar waktu debounce 150 ms) untuk foto 12 MP.
- [ ] Teks, tata letak, warna, dan posisi tile pada pratinjau proporsional sama dengan file hasil (diuji dengan membandingkan ekspor yang diperkecil ke ukuran pratinjau).
- [ ] Mengetik cepat tidak membuat aplikasi jank/crash atau menumpuk pekerjaan render.

---

### F-06 — Mesin Stempel Hardened (Poin 1)

**Tujuan:** menghasilkan stempel yang jelas, menyatu dengan foto, dan sulit dihapus bersih tanpa merusak dokumen. Spesifikasi teknis lengkap ada di §4.

**Perilaku:**
1. **Lapis A:** teks stempel lengkap berulang, miring −30°, grid bertingkat, jitter deterministik.
2. **Lapis B:** teks yang sama berulang, miring +30°, grid bertingkat, jitter deterministik, opasitas lebih rendah dari Lapis A.
3. **Pita bingkai:** teks stempel singkat diulang sepanjang keempat tepi, disusun searah jarum jam, tanpa latar solid.
4. Semua digambar ke bitmap yang sama dengan foto (flatten), lalu di-encode JPEG; tidak ada layer terpisah atau metadata stempel.
5. Pola diperluas melewati batas gambar lalu di-clip, sehingga kuadran, tepi, dan sudut tetap terisi; tidak ada margin bersih yang bisa di-crop untuk membuang stempel.
6. Jitter memakai seed tetap per lapis/tile — bukan waktu atau angka acak baru — sehingga hasil untuk input sama selalu identik dan pratinjau = ekspor.

**Kriteria penerimaan:**
- [ ] Keempat kuadran, keempat tepi, dan keempat sudut memuat elemen stempel (diuji pada potret, lanskap, dan rasio ekstrem).
- [ ] Tidak ada teks yang terpotong/terpotong elipsis; seluruh isi dua kolom dan tanggal tampil.
- [ ] Render untuk input sama menghasilkan posisi, sudut, dan alpha yang sama (determinisme).
- [ ] Pratinjau dan ekspor memakai konten, warna, dan proporsi geometri yang sama.
- [ ] Matriks keterbacaan §4.6 lulus dan disetujui sebelum parameter dikunci.
- [ ] File hasil tidak memiliki EXIF, XMP, atau metadata lain yang menjelaskan stempel.

---

### F-07 — Simpan ke Galeri

**Tujuan:** menyimpan satu foto berstempel sebagai file baru tanpa izin penyimpanan.

**Perilaku:**
1. Tombol **Simpan Hasil** aktif hanya bila kedua kolom valid, foto siap, dan tidak sedang menyimpan.
2. Saat ditekan: kunci tombol, tampilkan status **"Menyimpan…"**, refresh tanggal, decode foto sumber resolusi ekspor (sisi terpanjang ≤4096 px), render dengan mesin yang sama, lalu encode JPEG kualitas **92**.
3. Penyimpanan memakai MediaStore (`MediaStore.Images.Media.EXTERNAL_CONTENT_URI`) dengan `RELATIVE_PATH = Environment.DIRECTORY_PICTURES + "/StempelDokumen"`, `MIME_TYPE = "image/jpeg"`, `IS_PENDING = 1` saat menulis dan `IS_PENDING = 0` setelah berhasil. Tidak ada izin `WRITE_EXTERNAL_STORAGE`.
4. Nama file: `Stempel_yyyyMMdd_HHmmss.jpg` berdasarkan waktu lokal saat ekspor. Bila nama sudah ada, tambahkan `_2`, `_3`, … sebelum ekstensi. File tidak pernah ditimpa.
5. Output: JPEG datar, orientasi tegak, tanpa EXIF/GPS, latar transparan sudah menjadi putih. Foto sumber tidak diubah.
6. Jika menulis gagal, hapus URI yang sudah dibuat, lepas bitmap, dan tampilkan error (F-08).
7. Tidak ada file sementara di penyimpanan aplikasi; seluruh encode dilakukan di memori lalu dialirkan ke `ContentResolver.openOutputStream(uri)`.
8. Tidak ada tombol bagikan di v1.0.

**Kriteria penerimaan:**
- [ ] File baru muncul di `Pictures/StempelDokumen` dan dapat dibuka dari aplikasi Galeri.
- [ ] Hash SHA-256 foto sumber identik sebelum dan sesudah proses.
- [ ] Nama file unik; dua penyimpanan berturut-turut tidak saling menimpa.
- [ ] Kegagalan tulis tidak meninggalkan file/entri MediaStore setengah jadi.
- [ ] File output tidak memiliki EXIF/GPS.

---

### F-08 — Sukses, Reset, dan Error

**Perilaku:**
1. **Sukses:** tampilkan bottom sheet modal non-dismissible berisi:
   - Judul: "Stempel tersimpan"
   - Isi: "Tersimpan di Galeri (Pictures/StempelDokumen)" dan nama file.
   - Tombol utama **Buat Lagi** → bersihkan sesi, buka Photo Picker; bila batal → Home.
   - Tombol sekunder **Selesai** → bersihkan sesi, kembali ke Home.
2. Tap di luar sheet, swipe, dan tombol back tidak menutup sheet; hanya kedua tombol tersebut.
3. **Error simpan:** tombol kembali aktif; tampil pesan error yang sesuai dan tombol **Coba Lagi**. Isian, foto, dan tanggal dipertahankan; sinkronisasi tanggal dilakukan lagi saat mencoba.
4. Tombol **Simpan Hasil** tidak dapat dipicu dua kali (guard state `saving`), termasuk double-tap cepat.
5. Pesan error:
   - Penyimpanan gagal/penuh: "Gagal menyimpan. Pastikan ruang penyimpanan cukup, lalu coba lagi."
   - Memori tidak cukup: "Foto terlalu besar untuk diproses di perangkat ini. Coba foto lain."
   - Error tak terduga saat simpan: "Terjadi kesalahan saat menyimpan. Silakan coba lagi."

**Kriteria penerimaan:**
- [ ] Sukses hanya membuat satu file per tekanan simpan.
- [ ] Sheet sukses tidak dapat ditutup selain lewat **Buat Lagi** atau **Selesai**.
- [ ] Error simpan tidak menghapus isian/foto; **Coba Lagi** berhasil setelah penyebab diperbaiki.
- [ ] Setelah **Buat Lagi** atau **Selesai**, tidak ada state foto/isian tersisa di memori.

---

### F-09 — Proteksi Privasi Runtime

**Perilaku:**
1. **Manifest rilis tanpa `<uses-permission>`**: tidak ada `INTERNET`, `ACCESS_NETWORK_STATE`, izin media, izin penyimpanan, atau izin lain. Pengujian |build| memverifikasi hal ini.
2. Tidak ada dependensi/pemanggilan jaringan, WebView, analytics, iklan, atau crash reporting pihak ketiga.
3. Tidak ada persistensi sesi (lihat §2.2). Satu-satunya file yang ditulis aplikasi adalah JPEG hasil di MediaStore.
4. `android:allowBackup="false"`, `android:fullBackupContent="false"`, dan aturan ekstraksi data yang mengecualikan semua data.
5. `FLAG_SECURE` aktif pada build rilis sehingga screenshot dan cuplikan recent apps kosong. Pada build debug, `FLAG_SECURE` boleh dimatikan hanya untuk pengambilan bukti QA; build debug tidak didistribusikan sebagai rilis.
6. Tidak ada log (`Log.*`/println) yang memuat isi kolom, URI foto, nama file, atau bitmap. Error internal tidak boleh memuat data pengguna.
7. `StampViewModel` tidak menyimpan state sensitif ke `SavedStateHandle`; tidak ada cache bitmap di disk.
8. Catatan Photo Picker: picker sistem dapat menampilkan media dari penyedia cloud. Aplikasi tidak pernah mengunggah; bila pengguna memilih item yang hanya ada di cloud, pengambilan file dilakukan oleh sistem/penyedia. README menjelaskan agar pengguna memilih file lokal untuk kepastian penuh.

**Kriteria penerimaan:**
- [ ] `aapt2 dump permissions app-release.apk` tidak menampilkan izin apa pun.
- [ ] Mode pesawat: seluruh alur utama berhasil.
- [ ] Setelah E2E, tidak ada file di `files/`, `cache/`, atau `databases/` yang memuat isian/foto sesi.
- [ ] Di build rilis, screenshot dan cuplikan recent apps tidak menampilkan isi foto/isian.
- [ ] Pemeriksaan kode/test memastikan tidak ada log data sensitif.

---

### F-10 — Aksesibilitas & Tata Letak Responsif

**Perilaku:**
1. Material 3, tema terang/gelap mengikuti sistem; warna aksen hijau-teal netral; kontras teks ≥4.5:1 dan elemen fokus jelas.
2. Semua target sentuh ≥48×48dp; ikon dekoratif `contentDescription = null`; ikon aksi memiliki label yang jelas.
3. Field memiliki label semantik; error diumumkan; perubahan sukses diumumkan (`liveRegion` / fokus ke sheet).
4. Pratinjau memiliki `contentDescription`; status "Menyimpan…" dapat dibacakan; tombol nonaktif tetap terbaca alasannya lewat supporting text.
5. Skala font hingga 200%: formulir dan tombol tetap dapat diakses dengan scroll; tidak ada teks terpotong tanpa ellipsis yang wajar.
6. Potret dan lanskap didukung; di lanskap, editor dapat menggulir dan pratinjau tidak mendominasi hingga menutupi form.
7. Tidak ada informasi yang disampaikan hanya dengan warna.

**Kriteria penerimaan:**
- [ ] Uji TalkBack manual untuk memilih foto, mengisi dua kolom, mendengar error, menyimpan, dan menutup sheet sukses.
- [ ] Uji font 200% pada layar Home, Editor (dengan error), dan sheet sukses di potret/lanskap.
- [ ] Semua target sentuh lolos pemeriksaan ukuran minimum.

---

### F-11 — Penanganan Gambar Khusus

**Aturan pipeline:**
1. Decode memakai `ImageDecoder` dari URI (format yang didukung OS: JPEG, PNG, WEBP, HEIC/HEIF, dan format lain yang dikenali `ImageDecoder`; animasi diambil frame pertama sebagai gambar statis).
2. Orientasi EXIF diterapkan otomatis; output selalu tegak. EXIF sumber tidak disalin ke output.
3. Transparansi (PNG/WEBP) diratakan di atas latar **putih** sebelum stempel digambar, baik untuk pratinjau maupun ekspor.
4. Batas ukuran: pratinjau sisi terpanjang ≤1600 px; ekspor ≤4096 px; **tidak pernah upscaling**. Foto yang lebih kecil dari batas dipakai pada resolusi aslinya.
5. Sampling ditentukan saat decode (`setTargetSize`/sampling) agar memori puncak terkendali. Bitmap sumber/pratinjau lama dilepas sebelum ekspor.
6. Jika alokasi/encode 4096 px gagal karena memori (`OutOfMemoryError`), lepas bitmap lalu coba **sekali** pada batas 3072 px. Bila masih gagal, tampilkan error memori (F-08).
7. Error decode (file rusak, format tak didukung, URI tidak terbaca) → pesan "Foto tidak dapat dibuka. Coba pilih foto lain."; tidak crash.
8. Gambar sangat kecil (mis. 64×64) tidak boleh crash; stempel tetap digambar dengan skala proporsional (keterbacaan mengikuti resolusi sumber).

**Kriteria penerimaan:**
- [ ] Sampel EXIF miring 90°/180°/270° tampil dan tersimpan tegak.
- [ ] PNG transparan menjadi latar putih di pratinjau dan output.
- [ ] Input 8000×6000 menghasilkan output sisi terpanjang 4096 px; input 800×600 tidak diperbesar.
- [ ] Output tidak memuat EXIF/GPS; foto sumber tidak berubah.
- [ ] File rusak/format aneh menampilkan error dan tidak membuat aplikasi crash.

---

### F-12 — Konfirmasi Buang Perubahan

**Perilaku:**
1. Tekan back (tombol/gestur) dari editor saat ada foto terpilih atau salah satu kolom berisi → dialog:
   - Judul: "Buang perubahan?"
   - Isi: "Foto dan isian ini tidak disimpan."
   - Tombol: **Tetap di Sini** (default aman) dan **Buang**.
2. **Buang** → bersihkan sesi dan kembali ke Home. **Tetap di Sini** → dialog tertutup, state utuh.
3. Back saat `saving` diabaikan.
4. Back saat bottom sheet sukses diabaikan (sheet non-dismissible).
5. Back dari Home keluar dari aplikasi.

**Kriteria penerimaan:**
- [ ] Dialog muncul tepat pada kondisi di atas, bukan saat editor masih kosong.
- [ ] **Buang** benar-benar melepas bitmap dan mengosongkan isian.
- [ ] Tidak ada jalan kembali yang membocorkan sesi ke Home.

---

## 4. Spesifikasi Teknis Mesin Stempel (F-06)

### 4.1 Isi teks

Tiga kelompok baris, semuanya memakai teks kanonik (F-03):

```text
HANYA UNTUK: {keperluan}
KEPADA: {dikirim kepada}
{tanggal}
```

- Label `HANYA UNTUK:` dan `KEPADA:` selalu uppercase dan konstan.
- Nilai mempertahankan kapitalisasi pengguna.
- Tidak ada elipsis. Bila teks melebihi lebar/tinggi yang ditargetkan, font diperkecil dan baris ditambah; tidak pernah dipotong.

### 4.2 Sistem koordinat logis & pemenggalan baris

- Semua tata letak dihitung sekali pada **kanvas logis** dengan sisi terpanjang 1000 unit (dimensi logis `Lw × Lh`); ukuran aktual px = nilai logis × (`sisiTerpanjangAktual / 1000`). Pratinjau dan ekspor memakai hasil layout logis yang sama, sehingga pemenggalan baris dan posisi tile identik.
- `S = min(Lw, Lh)`; tinggi font awal `F0 = 0.030 × S`; lantai `Fmin = 0.022 × S`; penyusutan bertahap `0.001 × S`.
- Lebar maksimum blok `Wmax = 0.64 × Lw`.
- Teks dibungkus pada batas kata. Kata tunggal yang lebih lebar dari `Wmax` dipecah per karakter. Setiap kelompok (1 & 2) maksimum **3 baris**; kelompok tanggal selalu 1 baris.
- Bila salah satu kelompok melebihi 3 baris, font dikecilkan satu langkah dan pemenggalan diulang untuk seluruh blok. Jika di `Fmin` masih >3 baris (secara teori tidak terjadi untuk 60 karakter), baris tambahan diizinkan — teks tetap tidak dipotong.
- Tinggi baris `1.20 × F`; jarak tambahan antar kelompok `0.25 × F`. Blok tertinggi `Bh`, terlebar `Bw = max(lebar baris terukur)`.
- Penjajaran tiap baris di dalam blok: tengah (center). Font: **Roboto Bold** yang dibundel di `res/font` (lisensi Apache 2.0 disertakan).

### 4.3 Dua lapis teks saling silang

Setiap tile menggambar blok teks lengkap (3 kelompok) dengan urutan: **stroke gelap dulu, lalu fill putih** (anti-alias aktif).

| Parameter | Lapis A (utama) | Lapis B (sekunder) | Rentang kalibrasi |
|---|---|---|---|
| Sudut | −30° (naik ke kanan) | +30° (turun ke kanan) | Tetap |
| Warna fill | Putih `#FFFFFF` | Putih `#FFFFFF` | Tetap |
| Alpha fill | 0.28 | 0.14 | A: 0.24–0.32; B: 0.10–0.16; B < A |
| Warna stroke | Hitam `#000000` | Hitam `#000000` | Tetap |
| Alpha stroke | 0.28 | 0.14 | A: 0.24–0.32; B: 0.10–0.16; B < A |
| Lebar stroke | 0.045 × F | 0.035 × F | A: 0.035–0.060F; B: 0.025–0.050F |
| Pitch horizontal | `Bw + 1.10 × F` | `Bw + 1.50 × F` | Disesuaikan saat kalibrasi |
| Pitch vertikal | `Bh + 2.20 × F` | `Bh + 3.00 × F` | Disesuaikan saat kalibrasi |
| Stagger baris | 0.50 × pitch horizontal | 0.50 × pitch horizontal, digeser 0.25 pitch | Tetap |
| Jitter sudut | ±1.2° | ±1.2° | ±0°–±1.5° |
| Jitter geser | ±2% pitch | ±2% pitch | 0–3% pitch |
| Jitter alpha | ×0.92–1.08 | ×0.92–1.08 | 0.90–1.10 |

- **Jitter deterministik:** nilai jitter setiap tile diturunkan dari seed tetap `(idLapis, baris, kolom)`; tidak memakai `Random()` berwaktu. Alpha setelah jitter harus tetap berada dalam rentang kalibrasi.
- **Cakupan grid:** kanvas dirotasi ke sudut lapis, lalu grid tile digambar pada bidang persegi bersisi `diagonal(Lw, Lh) + 2 × (pitchX + Bw)` yang berpusat di tengah gambar. Hasilnya pola melewati semua tepi lalu di-clip ke batas gambar. Tidak boleh ada area yang tidak tercakup tile.
- **Tidak ada latar solid** di balik teks; hanya glyph (stroke + fill).
- Lapis B digambar setelah Lapis A. Tidak ada blend mode khusus di luar alpha compositing standar.

### 4.4 Pita bingkai tepi

- Pita tanpa latar solid di sepanjang keempat tepi, lebar `0.055 × S` (rentang kalibrasi 0.050–0.060 × S).
- Teks pita: `HANYA UNTUK: {keperluan} • KEPADA: {dikirim kepada} • {tanggal}` dalam satu baris, diulang hingga memenuhi tiap sisi; dipotong rapi di ujung sisi.
- Gaya: Roboto Bold, ukuran `0.015 × S`, fill putih alpha 0.38 (rentang 0.34–0.42), stroke hitam alpha 0.24 (rentang 0.20–0.28), lebar stroke `0.035 × Fpita`; urutan stroke lalu fill.
- Orientasi searah jarum jam: atas kiri→kanan (0°), kanan atas→bawah (+90°), bawah kanan→kiri (180°), kiri bawah→atas (270°). Baseline berada di tengah lebar pita.
- Pita digambar setelah kedua lapis teks. Tumpang tindih di sudut diperbolehkan; tidak boleh menutupi seluruh area sudut dengan blok solid.
- Tepi gambar tidak boleh menyisakan margin kosong: piksel paling tepi tetap bagian dari pita.

### 4.5 Determinisme & paritas pratinjau–ekspor

- Masukan mesin: `StampFields` kanonik, tanggal, dimensi gambar aktual.
- Keluaran: bitmap RGB dengan stempel, tanpa metadata.
- Untuk masukan sama, layout logis, pemenggalan baris, jumlah tile, posisi, sudut, jitter, dan alpha harus sama di setiap pemanggilan.
- Pratinjau (sisi terpanjang ≤1600) dan ekspor (≤4096) memakai layout logis yang sama; perbedaan hanya pada penskalaan px, anti-alias, dan kompresi JPEG. Uji paritas: ekspor diperkecil ke dimensi pratinjau harus menunjukkan posisi/teks/warna yang sama.

### 4.6 Kalibrasi keterbacaan & pemeriksaan hardening

Parameter di atas adalah **nilai awal**. Sebelum dikunci, lakukan kalibrasi pada dokumen **sintetis** (tanpa data pribadi asli) yang diberi tanda "CONTOH":

| Kelas sampel | Variasi |
|---|---|
| KTP sintetis | Potret, latar terang/biru muda, teks padat, area foto |
| KK sintetis | Lanskap, tabel padat, tulisan kecil |
| Dokumen gelap | Latar gelap/foto malam dengan teks terang |
| Dokumen putih | Latar putih dengan teks tipis |
| Foto kamera | EXIF miring 90°/180°/270°, pencahayaan tidak rata |
| Ukuran ekstrem | 800×600, 1000×1000, 8000×6000, rasio 3:1 dan 1:3 |
| Input panjang | 60 karakter `W` pada salah satu/kedua kolom; tanda baca campuran |
| Transparansi | PNG/WEBP transparan |

**Gerbang keterbacaan (wajib):**
1. Semua field kunci dokumen sintetis (NIK, nama, TTL, alamat, dan teks tabel) terbaca pada tampilan 100% pratinjau dan ekspor.
2. Setelah simulasi kompresi chat (sisi terpanjang 1280 px, JPEG kualitas 70), field kunci masih terbaca dan teks stempel masih dikenali.
3. Tidak ada kata pada dokumen yang hilang total di area tumpang tindih lapis; bila terjadi, turunkan alpha/kerapatan dalam rentang kalibrasi.
4. Hasil kalibrasi dicatat di `docs/qa/kalibrasi-stempel.md` proyek, disertai contact sheet dan nilai final yang dikunci di `WatermarkStyle.kt`.

**Gerbang hardening (wajib):**
1. Crop 6% dari setiap tepi (membuang pita bingkai) tetap menyisakan kedua lapis teks di seluruh area dokumen yang tersisa.
2. Keempat kuadran, tepi, dan sudut memuat elemen stempel; tidak ada margin bersih > 2% sisi pendek.
3. Menghapus stempel dengan menimpa warna solid di area luas merusak keterbacaan dokumen — ini konsekuensi desain, bukan bug.
4. Catat bahwa uji ini tidak membuktikan kekebalan terhadap inpainting/AI; keterbatasan tetap dikomunikasikan.

---

## 5. Kontrak Data & Penamaan

### 5.1 Model

```kotlin
data class StampFields(val purpose: String, val recipient: String) // sudah kanonik
data class StampData(val fields: StampFields, val dateText: String) // dateText: "30 Desember 2026"
data class SavedStamp(val uri: Uri, val displayName: String, val relativePath: String)
```

- Panjang kanonik tiap field: 1–60 karakter; charset `^[A-Za-z0-9 .,&'()/+\-:"]+$`; spasi berurutan sudah diringkas; tidak ada spasi awal/akhir.
- Regex di atas hanya untuk validasi; penyaringan input dilakukan per karakter agar karakter terlarang tidak pernah masuk field.

### 5.2 File & MediaStore

| Item | Nilai |
|---|---|
| Folder | `Pictures/StempelDokumen` (`Environment.DIRECTORY_PICTURES + "/StempelDokumen"`) |
| MIME | `image/jpeg` |
| Nama dasar | `Stempel_yyyyMMdd_HHmmss` (waktu lokal saat ekspor) |
| Ekstensi | `.jpg` |
| Kolisi nama | Tambahkan `_2`, `_3`, … sebelum `.jpg`; tidak pernah menimpa |
| Kualitas JPEG | 92 |
| Sisi terpanjang | ≤4096 px; fallback sekali 3072 px; tanpa upscaling |
| Metadata | Tidak ada EXIF/GPS/XMP |
| Warna | RGB sRGB; latar transparan diratakan ke putih |
| Tampilan path sukses | "Tersimpan di Galeri (Pictures/StempelDokumen)" |

### 5.3 Kontrak penyimpanan & render

- `StampSaver.save(bitmap: Bitmap, displayName: String): SavedStamp` (atau menerima byte JPEG) bertanggung jawab atas `IS_PENDING`, penulisan, finalisasi, dan penghapusan entri bila gagal. Implementasi produksi: `MediaStoreStampSaver`; untuk UI test: `FakeStampSaver`.
- `WatermarkRenderer.render(source: Bitmap, data: StampData): Bitmap` tidak melakukan I/O dan tidak menyimpan state antar-panggilan.
- Layout logis (§4.2) dihitung dari `StampData` dan rasio dimensi; hasilnya dapat di-cache di memori selama sesi untuk pratinjau, tetapi tidak pernah ditulis ke disk.

---

## 6. Daftar Teks UI (Ringkasan)

| Lokasi | Teks |
|---|---|
| Nama aplikasi | Stempel Dokumen |
| Home — judul | Stempel foto dokumen sebelum dikirim. |
| Home — badge | 100% offline · Tanpa izin internet |
| Home — subjudul | Untuk KTP, KK, NPWP, dan dokumen penting lain. Semua diproses di HP ini — foto tidak pernah dikirim ke mana pun. |
| Home — langkah | 1. Pilih foto · 2. Isi keperluan & penerima · 3. Simpan hasil |
| Home — catatan | Stempel dirancang sulit dihapus tanpa merusak dokumen. |
| Home — CTA | Pilih Foto |
| Editor — judul | Buat Stempel |
| Editor — aksi foto | Ganti Foto |
| Editor — petunjuk pratinjau | Isi kedua kolom untuk melihat pratinjau stempel. |
| Field 1 | Untuk keperluan · placeholder "Contoh: Persyaratan pembukaan rekening" |
| Field 2 | Dikirim kepada · placeholder "Contoh: PT Bank Contoh" |
| Supporting text field | Huruf, angka, dan tanda baca umum. |
| Error field | Kolom ini wajib diisi. |
| Editor — tanggal | Tanggal stempel · "Otomatis mengikuti tanggal hari ini" |
| Editor — tombol | Simpan Hasil |
| Editor — menyimpan | Menyimpan… |
| Error decode | Foto tidak dapat dibuka. Coba pilih foto lain. |
| Error pratinjau | Pratinjau tidak dapat dibuat. Coba pilih foto lain. |
| Error simpan (umum) | Gagal menyimpan. Pastikan ruang penyimpanan cukup, lalu coba lagi. |
| Error memori | Foto terlalu besar untuk diproses di perangkat ini. Coba foto lain. |
| Error simpan (tak terduga) | Terjadi kesalahan saat menyimpan. Silakan coba lagi. |
| Aksi error simpan | Coba Lagi |
| Dialog buang — judul | Buang perubahan? |
| Dialog buang — isi | Foto dan isian ini tidak disimpan. |
| Dialog buang — tombol | Tetap di Sini · Buang |
| Sukses — judul | Stempel tersimpan |
| Sukses — isi | Tersimpan di Galeri (Pictures/StempelDokumen) + nama file |
| Sukses — tombol | Buat Lagi · Selesai |

Semua teks di atas masuk ke `strings.xml`; tidak ada string yang di-hardcode di composable.

---

## 7. Matriks Kasus Uji Kunci

| Kasus | Ekspektasi |
|---|---|
| Potret & lanskap, rasio 3:1 dan 1:3 | Dua lapis + pita bingkai di seluruh bidang; tidak ada crash; teks lengkap |
| Teks normal (contoh di PRD) | Blok 3 kelompok tampil; keterbacaan dokumen lulus §4.6 |
| 60 karakter `W` di kedua kolom | Font menyusut; seluruh teks tampil tanpa elipsis; tanpa crash |
| Emoji / newline / karakter kontrol di-paste | Tersaring; tidak masuk field; counter tidak menghitungnya |
| Spasi berlebih di awal/akhir/tengah | Dirender rapi; validasi memakai hasil kanonik |
| Tanggal 1 Januari, 31 Desember, tahun kabisat, lewat tengah malam | Format benar; ekspor memakai tanggal terbaru |
| Foto EXIF 90°/180°/270° | Pratinjau dan output tegak |
| PNG/WEBP transparan | Latar putih di pratinjau dan output |
| Foto 8000×6000 | Output ≤4096 px; memori terkendali; fallback 3072 px bila OOM |
| Foto 64×64, 800×600 | Tidak upscale; tidak crash |
| File rusak / URI tak terbaca | Pesan error decode; tetap bisa memilih foto lain |
| Batal pilih foto / batal Ganti Foto | State lama utuh |
| Ganti Foto gagal | Foto & isian lama utuh + pesan error |
| Simpan ganda cepat | Hanya satu file |
| Penyimpanan gagal | Tidak ada file yatim; isian utuh; Coba Lagi tersedia |
| Back saat ada isian | Dialog buang; Buang → Home bersih; Tetap → state utuh |
| Back saat menyimpan / sheet sukses | Diabaikan |
| Mode pesawat | Seluruh alur utama berhasil |
| Rotasi layar | State sesi bertahan (ViewModel), bitmap/pekerjaan render tidak bocor |
| Proses dimatikan OS lalu dibuka lagi | Kembali ke Home tanpa sesi/draft |
| Setelah sukses/Buang | Tidak ada bitmap/state tersisa; tidak ada file aplikasi berisi sesi |
