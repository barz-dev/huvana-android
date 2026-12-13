# Huvana — Android

Source code aplikasi Android Huvana: Al-Qur'an digital untuk membaca dengan tenang, mendengarkan murottal, dan menjaga ritme mengaji.

Huvana adalah aplikasi native Android (Kotlin + Jetpack Compose) yang dikembangkan dari basis kode Quriva (MIT) dengan identitas dan pengalaman pengguna baru: palet near-black dan warm ivory dengan aksen amber/gold, onboarding perkenalan, dan arah pembaruan dalam aplikasi ke rilis Huvana.

## Status

| Komponen | Status |
|---|---|
| APK debug (CI otomatis) | Dibangun di setiap push oleh GitHub Actions |
| APK + AAB release | Dibangun otomatis saat tag `v*` di-push, langsung masuk GitHub Release |
| Rilis pertama | v0.1.0 — tahap pengujian awal |

## Fitur

- Baca Al-Qur'an 114 surah dan 30 juz, teks Utsmani + terjemahan Indonesia, offline
- Tajwid berwarna, kata per kata, transliterasi, tafsir (quran.com API v4)
- Murottal per ayat dengan pilihan qari, highlight ayat aktif, latar belakang (Media3 + MediaSession), unduh per surah
- Timer Ngaji (sleep timer), bookmark, catatan, hafalan, khatam, streak harian
- Jadwal salat offline 29 kota + adzan + pengingat, kiblat, kalender Islam, doa & dzikir, widget beranda
- Onboarding saat pertama dibuka (dapat diulang lewat Pengaturan, Panduan Huvana)

## Requirement

- JDK 17
- Android Studio Ladybug (atau lebih baru) / Gradle 9.3.1 via wrapper
- SDK Android compileSdk 36

## Build

```bash
./gradlew :app:assembleDebug      # APK debug
./gradlew :app:assembleRelease    # APK release (debug-signing, side-load)
./gradlew :app:bundleRelease      # AAB release
```

APK debug ada di `app/build/outputs/apk/debug/`, APK release di `app/build/outputs/apk/release/`.

## CI/CD

- `android-build.yml` — build APK debug di setiap push/PR, hasilnya tersedia sebagai artifact `Huvana-debug-apk`.
- `android-release.yml` — saat tag `v*` di-push: build APK + AAB, ganti nama sesuai versi (contoh `Huvana-v0.1.0-android.apk`), buat checksum SHA-256, dan unggah ke GitHub Release.

Rilis awal memakai debug-signing (pendekatan side-load open source, sama seperti basis Quriva). Keystore release resmi menyusul via secret CI — tidak pernah disimpan di repositori.

## Struktur

```
app/src/main/java/com/huvana/app/
  data/     repository, API quran.com, audio player & service, preferences, worker
  model/    model domain
  ui/       scaffold, layar, sheet, komponen, tema
  widget/   provider widget beranda
app/src/main/assets/   data Quran offline, konten Islami, lisensi pihak ketiga
```

## Atribusi

Basis kode: Quriva (LT-SYAII, MIT). Data Quran dan audio: quran.com API v4. Font Arab: Amiri (SIL OFL). Suara adzan: Azan.ogg (CC BY-SA 4.0). Asmaul Husna: asmaul-husna-api (ekel.dev).

## Lisensi

MIT — lihat [LICENSE](LICENSE). Pemberitahuan hak cipta Quriva dipertahankan sesuai ketentuan lisensi asal.
