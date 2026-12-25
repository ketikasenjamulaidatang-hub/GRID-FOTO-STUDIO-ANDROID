# Foto ODC/ODP OPM Test (Android)

Aplikasi Android untuk menyisipkan foto dokumentasi **Tiang (6m/7m/8m/9m), ODC, ODP, dan Port** ke template Excel (`.xlsx`) berumus dengan **perlindungan rumus ketat**, penyesuaian ukuran foto **pas sel (`TwoCellAnchor`)**, pemrosesan **multi-sheet**, profil aset **JSON**, dan ekspor **Audit CSV**.

[![Android Build & Release](../../actions/workflows/android-release.yml/badge.svg)](../../actions/workflows/android-release.yml)
[![Latest Release](https://img.shields.io/github/v/release/OWNER/REPO?include_prereleases&label=Rilis%20Terbaru)](../../releases/latest)

> **Unduh APK Terbaru:** Buka halaman [**Releases → Latest**](../../releases/latest) untuk mengunduh versi APK terbaru secara otomatis setiap ada pembaruan.

---

## Fitur Utama

- **Perlindungan Rumus Excel Ketat** — Membaca struktur dan nilai hasil rumus secara aman, lalu memodifikasi file `.xlsx` langsung di level OOXML sehingga seluruh rumus (`=VLOOKUP`, `=IF`, `=...`) tetap utuh dan diverifikasi sebelum/sesudah penyimpanan.
- **Mode 1 Foto / Kode Header (ODC / ODP / Port)** — Pencocokan aman-batas sehingga induk ODC tidak salah mengambil child `-L1`/`-L2`, dan port `P1` tidak salah mengambil `P10`/`P11`.
- **Mode Multi-Kategori Kolom** — Cocok untuk sheet Tiang (`aksesoris`, `label`, `pondasi`, `full`) maupun kategori kustom.
- **Ambil Langsung dari Google Drive** — Pilih template `.xlsx` maupun arsip foto `.zip` langsung dari Google Drive atau penyimpanan perangkat tanpa izin penyimpanan luas (menggunakan Android Storage Access Framework).
- **Multi-Sheet & Profil JSON Kompatibel** — Mendeteksi otomatis sheet OPM, Tiang, melewati sheet `testcom`, serta mendukung impor/ekspor `profil_aset.json` yang kompatibel dengan versi desktop.
- **Kompresi JPEG Adaptif** — Auto-rotate EXIF, mode `Pas Sel`, `Fit Utuh`, dan `Fill / Crop`, pengaturan Quality %, Max KB, Padding px, DPI Scale, dan laporan **Audit CSV**.
- **Cek Rilis Terbaru Otomatis** — Konfigurasikan repository `owner/repo` GitHub Anda di dalam aplikasi agar notifikasi rilis terbaru langsung muncul di halaman awal saat ada update.

---

## Rilis Otomatis GitHub Actions

Setiap kali ada `push` ke branch `main` atau tag versi baru (`v*`), workflow [`.github/workflows/android-release.yml`](.github/workflows/android-release.yml) akan otomatis:

1. Membangun file APK Android terbaru.
2. Mengunggah APK tersebut ke tab **Releases** sebagai **Latest Release** sehingga langsung muncul di halaman awal repository.
3. Agar badge **Rilis Terbaru** di atas otomatis menampilkan nomor versi Anda, ganti placeholder `OWNER/REPO` pada baris badge README dengan nama GitHub Anda (`username/nama-repo`).

---

## Cara Menggunakan

1. Buka **Foto ODC/ODP OPM Test**.
2. Pilih **Template Excel (.xlsx)** dari perangkat atau tombol **Google Drive**.
3. Pilih **Folder Induk Foto** (atau pilih file **ZIP Foto dari Google Drive**).
4. Sesuaikan sheet aktif, mode pencocokan, dan kompresi jika diperlukan.
5. Tekan **Proses Input Foto (Rumus Aman)**, lalu simpan atau bagikan file `_output_v3.xlsx` (dan `_audit_v3.csv` bila diaktifkan).

---

## Persyaratan Build

- JDK 17+
- Android SDK API 37 (minSdk 24)
- Perintah build: `./gradlew :app:assembleDebug`
