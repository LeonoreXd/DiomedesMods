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
