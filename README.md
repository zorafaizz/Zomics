<div align="center">

<img src="./docs/assets/zomics-logo.jpg" alt="Logo ZoMics" title="Logo ZoMics" width="120" style="border-radius: 24px;" />

# ZoMics

**Pembaca komik, manga, dan webtoon modern untuk Android berbahasa Indonesia — berbasis [Mihon](https://github.com/mihonapp/mihon) (Apache-2.0).**

[![Versi](https://img.shields.io/badge/versi-v1.0.0--beta.1-4F6DF5?style=flat-square)](https://github.com/zorafaizz/Zomics/releases)
[![Rilis GitHub](https://img.shields.io/github/v/release/zorafaizz/Zomics?include_prereleases&label=rilis&color=1F6FEB&style=flat-square)](https://github.com/zorafaizz/Zomics/releases)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-3DDC84?style=flat-square&logo=android&logoColor=white)](https://github.com/zorafaizz/Zomics)
[![Kotlin & Compose](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Lisensi: Apache-2.0](https://img.shields.io/badge/Lisensi-Apache--2.0-0877d2?style=flat-square)](./LICENSE)

[Fitur Utama](#fitur-utama) · [Tangkapan Layar](#tangkapan-layar) · [Cara Instal](#cara-instal) · [Pilihan APK](#pilihan-apk-per-arsitektur) · [Arsitektur](#arsitektur--alur-kerja) · [FAQ](#faq)

</div>

---

## Fitur Utama

- **Bahasa Indonesia Bawaan** — Pada instalasi pertama, seluruh antarmuka, dialog, notifikasi, dan halaman bantuan langsung tampil dalam bahasa Indonesia yang natural (tetap dapat diganti di Pengaturan).
- **Pembaca Fleksibel & Zona Ketuk Kotatsu** — Mendukung mode baca *Halaman*, *Strip Panjang*, serta perender **WebGPU** beserta pengaturan grid zona ketuk kustom **3×3** ala Kotatsu.
- **ZoMics-Lock (Mode Alter & Umpan)** — Meminta pengaturan password utama dan password umpan saat pertama kali membuka aplikasi (atau setiap kali dibuka bila dilewati dan belum diisi). Keduanya hanya disimpan secara lokal sebagai hash ber-salt (`PBKDF2WithHmacSHA256`), tidak pernah dicatat ke log maupun masuk file cadangan.
- **Auto Backup Telegram** — Mendukung pencadangan otomatis `.tachibk` langsung ke Telegram lewat **Lainnya → Pengaturan → Data dan penyimpanan → Auto Backup Telegram** dengan enkripsi Android Keystore dan AES-GCM opsional untuk token.
- **Unduhan Adaptif, Hemat Ruang, & Diagnostik** — Paralel adaptif per sumber, resume unduhan parsial, retry dengan backoff, pencegahan cerdas dan rencana cadangan HTTP 429, opsi hemat ruang (CBZ + kompresi gambar opsional), serta halaman **Diagnostik** dengan tes kecepatan, grafik hasil uji, dan profil **Hemat / Seimbang / Ngebut**.
- **Cadangan Bypass Cloudflare via FlareSolverr** — Bypass WebView bawaan tetap menjadi jalur utama, sementara FlareSolverr bertindak sebagai cadangan opsional lewat **Pengaturan → Lanjutan → FlareSolverr** (mendukung endpoint publik terbuka `https://bypass.itsfaiz.my.id/v1` dengan antrean FIFO berurutan maupun server privat ber-API Key/CF-Access, tombol **Tes Koneksi**, serta sinkronisasi User-Agent per host).
- **Halaman Bantuan Offline & Tentang Ringkas** — Panduan penggunaan, FAQ, backup/restore, manajemen unduhan, dan *troubleshooting* tersedia penuh tanpa koneksi internet.
- **Privasi Bersih Tanpa Telemetri** — Pelaporan telemetri dan analitik ke pihak ketiga dimatikan permanen, serta bebas dari tautan donasi maupun pelacak bawaan yang tidak diperlukan.
- **Repositori Ekstensi Mandiri** — Tidak menyertakan repositori ekstensi bawaan; pengguna menambahkan repositori ekstensi pilihan sendiri secara sadar melalui menu **Jelajah → Ekstensi**.
- **Pencadangan Lokal `.tachibk`** — Mendukung ekspor dan pemulihan pustaka, kategori, riwayat baca, status pelacak, dan pengaturan secara aman untuk pindah perangkat atau pembaruan bersih.

---

## Tangkapan Layar

| Bantuan Offline | Tentang Aplikasi | Setup Awal ZoMics-Lock | ZoMics-Lock Aktif |
| :---: | :---: | :---: | :---: |
| <img src="./docs/screenshots/bantuan.png" alt="Halaman Bantuan" width="180"/> | <img src="./docs/screenshots/tentang.png" alt="Halaman Tentang" width="180"/> | <img src="./docs/screenshots/zomicslock-dialog.png" alt="Dialog Pengaturan Password ZoMics-Lock" width="180"/> | <img src="./docs/screenshots/zomicslock-unlocked.png" alt="ZoMics-Lock Mode Alter Aktif" width="180"/> |

| Diagnostik Unduhan | Pengaturan FlareSolverr |
| :---: | :---: |
| <img src="./docs/screenshots/diagnostik.png" alt="Halaman Diagnostik" width="210"/> | <img src="./docs/screenshots/flaresolverr.png" alt="Pengaturan FlareSolverr" width="210"/> |

---

## Cara Instal

1. Buka halaman [**GitHub Releases**](https://github.com/zorafaizz/Zomics/releases) dan unduh APK sesuai arsitektur prosesor HP kamu (lihat tabel di bawah).
2. *(Disarankan)* Verifikasi integritas file APK dengan berkas checksum `SHA256SUMS.txt` yang disertakan pada setiap rilis:
   ```bash
   sha256sum -c SHA256SUMS.txt
   ```
3. Buka file `.apk` di Android, lalu izinkan pemasangan aplikasi dari sumber tidak dikenal jika diminta.
4. Ikuti panduan awal (*onboarding*) untuk memilih folder penyimpanan khusus ZoMics.
5. Tambahkan repositori ekstensi pilihanmu sendiri lewat **Jelajah → Ekstensi → Repositori ekstensi**, atau langsung letakkan komik lokal di `<folder penyimpanan>/local/`.

> **Catatan Migrasi dari Mihon / Build Lama:** ZoMics memakai `applicationId` tersendiri (`id.my.itsfaiz.zomics`) agar tidak menimpa aplikasi lama. Buat cadangan `.tachibk` di aplikasi lama, lalu pulihkan melalui **Lainnya → Data dan penyimpanan → Pulihkan cadangan**.

---

## Pilihan APK per Arsitektur

| Varian APK | Arsitektur / ABI | Perangkat yang Cocok | Catatan |
| :--- | :--- | :--- | :--- |
| `app-arm64-v8a-release.apk` | `arm64-v8a` (64-bit ARM) | **Hampir semua HP Android modern** (contoh: POCO X6 Pro, Samsung S/A seri baru, Pixel, Xiaomi/Redmi keluaran 2018+) | **Paling direkomendasikan** — ukuran paling ringkas dan performa optimal |
| `app-armeabi-v7a-release.apk` | `armeabi-v7a` (32-bit ARM) | HP Android lawas dengan OS 32-bit | Hanya untuk perangkat lama non-64-bit |
| `app-x86_64-release.apk` | `x86_64` | Emulator Android PC (x86_64) & Chromebook 64-bit | Khusus perangkat/emulator x86_64 |
| `app-x86-release.apk` | `x86` | Emulator Android 32-bit lawas | Jarang dibutuhkan di perangkat fisik |
| `app-universal-release.apk` | Semua ABI | Jika ragu memilih arsitektur | Ukuran jauh lebih besar karena memuat seluruh pustaka ABI |

<details>
<summary>Cara mengecek arsitektur HP lewat Termux / ADB & detail penandatanganan rilis</summary>

- Menggunakan ADB dari PC:
  ```bash
  adb shell getprop ro.product.cpu.abi
  ```
  Jika hasilnya `arm64-v8a`, unduh varian `app-arm64-v8a-release.apk`.
- Seluruh APK rilis ditandatangani langsung di lingkungan build pribadi pengembang (Android Release Keystore `CN=Zora, OU=ZoMics`) — keystore tidak pernah diunggah ke repositori mana pun.
- Pembaruan dalam aplikasi (*in-app updater*) akan diaktifkan setelah rilis publik pertama tersedia di `zorafaizz/Zomics`.

</details>

---

## Arsitektur & Alur Kerja

```mermaid
flowchart TD
    UI["Antarmuka Jetpack Compose (Material 3 · Bahasa Indonesia)"] --> Nav["Navigasi & Layar Fitur (Pustaka, Pembaca, Bantuan, Pengaturan)"]
    Nav --> Reader["Pembaca Komik (Pager · Strip Panjang · WebGPU · Tap Zone 3x3)"]
    Nav --> Security["ZoMics-Lock Manager (Mode Utama / Alter / Umpan)"]
    Security --> Hasher["PBKDF2WithHmacSHA256 + 16-Byte Random Salt"]
    Hasher --> LocalState["appStateKey Preferences (Tidak Masuk Backup/Log)"]
    Nav --> Domain["Domain & Repository Layer"]
    Domain --> Data["Data Layer (SQLDelight · Backup .tachibk · Unduhan)"]
    Domain --> Ext["Source API & Ekstensi Eksternal (eu.kanade.tachiyomi.*)"]
```

<details>
<summary>Detail mekanisme keamanan ZoMics-Lock & kompatibilitas backup</summary>

1. **Prompt awal & tanpa kode bawaan:** Instalasi baru tidak membawa kata kunci bawaan dan meminta pengguna mengatur password utama serta password umpan di awal pembukaan aplikasi.
2. **Validasi wajib:** Kata kunci utama dan umpan wajib terisi dan berbeda satu sama lain.
3. **Penyimpanan hash ber-salt:** Hanya hash `v1:<salt_b64>:<hash_b64>` yang disimpan di `Preference.appStateKey(...)`, sehingga `PreferenceBackupCreator` mengecualikan kunci tersebut bahkan ketika opsi preferensi privat dicentang.
4. **Pemulihan aman lintas perangkat:** Ketika file `.tachibk` dipulihkan ke HP baru yang belum memiliki hash ZoMics-Lock lokal, aplikasi tidak akan mengunci pengguna di luar pustakanya (`isActive()` memerlukan hash aktif terkonfigurasi).

</details>

---

## FAQ

<details>
<summary>Apakah file chapter yang sudah diunduh ikut masuk ke cadangan .tachibk?</summary>

Tidak. Berkas `.tachibk` mencadangkan daftar komik pustaka, kategori, riwayat baca, progres chapter, pengaturan, dan daftar repositori ekstensi. File gambar/CBZ unduhan tidak dimasukkan agar ukuran file cadangan tetap ringan.

</details>

<details>
<summary>Mengapa tidak ada repositori ekstensi yang otomatis terpasang?</summary>

Untuk menjaga kebersihan distribusi kode sumber terbuka dan memberi kontrol penuh kepada pengguna, ZoMics tidak menanamkan repositori ekstensi apa pun secara bawaan. Kamu dapat menambahkan repositori ekstensi sendiri di **Jelajah → Ekstensi → Repositori ekstensi**. Jika kamu memperbarui dari versi lama yang sudah memiliki repositori buatanmu sendiri, repositori tersebut tidak akan dihapus.

</details>

<details>
<summary>Bagaimana cara membuka ZoMics-Lock?</summary>

Ketik password utama yang sudah kamu atur ke dalam kolom pencarian pada halaman **Pustaka** untuk beralih ke mode alter, dan ketuk tombol **Kunci** pada bilah atas untuk menguncinya kembali.

</details>

<details>
<summary>Apakah data ekstensi dari Mihon tetap kompatibel?</summary>

Ya. API ekstensi (`eu.kanade.tachiyomi.*`) dipertahankan tanpa diubah sehingga ekstensi yang kompatibel dengan Mihon tetap berjalan normal.

</details>

---

## Pengembang & Kredit

- **Pengembang ZoMics:** Zora ([GitHub](https://github.com/zorafaizz) · [Situs Web](https://itsfaiz.my.id) · [Telegram](https://t.me/zorafaiz))
- **Kredit Proyek Induk:** Aplikasi ini **berbasis [Mihon](https://github.com/mihonapp/mihon)** (Apache-2.0) beserta proyek pendahulunya Tachiyomi dan seluruh kontributor open-source terkait.

---

## Penafian & Lisensi

Pengembang aplikasi ini tidak memiliki afiliasi dengan penyedia konten mana pun, dan aplikasi ini tidak menghosting atau mendistribusikan konten komik apa pun.

Dilindungi di bawah [**Apache License, Version 2.0**](./LICENSE). Berkas [`LICENSE`](./LICENSE) asli dari proyek induk dipertahankan sepenuhnya.
