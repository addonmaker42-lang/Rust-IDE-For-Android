# Rust IDE untuk Android

IDE Rust ringan berbasis **Kotlin + Jetpack Compose (Material 3)**. Menulis kode di ponsel, lalu
menjalankan, menguji, memformat, dan menganalisisnya dengan toolchain Rust resmi.

## Fitur

- Editor dengan syntax highlighting Rust (keyword, tipe, makro, lifetime, string/raw string,
  komentar bersarang, atribut), nomor baris, dan sorotan baris error.
- Auto-indent, auto-pair `() [] {} ""`, overtype, hapus pasangan, dedent `}`, undo/redo bergrup.
- Bilah simbol di atas keyboard (`{ } -> => :: & ' | #[ ]` dll.) dan pintasan keyboard fisik
  (Tab, Ctrl+Z, Ctrl+Y, Ctrl+Enter).
- Banyak proyek, banyak berkas (`mod nama;` ke `nama.rs` atau `nama/mod.rs`), tab, simpan otomatis.
- Jalankan, Tes (`cargo test`), Clippy, dan Format (rustfmt). Pilihan channel stable/beta/nightly,
  edisi 2015/2018/2021/2024, mode debug/release.
- Konsol berwarna; lokasi error (`--> src/foo.rs:12:5`) dan panic bisa diketuk untuk melompat ke baris.

## Cara kerja build

Rust tidak bisa dikompilasi langsung oleh aplikasi Android biasa (Android 10+ melarang eksekusi
biner dari penyimpanan aplikasi). Karena itu build dijalankan di **Rust Playground**
(`play.rust-lang.org`) lewat antarmuka `RustToolchain`:

1. `ModuleBundler` menggabungkan proyek multi-berkas menjadi satu berkas dan mencatat asal tiap baris.
2. `PlaygroundToolchain` mengirimnya ke endpoint `/execute`, `/clippy`, atau `/format`.
3. `ConsoleParser` memetakan lokasi error kembali ke berkas asli.

Konsekuensinya: perlu internet, hanya crate yang tersedia di Playground (100 crate teratas) yang bisa
di-`use`, dan ada batas waktu/memori dari server. Untuk backend lain (server build sendiri,
Termux lewat `RUN_COMMAND`), implementasikan `RustToolchain` dan ganti satu baris di `IdeViewModel`.

Catatan: angka gutter pada potongan kode di pesan error mengikuti kode gabungan; baris `-->`
sudah dipetakan ke berkas dan nomor baris yang benar.

## Backend lokal: Termux

Selain Playground, build bisa dijalankan **di ponsel sendiri** lewat Termux (`cargo` asli, dependensi
crate lewat `Cargo.toml`, tanpa batas 100 crate Playground).

1. Pasang Termux dari F-Droid atau GitHub (versi Play Store sudah usang dan tidak didukung).
2. Di Termux, jalankan sekali, lalu tutup paksa dan buka lagi Termux:
   `echo 'allow-external-apps=true' >> ~/.termux/termux.properties`
3. Di Rust IDE: Menu, Pengaturan, pilih **Termux (lokal)**, ketuk **Beri izin** (izin
   "Run commands in Termux environment"), lalu **Pasang Rust** (menjalankan `pkg install rust` di sesi Termux).
4. Ketuk Jalankan. Proyek dikirim ke `~/rustide/<proyek>` di Termux dan dijalankan dengan `cargo run`,
   `cargo test`, atau `cargo clippy`. Edit `Cargo.toml` di editor untuk menambah dependensi.

Catatan: izin RUN_COMMAND hanya muncul jika Termux sudah terpasang *sebelum* Rust IDE; jika urutannya
terbalik, pasang ulang Rust IDE. Output dari Termux dipotong sekitar 100 KB, ukuran proyek maksimal sekitar
120 KB setelah dikompresi, dan build yang sedang berjalan di Termux tidak bisa dibatalkan dari aplikasi.
Clippy dan rustfmt hanya tersedia bila paketnya ada di instalasi Termux Anda.

## Build di GitHub Actions

Setiap push ke `main` menjalankan unit test dan membangun APK. Push tag `v*` (mis. `v1.1.0`) juga
menerbitkan **Release** berisi APK dan zip kode sumber. Tanpa GitHub Secrets (`KEYSTORE_B64`,
`KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) APK ditandatangani kunci debug, sehingga pembaruan antar
rilis mengharuskan uninstall dulu; isi keempat secret itu agar semua rilis memakai kunci yang sama.

## Membuka proyek

1. Buka folder ini di Android Studio (Koala atau lebih baru, JDK 17).
2. Biarkan Gradle sync (Gradle wrapper 8.9 sudah disertakan).
3. Jalankan konfigurasi `app` di perangkat/emulator (minSdk 26).

Versi dependensi (AGP 8.6.1, Kotlin 2.0.20, Compose BOM 2024.09.00) boleh dinaikkan lewat
`build.gradle.kts` dan `app/build.gradle.kts`.

## Struktur

```
app/src/main/java/com/rustide/android/
  core/   RustLexer, ModuleBundler, ConsoleParser, AutoEdit, TermuxScript   (murni Kotlin, ada unit test)
  data/   RustToolchain (Playground, Termux), TermuxBridge, ProjectRepository, SettingsStore, Templates
  ui/     IdeViewModel, EditorDocument, IdeScreen, CodeEditor, ConsolePanel, SymbolBar, dialog
  ui/theme/ Theme (palet sintaks gelap/terang)
```

## Pengujian

`./gradlew test` menjalankan 40 unit test untuk lexer, bundler, parser konsol, auto-edit, dan pembuat skrip Termux.

## Pengembangan lanjutan

- Pencarian/ganti teks, rename berkas, dan pencocokan kurung.
- Backend lokal (Termux) atau server build sendiri agar bisa offline dan memakai crate apa pun.
- Integrasi rust-analyzer lewat LSP untuk autocomplete dan diagnostik langsung.
