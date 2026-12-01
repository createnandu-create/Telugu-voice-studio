# Telugu teaser listening test

[Srinivas teaser](Srinivas-teaser.mp3) uses the released Hima Nano INT8 weights and the Android application's Java renderer on Linux. The opening script is “ల్యాప్‌టాప్ లేదు. పీసీ లేదు.” The full master is 12.33 seconds, mono at 44.1 kHz. FFmpeg measured the decoded MP3 at −14.0 LUFS and −1.1 dBTP.

The unmodified Hima model at rate 1 produced “అ లేదు” in the local Telugu recognizer for the joined prompt “ల్యాప్టాప్ లేదు.” Giving the acoustic tokenizer “ల్యాప్ టాప్ లేదు.” produced “ల్యాప్ టాప్ లేదు”. The app preserves the editor text. With the optional local pronunciation pack installed, it checks complete candidate takes, including clause-end processing. The two clauses were checked individually with Srinivas, Karthik, Bhavana, Lakshmi, Sravani and Pranay. Transcription varies in spacing and short versus long vowel marks. Listening remains necessary for judging delivery.

[OpenVoice pronunciation check](OpenVoice-pronunciation-check.wav) is a synthetic test of the same opening. Venkatesh supplied the pronunciation and the bundled Padmavathi test clip supplied the target tone. The local recognizer decoded both words after conversion. Source and output contained 42,074 samples each at 22.05 kHz. A separate native Hima cloning test used synthetic Srinivas speech as enrollment and also produced both phrases. No personal enrollment recording or uploaded reference audio is included.

These host checks cover intelligibility on a short opening. They do not measure personal voice similarity, residual room echo or performance on the Nothing Phone (1).
