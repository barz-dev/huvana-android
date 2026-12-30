# Huvana — Android

Source code aplikasi Android Huvana: Al-Qur'an digital untuk membaca dengan tenang, mendengarkan murottal, dan menjaga ritme mengaji.

Huvana adalah aplikasi native Android (Kotlin + Jetpack Compose) yang dikembangkan dari basis kode Quriva (MIT) dengan identitas baru: logo masjid & bulan sabit (2 warna), 10 gaya visual, hub Belajar (fiqih, iqra, hadis, kisah nabi), Mode Lirik ala pemutar musik, dan 8 widget beranda.

## Status

| Komponen | Status |
|---|---|
| Repo ini | Source code saja — **tidak ada release di sini** |
| APK + AAB | Dirilis di repo utama [barz-dev/Huvana](https://github.com/barz-dev/Huvana/releases) |
| CI | Build otomatis (APK + AAB) di setiap push, hasil sebagai artifact GitHub Actions |

## Fitur

### Pembaruan besar v0.9.0

- **Logo baru: masjid & bulan sabit** — menggantikan maskot chibi; siluet masjid (kubah, dua menara, pintu gerbang) dipeluk bulan sabit dengan bintang, dua warna (tinta & amber), lengkap dengan ikon launcher adaptif, monokrom, ikon statusbar vektor, dan artwork onboarding
- **Hub Belajar (baru)**: tab dock baru "Belajar" berisi panduan **Fiqih** (7 bab: thaharah/wudu/tayamum/mandi wajib, shalat & 13 rukun & niat & rawatib, puasa, zakat, haji & umrah, jenazah — langkah bernomor), **Iqra** (28 huruf hijaiyah, harakat & tanda baca, 6 tahapan belajar, kata latihan), **Hadis** (42 Arbain Nawawi lengkap), dan **Kisah 25 Nabi** — semuanya offline, tanpa iklan
- **Navigasi 6 tab**: dock kini berisi Beranda, Cari, **Belajar**, Studio, Ibadah, Menu — tetap dengan 5 gaya (pil geser, ikon melebar, titik, tombol tengah, dok mengapung)
- **Perbaikan tombol kembali**: semua tombol "<" / tutup kini otomatis memberi jarak dari status bar (safe area) di 18+ layar
- **Kontak developer di Pengaturan**: WhatsApp, Telegram, TikTok, dan GitHub bisa dibuka langsung dari seksi Tentang Aplikasi
- Katalog "Jelajah Fitur" diperbarui dengan entri panduan fiqih, belajar Iqra, hadis Arbain, dan kisah nabi

### Pembaruan besar v0.8.0

- **Suara klik Tasbih (baru)**: tiap hitungan berbunyi "kling" dengan 6 template bebas lisensi (Kling, Klik, Tak kayu, Ding, Bip, Tetes air), opsi suara sendiri dari file audio apa pun, plus getar bisa dimatikan — berlaku juga di penghitung bacaan doa
- **10 gaya visual (baru)**: Huvana Night, Ivory Dawn, Neo Brutalism, Liquid Glass, Masjid Malam, Sakura, Mushaf Paper, Ocean Vapor, Mono Ink, Terracotta — varian terang & gelap
- **Pilih gaya saat pertama buka (baru)**: layar pemilih gaya tampil sebelum onboarding, pratinjau mini per gaya, bisa dibuka lagi dari Pengaturan
- **5 gaya navigasi dock (baru)**: Pil geser, Ikon melebar, Titik, Tombol tengah (notch), Dok mengapung — plus opsi sembunyi saat gulir dan lencana sisa amalan di ikon Ibadah
- **Alarm adzan layar penuh (baru)**: saat waktu salat masuk, layar menyala dan tampil di atas layar kunci seperti aplikasi jam alarm — adzan diputar penuh via stream alarm, GESER KE ATAS untuk mematikan, tombol uji tersedia, izin full-screen intent di seksi Izin
- **Widget launcher mengikuti gaya**: semua widget (jam lengkap, 7 widget kecil) kini mewarnai teks & latarnya sesuai gaya visual + terang/gelap; layout utama dirapikan (logo mark, chip ibadah, countdown satu baris)
- **Logo & maskot baru (baru)**: "Vana", bulan chibi berpeci — flat 2 warna (tinta & amber), ikon launcher tile amber, ikon bertema Android 13+, ikon statusbar vektor baru, maskot onboarding pose sorak

### Pembaruan besar v0.7.0

- **Navigasi baru**: dock kaca 5 tombol — Beranda, Cari, Studio, Ibadah, Menu — mengambang di semua layar utama, status tab aktif tersinkron, dan state tiap tab tersimpan (pop, kembali, lanjut seperti semula)
- **Ibadah Harian (baru)**: satu pusat untuk salat & kiblat, tasbih, khatam, hafalan, kalender Islam, koleksi islami, Jumat, dan tajwid — plus checklist amalan harian di bagian atas
- **Tasbih Digital (baru)**: penghitung dzikir dengan getar, 5 lafaz dzikir pilihan (Subhanallah, Alhamdulillah, Allahuakbar, Astaghfirullah, Laa ilaaha illallah), target 33/99/100/1000, cincin progres, dan statistik total sepanjang waktu
- **Jelajah Fitur (baru)**: peta lengkap 378 fitur Huvana dalam 20 kategori yang bisa dicari + daftar Huvana Core Identity — semua konten keagamaan selalu menampilkan sumber yang dapat diverifikasi
- **Verse Studio**: Video Lirik kini hadir sebagai "Verse Studio" — studio pembuatan video ayat ala lirik Spotify
- 5 ikon Material baru (rumah, bulan sabit, kisi, tasbih, masjid) dan halaman beranda yang lebih rapi

### Fitur inti

- Baca Al-Qur'an 114 surah dan 30 juz, teks Utsmani + terjemahan Indonesia, offline
- Tajwid berwarna, kata per kata, transliterasi, tafsir (quran.com API v4)
- Murottal per ayat, pilihan qari, latar belakang (Media3 + MediaSession), unduh per surah
- **Mode Lirik**: ayat yang sedang diputar tampil besar dan terang, ayat lain diredupkan, gulir otomatis — ketuk ayat untuk lompat (ala lirik Spotify)
- **Bar pemutar pintar**: tombol favorit (love) dengan animasi pop, siklus kecepatan 0.75x-1.75x, dan sisa waktu timer tidur langsung di bar
- **Favorit audio**: tandai surah favorit dengan hati, filter "Favorit" di daftar surah
- **Lockscreen ala pemutar musik**: metadata per ayat (judul surah:ayat, qari, artwork) tampil di kontrol media layar kunci
- **10 gaya visual**: Huvana Night, Ivory Dawn, Neo Brutalism, Liquid Glass, Masjid Malam, Sakura, Mushaf Paper, Ocean Vapor, Mono Ink, Terracotta — masing-masing punya varian terang & gelap
- **Pengingat kangen**: notifikasi lucu saat aplikasi lama tidak dibuka (12 jam, 1 hari, 2 hari, 3 hari, 1 minggu, 2 minggu — pesan berganti-ganti)
- **Api Semangat**: animasi api 3D di beranda yang warnanya berubah — merah kalau 2 hari tidak buka, abu setelah seminggu
- Kiblat dengan kompas dua mode: akurat saat ponsel mendatar maupun tegak, fallback magnetometer, koreksi deklinasi utara sejati, kalibrasi angka-8
- Timer Ngaji, bookmark, catatan, hafalan, khatam, streak harian
- Jadwal salat offline 29 kota + adzan + pengingat, kalender Islam, doa & dzikir
- **8 widget beranda**: jam lengkap, waktu salat + hitung mundur, tanggal Hijriah, lanjut baca, ayat hari ini, progres khatam, api semangat, dan pintasan cepat
- **Seksi Izin di Pengaturan**: tombol izin notifikasi (langsung + uji notifikasi) dan alarm presisi untuk jadwal salat tepat menit
- Share ayat dengan footer "Download aplikasi Huvana gratis — https://barz.web.id/huvana"
- Cek pembaruan dalam aplikasi ke rilis GitHub repo Huvana
- Onboarding pendek 3 halaman, hanya muncul sekali (penanda ganda: prefs + file, tahan bersih-bersih cache)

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

## Catatan

- Release APK/AAB tidak dibuat di repo ini agar repo tetap bersih berisi source code.
- Basis kode diwarisi dari [Quriva](https://github.com/LT-SYAII/quriva) (MIT) — lihat LICENSE untuk atribusi.
