# Workflow Skill — Stempel Dokumen

Dokumen ini mencatat skill mana yang dipakai, urutannya, dan bagaimana konflik antar-skill diselesaikan. Sumber kebutuhan tetap [PRD.md](./PRD.md), [FITUR.md](./FITUR.md), dan [TASKS.md](./TASKS.md); skill hanya mengatur *cara kerja*, tidak mengubah spesifikasi.

## 1. Urutan skill per fase

| Fase | Skill | Penerapan |
|---|---|---|
| Discovery | `using-agent-skills` | Menentukan skill yang relevan per tugas |
| Spec | `PRD.md` + `FITUR.md` (sudah final) | `spec-driven-development` tidak dijalankan ulang; dokumen menjadi spec |
| Plan | `TASKS.md` | `planning-and-task-breakdown` sudah terwakili 32 tugas |
| Build (semua) | `incremental-implementation` | Irisan vertikal tipis per tugas: kode → test → verifikasi → lanjut |
| Build (logika) | `test-driven-development` | Test gagal dulu untuk domain, layout, state, controller |
| Build (UI) | `frontend-ui-engineering` | Aksesibilitas, state kosong/error/loading, responsif, tanpa "AI aesthetic" |
| Build (API Android) | `source-driven-development` | API diverifikasi lewat kompilasi + test di perangkat/Robolectric, bukan asumsi |
| Keamanan | `security-and-hardening` | Threat model privasi, input tidak dipercaya, least privilege, tanpa log sensitif |
| Review | `code-review-and-quality` + `code-simplification` | Pemeriksaan akhir sebelum rilis |
| Docs | `documentation-and-adrs` | README, catatan QA, audit, keputusan di `docs/` |

## 2. Konflik skill & resolusi

| Konflik | Pihak A | Pihak B | Resolusi (menang → aturan) |
|---|---|---|---|
| Logging vs privasi | `observability-and-instrumentation` (minta log/metrik) | `security-and-hardening` + F-09 (0 log sensitif, tanpa analytics) | **Privasi menang.** Tidak ada logging data sesi, tidak ada telemetri. Verifikasi lewat test, `verifyNoPermissions`, dan dokumen QA. Log debug hanya boleh berisi pesan statis non-sensitif, dan rilis tidak memakainya. |
| Estetika web vs Material 3 | `design-taste-frontend` / `impeccable` (pola web) | FITUR §F-01/F-10 (Material 3, palet hijau-teal, copy baku) | **Spesifikasi produk menang.** Prinsip `frontend-ui-engineering` (hierarki, kontras, state lengkap, tanpa purple-gradient default) dipakai di Compose; warna & teks mengikuti FITUR §6. |
| TDD vs incremental | `test-driven-development` (test dulu) | `incremental-implementation` (irisan tipis) | **Digabung:** satu irisan = satu perilaku yang dapat diuji; test ditulis lebih dulu (merah), implementasi minimal (hijau), lalu irisan berikutnya. |
| Aksesibilitas web vs Android | `accessibility-engineering` (WCAG 2.2 web) | F-10 (TalkBack, 48dp, font 200%) | **Prinsip WCAG diterjemahkan ke Compose semantics**: label, `liveRegion`, `contentDescription`, target 48dp, kontras ≥4.5:1, tanpa informasi hanya-warna. |
| Skill jaringan/cloud/CI | `hunt-*`, `cloud-*`, `ci-cd-and-automation` | NFR-01 (tanpa jaringan, offline total) | **Tidak dipakai.** Aplikasi tidak memiliki permukaan jaringan; CI tidak ditambahkan di luar skrip QA lokal. |
| Kecepatan vs kualitas | dorongan menyelesaikan semua fase | `doubt-driven-development` | Keputusan non-trivial (cakupan font, latar transparan, OOM fallback, MediaStore) diverifikasi dengan test/Robolectric/emulator; ambiguitas dicatat di `docs/qa/`. |

## 3. Definition of Done per tugas

Mengikuti TASKS.md: deliverable ada, AC lulus, test lulus tanpa skip, tidak menambah izin/jaringan/dependensi terlarang, tidak ada log sensitif, dokumen diperbarui bila perilaku berubah.
