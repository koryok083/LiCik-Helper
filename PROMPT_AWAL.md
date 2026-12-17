# PROMPT_AWAL.md — kalimat pembuka sesi agen baru (salin-tempel)

Pilih sesuai jenis agen. Ganti bagian [TUGAS] dengan permintaan Anda, atau hapus untuk memakai TODO teratas.

## A. Agen berbasis kode (Claude Code, Codex, Cursor, dll.) — bisa membuka zip/folder

```
Proyek LiCik-Helper ada di zip terlampir. Ekstrak, baca AGENTS.md lalu MAP.md saja.
Jangan scan direktori. Kerjakan: [TUGAS] (jika kosong: TODO teratas di HANDOFF.md).
Setelah selesai: perbarui MAP.md, HANDOFF.md, CHANGELOG.md, jalankan
bash scripts/check-map.sh lalu bash scripts/make-zip.sh, dan kirim zip terbaru.
```

## B. Agen chat tanpa akses file (Gemini, ChatGPT web, dll.)

Persiapan di komputer/terminal Anda: `bash scripts/make-context.sh` → hasilnya `dist/KONTEKS.md`.
Unggah `dist/KONTEKS.md` ke chat (atau tempel isinya jika tidak bisa mengunggah).

```
Terlampir KONTEKS.md proyek Android "LiCik-Helper" (isi AGENTS.md + MAP.md + HANDOFF.md).
Kamu tidak punya akses file, jadi ikuti aturan ini:
1. Jangan minta saya mengirim seluruh proyek. Lihat tabel "Tugas → file" di MAP.md,
   lalu minta saya menempel HANYA file yang kamu perlukan untuk tugas ini.
2. Tugas: [TUGAS] (jika kosong: TODO teratas di HANDOFF.md).
3. Keluarkan SETIAP file yang kamu ubah atau buat dalam isi LENGKAP (bukan potongan/diff),
   persis dengan format ini, tanpa teks lain di dalam blok:
=== FILE: path/relatif/dari/root/file.kt ===
(isi file lengkap)
=== END ===
   Untuk menghapus file: isi blok hanya kata DELETE.
4. Selalu sertakan juga blok versi baru untuk MAP.md (jika ada file/API berubah),
   HANDOFF.md (Status + Riwayat), dan CHANGELOG.md (bagian Belum dirilis).
5. Jangan mengklaim kode sudah dikompilasi atau lolos test.
6. Tulis penjelasan singkat dalam bahasa Indonesia di luar blok.
```

Setelah agen membalas, simpan seluruh balasannya ke `balasan.txt`, lalu:

```
python3 scripts/apply-blocks.py balasan.txt --dry-run   # cek dulu
python3 scripts/apply-blocks.py balasan.txt             # terapkan
bash scripts/check-map.sh && bash scripts/make-zip.sh   # zip terbaru
```

Agen chat tidak bisa membuat zip; zip dibuat oleh Anda lewat langkah terakhir di atas.
