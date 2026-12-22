# ESP32 Control — Android Flasher (Kotlin + Jetpack Compose)

Aplikasi Android untuk **install firmware (`.bin`)**, **erase flash**, dan **Serial Monitor** pada modul **ESP32-WROOM-32E** langsung dari HP Android melalui kabel **USB OTG (USB Serial)**.

## Fitur Utama
- **USB Serial OTG Otomatis (`usb-serial-for-android`)**: Mendukung chip USB-to-Serial umum pada board ESP32-WROOM-32E (**CP2102/CP210x**, **CH340/CH341/CH9102**, **FTDI FT232R**, **PL2303**, serta USB CDC/JTAG).
- **Protokol Bootloader + Official Espressif Stub Flasher**:
  - Auto-reset ke mode download via sinyal **DTR/RTS** (`ClassicReset`).
  - Deteksi chip ESP32, alamat MAC eFuse, fitur chip, serta kapasitas SPI Flash (4 MB / 8 MB / 16 MB via JEDEC `RDID`).
  - Upload resmi Espressif ESP32 Stub Flasher (`app/src/main/assets/esp32_stub.json`).
  - **Erase Flash Total (`ERASE_FLASH`)** & opsi **Erase sebelum Install**.
  - **Compressed Flashing (`FLASH_DEFL`)** dengan kecepatan hingga `460800` / `921600` bps + **Verifikasi MD5 (`SPI_FLASH_MD5`)**.
  - **Hard Reset** otomatis setelah selesai.
- **Manajer Firmware (Download dari URL → Data Aplikasi)**:
  - Unduh file `.bin` langsung dari URL HTTP/HTTPS dengan progress bar dan kalkulasi MD5 otomatis.
  - Tersimpan aman di penyimpanan privat aplikasi (`filesDir/firmwares/`), tanpa membutuhkan izin storage eksternal.
  - Preset offset flash (`0x0` Merged Binary, `0x1000` Bootloader, `0x8000` Partitions, `0x10000` App Firmware) atau offset hex kustom.
  - Mendukung flashing **1 file merged binary** atau **beberapa file sekaligus** (misal bootloader + partitions + app).
- **Serial Monitor**:
  - Console UART real-time dengan pilihan baudrate (`115200`, `9600`, `74880`, `460800`, `921600`), auto-scroll, tombol Hard Reset, pilihan line ending (`CR+LF`, `LF`, `None`), dan kirim perintah teks.
  - Otomatis jeda saat proses Flash/Erase berjalan dan otomatis aktif kembali setelah selesai.

---

## CI/CD & Standar Release APK (GitHub Actions)

Proyek ini memiliki dua workflow otomatis di `.github/workflows/`:

1. **Android CI (`.github/workflows/ci.yml`)**
   - Berjalan otomatis pada setiap `push` / `pull_request` ke `main`.
   - Menjalankan unit test (`testDebugUnitTest`), build Debug APK, menghitung SHA-256, dan mengunggah artefak APK.

2. **Android Release APK (`.github/workflows/release.yml`)**
   - Berjalan otomatis saat push tag **SemVer** (`vMAJOR.MINOR.PATCH`, contoh `v1.0.0`, `v1.1.0-rc.1`) atau manual via tab **Actions → Android Release APK → Run workflow**.
   - **Standar Versi & Flag:**
     - `versionName`: diambil otomatis dari tag SemVer (misal `v1.2.3` → `1.2.3`).
     - `versionCode`: dihitung deterministik `MAJOR * 10000 + MINOR * 100 + PATCH` (misal `1.2.3` → `10203`).
     - Release flag: tag tanpa sufiks otomatis ditandai **Latest (`stable`)**; tag dengan sufiks (`-alpha`, `-beta`, `-rc`) otomatis ditandai **Pre-release**.
     - Build flag: Release build dengan **R8 minification (`isMinifyEnabled = true`)**, **resource shrinking (`isShrinkResources = true`)**, dan file checksum `.sha256`.
   - **Signing Keystore Produksi (Opsional):**
     - Jika 4 GitHub Repository Secrets berikut diatur: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`, workflow otomatis menandatangani APK produksi (`esp32-control-vX.Y.Z-release.apk`).
     - Jika belum diatur, workflow otomatis menggunakan fallback signing agar APK tetap bisa langsung di-install di HP Android (`esp32-control-vX.Y.Z-release-debugsigned.apk`).

### Cara Membuat Release Baru
```bash
git tag v1.0.0
git push origin v1.0.0
```

---

## Cara Build Lokal
```bash
# Unit test
./gradlew testDebugUnitTest

# Debug APK
./gradlew assembleDebug

# Release APK (dengan versi kustom)
./gradlew assembleRelease -PversionName=1.0.0 -PversionCode=10000 -PallowDebugSigningFallback=true
```

## Tips Pemakaian di ESP32-WROOM-32E
1. Sambungkan ESP32 ke HP Android menggunakan kabel **USB OTG** (yang mendukung transfer data, bukan kabel *charging-only*).
2. Jika dialog izin USB Android muncul, tekan **OK**.
3. Unduh file firmware `.bin` di tab **Firmware**:
   - **Merged binary** (gabungan bootloader + partitions + app) → offset `0x0`.
   - **App firmware saja** (hasil compile Arduino/ESP-IDF) → offset `0x10000`.
4. Kembali ke tab **Flasher**, centang firmware yang ingin di-install, lalu tekan **Install Firmware** atau **Erase Flash**.
5. **Catatan Auto-Reset**: Jika board clone ESP32 gagal masuk bootloader otomatis, tahan tombol **`BOOT` (IO0)** saat menekan **Install Firmware / Erase Flash**, lalu lepaskan setelah log menampilkan `Terhubung ke ESP32 ROM bootloader!`.
