# ESP32 Flasher Android (Kotlin + Jetpack Compose)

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

## Cara Build APK
Pastikan Android SDK (API 35) dan JDK 17/21 sudah terpasang, lalu jalankan dari folder proyek:

```bash
gradle assembleDebug
```

Hasil APK berada di:
`app/build/outputs/apk/debug/app-debug.apk`

Untuk menjalankan unit test protokol & repository:
```bash
gradle testDebugUnitTest
```

## Tips Pemakaian di ESP32-WROOM-32E
1. Sambungkan ESP32 ke HP Android menggunakan kabel **USB OTG** (yang mendukung transfer data, bukan kabel *charging-only*).
2. Jika dialog izin USB Android muncul, tekan **OK**.
3. Unduh file firmware `.bin` di tab **Firmware**:
   - Jika menggunakan **merged binary** (gabungan bootloader + partitions + app), gunakan offset `0x0`.
   - Jika hanya file aplikasi hasil compile Arduino/ESP-IDF (`firmware.bin`), biasanya menggunakan offset `0x10000` (pastikan bootloader & partition table sudah pernah di-flash sebelumnya).
4. Kembali ke tab **Flasher**, centang firmware yang ingin di-install, lalu tekan **Install Firmware** atau **Erase Flash**.
5. **Catatan Auto-Reset**: Sebagian board clone ESP32 tidak memiliki kapasitor di pin `EN` sehingga gagal masuk mode bootloader otomatis. Jika muncul error sync, **tahan tombol `BOOT` (IO0)** di board ESP32 saat menekan **Install Firmware / Erase Flash**, lalu lepaskan setelah log menampilkan `Terhubung ke ESP32 ROM bootloader!`.
