# Skrip QA & Emulator

Skrip PowerShell 5.1 (`powershell -NoProfile -ExecutionPolicy Bypass -File ...`) untuk mendorong sampel sintetis ke emulator, menarik hasil, mengambil laporan uji, dan mengemas APK. Semua skrip memakai `scripts/common.ps1` sehingga **tidak ada path SDK/ADB yang di-hardcode** di repo.

## Konfigurasi lingkungan

`common.ps1` mencari alat dengan urutan:

1. Variabel override `ADB`, `AAPT2`, `APKSIGNER`, `EMULATOR` (path lengkap ke `.exe`/`.bat`).
2. `ANDROID_HOME` (atau `ANDROID_SDK_ROOT`).
3. `sdk.dir` di `local.properties` (file lokal, tidak di-commit).
4. `PATH`.

| Variabel | Fungsi |
|---|---|
| `ANDROID_HOME` | Akar Android SDK (wajib bila alat tidak ada di `PATH`). |
| `ANDROID_SERIAL` | Serial perangkat/emulator (default: perangkat `device` pertama dari `adb devices`). |
| `STAMPEL_AVD` | Nama AVD untuk `start-emulator.ps1` (default `Medium_Phone_API_36.1`). |
| `ADB`, `AAPT2`, `APKSIGNER`, `EMULATOR` | Override path masing-masing alat. |

Contoh (PowerShell):

```powershell
$env:ANDROID_HOME = 'C:\path\ke\Android\Sdk'   # atau biarkan bila sudah di PATH / local.properties
$env:JAVA_HOME    = 'C:\path\ke\jdk-21'         # JDK 21 untuk Gradle
```

Alat yang membutuhkan `JAVA_HOME`: Gradle (`gradlew.bat`, `package.ps1`).

## Daftar skrip

| Skrip | Kegunaan | Contoh |
|---|---|---|
| `start-emulator.ps1` | Menjalankan AVD referensi secara headless (default) dan menunggu sampai boot selesai. | `.\scripts\start-emulator.ps1` · `-Window` · `-Avd Nama_AVD -ColdBoot` |
| `push-samples.ps1` | Mendorong sampel sintetis `testdata/samples/` ke `/sdcard/Pictures/StempelUji`, memicu `scan_file` MediaProvider, lalu menunggu sampai MediaStore mengindeks semua gambar yang dapat dibaca (rusak sengaja tidak diindeks). | `.\scripts\push-samples.ps1` · `-Clean` · `-Names ktp_contoh.jpg` · `-Source <dir> -DeviceDir /sdcard/Pictures/StempelUji` |
| `scan-media.ps1` | Memicu scan MediaStore untuk satu berkas (`-File`) atau semua gambar dalam folder perangkat (`-DeviceDir`), lalu melaporkan baris `MediaStore.images` untuk folder itu. | `.\scripts\scan-media.ps1 -DeviceDir /sdcard/Pictures/StempelDokumen` · `-File /sdcard/.../foto.jpg` |
| `pull-outputs.ps1` | Menarik hasil stempel dari `Pictures/StempelDokumen` ke `artifacts/exports`, menampilkan baris MediaStore serta ukuran + SHA-256 tiap berkas. | `.\scripts\pull-outputs.ps1` · `-Clean` · `-Dest D:\qa\exports` |
| `fetch-results.ps1` | Menyalin XML/HTML laporan uji ke `artifacts/test-results/{unit,instrumented}` dan mencetak ringkasan lulus/gagal/dilewati. `-Run` menjalankan Gradle lebih dulu. | `.\scripts\fetch-results.ps1` · `-Suite unit -Run` · `-Suite instrumented -Run` |
| `package.ps1` | Membangun APK debug/rilis, mencetak ukuran + SHA-256, menyalin ke `dist/`, opsional memasang dan menjalankan. Untuk rilis: memeriksa tanda tangan dengan `apksigner` dan izin dengan `aapt2`. | `.\scripts\package.ps1` · `-Build release -Install -Launch` |
| `common.ps1` | Fungsi bersama: `Invoke-Adb`, `Invoke-AdbText`, `Invoke-StempelGradle`, resolver alat. Di-dot-source oleh skrip lain. | `. .\scripts\common.ps1` |
| `ui.ps1` | Helper QA untuk mengemudikan aplikasi lewat `adb`: `Save-Shot`, `Get-UiDump`, `Get-UiNodes`, `Tap-Node`, `Tap-Xy`, `Type-AdbText`, `Press-Back`, `Press-Enter`, `Hide-Keyboard`, `Get-TopActivity`. Tangkapan layar di `artifacts/shots`, dump UI di `artifacts/ui` (keduanya di-ignore). | `. .\scripts\ui.ps1; $ui = Get-UiDump; Tap-Node -Ui $ui -Text 'Pilih Foto'` |

## Catatan teknis

- **Scan media di API 36:** broadcast `MEDIA_SCANNER_SCAN_FILE` dibatasi; jalur yang dipakai adalah `adb shell content call --uri content://media --method scan_file --arg <path>` (dibungkus `push-samples.ps1` / `scan-media.ps1`).
- **Tangkapan layar:** `Save-Shot` menjalankan `screencap -p` di perangkat lalu `adb pull`, sehingga PNG tidak rusak oleh encoding shell. Jangan memakai `adb exec-out screencap -p > file` di PowerShell.
- **Teks UI:** `Type-AdbText` mengganti spasi dengan `%s` (escape `input text`). Hanya ASCII.
- **Mode debug vs rilis:** build debug mematikan `FLAG_SECURE` agar tangkapan layar QA bisa diambil; build rilis mengaktifkannya (lihat `docs/qa/uji-rilis.md`).
- **Keluaran:** `artifacts/` dan `dist/` di-ignore oleh git dan bukan bagian repo.
- **Tanda tangan rilis:** `package.ps1 -Build release` memakai `keystore.properties` di akar repo (di-ignore; lihat `README.md`).
