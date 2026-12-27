# v5.1

- Latih wake word dengan suara sendiri.
- Percakapan lanjutan juga jalan di STT android.

# v5.0

Belum di-compile dan belum diuji di perangkat.

- Chat: lampirkan foto, PDF (5 halaman pertama sebagai gambar), DOCX, ZIP, dan file teks/kode.
- AI bisa membuat file atau ZIP, disimpan lewat tombol Simpan.
- Blok kode dengan tombol SALIN, plus Salin semua.
- Chat otomatis scroll ke bawah; kode tidak dibacakan TTS.
- Fix WA Business dan jeda setelah membuka aplikasi.
- Batas waktu respons AI 300 detik.
- GitHub: AI bisa membaca repo; push file hasil AI lewat tombol dengan konfirmasi.
- Preview HTML dari blok kode atau file ZIP.
- Ikon launcher baru.

# v0.4.0

Belum di-compile dan belum diuji di perangkat.

## Diimplementasikan (kode)
- Wake word lokal Vosk (grammar), download model di Settings.
- Foreground service mikrofon, notifikasi Open / Stop.
- Alur wake -> rekam -> STT -> ThirtyStore -> tool -> TTS -> follow-up.
- Interupsi dengan mengucapkan wake word saat Diomedes berpikir/bicara.
- STT HTTP (OpenRouter / OpenAI-compatible), TTS (Android / OpenRouter / ElevenLabs), model fallback.
- Accessibility: scroll, tap, long press, ketik, back, home, baca layar, konfirmasi aksi sensitif.

## Butuh API key
- ThirtyStore (AI), OpenRouter (STT/TTS), ElevenLabs (opsional).

## Butuh uji di HP
- Akurasi wake word ("diomedes" bukan kata Inggris umum; atur alias), echo speaker,
  gesture di aplikasi lain, batas baterai tiap merek.

## Belum ada
- STT/TTS streaming dan realtime WebSocket (model Inworld realtime), full-duplex.
- Barge-in tanpa wake word, routing Bluetooth khusus.
- Deteksi wake word saat STT "android" sedang merekam.

## Berubah dari v0.3.0
- Standby berbasis SpeechRecognizer diganti Vosk.
- Chip Deepgram/ElevenLabs STT dan Realtime (belum punya adapter) dihapus dari UI.

## 5.2
- Render common Markdown formatting in chat: headings, bold, italic, inline code, strikethrough, lists, and simple pipe tables.
- Preserve fenced code blocks, copy actions, and HTML preview behavior.
