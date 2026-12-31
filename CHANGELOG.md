# v5.95 (tema pixel, tahap 1)

- Ikon launcher: emblem Pegasus.
- Latar chat: gradien pixel, grid tipis, bintang piksel.
- Bubble chat: border bertangga pixel.
- Belum: tab bar, tombol, orb, dan animasi.

# v5.94 (percobaan)

- Script sh/python lewat Termux, wajib konfirmasi "ya", batas 30 detik, log run. Output belum tampil di chat.
- Jawaban terpotong (finish_reason length) dilanjutkan otomatis, maks 3 kali.
- Bubble dihapus untuk jawaban AI; teks lebar.
- Aplikasi perbankan tidak bisa dibuka atau diotomatiskan.
- Belum: suara real-time ala GPT/Claude, output script di chat, konektor universal.

# v5.93

- Pilih model dari halaman chat: daftar diambil dari Base URL + API Key di Settings.
- Upaya (Rendah/Sedang/Tinggi) bisa diubah dari halaman chat.

# v5.92 (percobaan)

- Level berpikir low/medium/high (default high), dikirim sebagai reasoning_effort.
- max_tokens 16000 agar jawaban lebih panjang.
- Mode Jarvis disembunyikan dari Settings.
- Belum: balapan draf cepat, lanjutan otomatis jawaban terpotong, pilih model di halaman chat, premium.

# v5.91

- STT HP id-ID jadi pendengar utama (Vosk dan sherpa tetap ada).
- Nama dicari di beberapa hasil dengar, dengan bias kata Diomedes.

# v5.9

- Bisa dijadikan asisten default (VoiceInteractionService).
- Mode Jarvis hands-free dengan STT HP.

# v5.8 (percobaan)

- Pilihan engine wake word "sherpa" multibahasa; Vosk tetap default.

# v5.7.5

- "Tik Tok" sekarang cocok dengan aplikasi TikTok.
- Reviewer Provider B tidak lagi menimpa jawaban setelah tindakan perangkat.
- AI diminta mencoba ulang tool walau sebelumnya gagal.

# v5.7.4

- Wake word pakai pencocokan mirip bunyi; status menampilkan yang terdengar.
- Termasuk handoff mikrofon dari v5.7.3; percakapan lanjutan di STT android.
- Perintah majemuk, penolakan, dan pertanyaan diteruskan ke AI.
- Core Auto tidak lagi error saat dua provider siap.
- Server AI lokal (127.0.0.1) tidak lagi diblokir.

# Diomedes 5.7 — Autonomous Agent Stage 1

- Added shared AgentRuntime policy for natural-language task planning and final-only responses.
- Strengthened direct-response output filtering to prevent internal review/audit commentary from reaching chat.
- Expanded natural-language device command aliases for common Indonesian phrasing.
- Added bounded agent tool rounds and total tool-call limits to prevent uncontrolled execution loops.
- Added explicit guidance for observe → act → verify flows, safe retries, and confirmation of consequential actions.
- Preserved existing multi-provider Core selection, Hybrid Memory configuration, GitHub tools, web tools, and device actions.

## 5.7.3 - Voice pipeline handoff fix
- Defer Android SpeechRecognizer startup until AudioRecord releases the microphone.
- Apply the same safe handoff to manual Talk while standby is active and automatic wake-word activation.
- Stop any prior system recognizer before switching microphone ownership.
