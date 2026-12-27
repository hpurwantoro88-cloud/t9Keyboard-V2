#!/usr/bin/env python3
"""
Reusable N-gram (bigram + trigram) corpus extractor and bootstrap builder for OpenT9.

Modes:
  1. Bootstrap general conversational trigrams (and complementary bigrams) into TSVs:
       python3 tools/dawg_compiler/expand_ngram_corpus.py --bootstrap
  2. Ingest an external plain-text corpus (e.g. open-licensed subtitles/articles):
       python3 tools/dawg_compiler/expand_ngram_corpus.py --lang EN --corpus path/to/corpus.txt \
           --bigrams-out tools/dawg_compiler/en_bigrams_ext.tsv \
           --trigrams-out tools/dawg_compiler/en_trigrams_ext.tsv --min-count 3

Note: Bootstrap phrases are general conversational patterns, strictly independent from
native_tests/data/eval_*_sentences.txt held-out evaluation sets.
"""
from __future__ import annotations

import argparse
import collections
import pathlib
import re
from typing import Iterable

TOKEN_RE = re.compile(r"[A-Za-z][A-Za-z'\-]*[A-Za-z]|[A-Za-z]")
SENT_SPLIT_RE = re.compile(r"[.!?\n;]+")

# General conversational English 3+ word expressions (strictly independent of eval sets)
EN_BOOTSTRAP_PHRASES: list[tuple[str, float]] = [
    ("thank you so much", 5000),
    ("thank you very much", 4800),
    ("thank you for your help", 3600),
    ("thank you for letting me know", 2600),
    ("thanks for your help", 3200),
    ("thanks for letting me know", 2800),
    ("thanks for the update", 2400),
    ("i am on my way", 4200),
    ("i'm on my way", 4200),
    ("on my way home", 3200),
    ("on my way to work", 2800),
    ("on my way to the office", 2200),
    ("i will be there soon", 3200),
    ("i'll be there soon", 3200),
    ("be right back", 2800),
    ("let me know when you arrive", 2800),
    ("let me know if you need anything", 3000),
    ("please let me know", 3800),
    ("how are you doing", 4200),
    ("how are you today", 3600),
    ("what are you doing", 3600),
    ("what do you think", 3800),
    ("what do you mean", 3400),
    ("what time is the meeting", 3000),
    ("what time should we meet", 2600),
    ("where are you now", 3000),
    ("have a great day", 3800),
    ("have a nice day", 3600),
    ("have a good night", 3000),
    ("have a safe trip", 3000),
    ("have a good weekend", 2800),
    ("see you tomorrow morning", 3200),
    ("see you next week", 3400),
    ("see you later today", 2600),
    ("see you soon", 3400),
    ("good morning everyone", 3000),
    ("good morning team", 2600),
    ("talk to you later", 3600),
    ("talk to you soon", 3000),
    ("get back to you", 2800),
    ("i will get back to you", 2400),
    ("looking forward to hearing from you", 2800),
    ("looking forward to it", 2800),
    ("looking forward to seeing you", 2600),
    ("nice to meet you", 3800),
    ("good to see you", 3000),
    ("sorry for the delay", 3200),
    ("sorry for the late reply", 3000),
    ("sorry to bother you", 2600),
    ("no problem at all", 3200),
    ("don't worry about it", 3600),
    ("do not worry about it", 3000),
    ("take care of yourself", 2800),
    ("as soon as possible", 4500),
    ("at the same time", 3400),
    ("at the end of the day", 3200),
    ("by the end of the week", 2600),
    ("in the middle of", 2600),
    ("out of the office", 2800),
    ("one of the best", 2800),
    ("a lot of people", 2600),
    ("a lot of time", 2600),
    ("a bit of time", 2200),
    ("most of the time", 2600),
    ("some of the time", 2000),
    ("all of the time", 2400),
    ("for the first time", 2600),
    ("for a long time", 2600),
    ("it is going to be", 3000),
    ("going to be great", 2400),
    ("i would like to", 3800),
    ("i'd like to confirm", 2600),
    ("i want to make sure", 3200),
    ("i need to go", 3000),
    ("i need to finish", 2600),
    ("i have to go", 3200),
    ("i think we should", 3000),
    ("i think it is", 3000),
    ("do you want to", 3800),
    ("would you like to", 3600),
    ("can you send me", 3400),
    ("could you please send", 3000),
    ("please send me the", 2600),
    ("please check your email", 2800),
    ("just wanted to check", 2600),
    ("just a quick reminder", 2600),
    ("happy birthday to you", 3200),
    ("you are welcome", 3400),
    ("you're very welcome", 2600),
    ("i agree with you", 3000),
    ("makes a lot of sense", 2600),
    ("sounds good to me", 3400),
    ("that works for me", 3200),
    ("right now i am", 2400),
    ("when you have time", 2800),
    ("if you have any questions", 3000),
    ("please feel free to", 2800),
    ("feel free to ask", 2600),
    ("will be ready soon", 2200),
    ("up to you", 2800),
    ("it's up to you", 2600),
    ("going to the store", 2400),
    ("going to the airport", 2200),
    ("back to the office", 2400),
    ("take a short break", 2200),
    ("drink plenty of water", 2200),
    ("wait a few minutes", 2600),
    ("give me a call", 3000),
    ("give me a second", 2800),
    ("call me back later", 2600),
    ("text me when you", 2600),
    ("send me a message", 2600),
    ("let's grab some lunch", 2400),
    ("let's grab some coffee", 2400),
    ("ready to go home", 2400),
    ("did you get my", 2600),
    ("haven't heard from you", 2200),
    ("have not seen you", 2000),
    ("hope you are doing well", 3400),
    ("hope to see you soon", 3000),
    ("hope everything goes well", 2600),
    ("wish you all the best", 2800),
    ("all the best", 2800),
    ("thanks in advance", 3200),
    ("yes we're ready", 2800),
    ("no we're not sure", 2200),
    ("that's a great idea", 3000),
    ("that's a good point", 2600),
    ("i don't think so", 3400),
    ("i don't know yet", 3400),
    ("i didn't know that", 2800),
    ("i can't wait to", 3000),
    ("we're going to start", 2600),
    ("we'll see what happens", 2400),
    ("you're going to love", 2200),
    ("keep up the good work", 2800),
    ("good luck with your", 2800),
    ("enjoy your meal", 2600),
    ("enjoy the rest of", 2200),
    ("by the way", 3600),
    ("for example we can", 2200),
    ("on the other hand", 2800),
    ("in the meantime", 2400),
    ("as a matter of fact", 2200),
    ("in front of the", 2600),
    ("next to the", 2400),
    ("need a little help", 2200),
    ("try again later", 2600),
    ("check it out", 2800),
    ("figure it out", 2600),
    ("work it out", 2200),
    ("turn off the lights", 2200),
    ("turn on the light", 2000),
    ("close the door please", 2000),
    ("open the file", 2200),
    ("save the document", 2000),
    ("restart your phone", 2200),
    ("battery is running low", 2200),
    ("internet connection is slow", 2000),
]

# General conversational Indonesian 3+ word expressions (strictly independent of eval sets)
ID_BOOTSTRAP_PHRASES: list[tuple[str, float]] = [
    ("selamat pagi semua", 4200),
    ("selamat siang pak", 3200),
    ("selamat siang bu", 3200),
    ("selamat sore semua", 3000),
    ("selamat malam semua", 3400),
    ("selamat ulang tahun", 3800),
    ("selamat jalan hati-hati", 2600),
    ("terima kasih banyak", 5200),
    ("terima kasih atas bantuannya", 3600),
    ("terima kasih atas informasinya", 3200),
    ("terima kasih sudah menunggu", 2800),
    ("terima kasih sudah membantu", 2800),
    ("sama sama ya", 3200),
    ("mohon maaf atas keterlambatannya", 3200),
    ("mohon maaf mengganggu", 3000),
    ("maaf baru balas pesan", 3200),
    ("maaf saya telat", 2800),
    ("tidak ada masalah", 3600),
    ("tidak apa apa", 3800),
    ("gak apa apa", 3200),
    ("apa kabar hari ini", 3600),
    ("baik baik saja", 3400),
    ("sampai jumpa besok", 3800),
    ("sampai jumpa lagi", 3600),
    ("sampai ketemu besok", 3400),
    ("sampai ketemu lagi", 3200),
    ("hati hati di jalan", 4400),
    ("saya sedang dalam perjalanan", 3600),
    ("aku lagi di jalan", 3600),
    ("lagi di jalan pulang", 3200),
    ("bentar lagi sampai", 3400),
    ("sebentar lagi sampai", 3400),
    ("kalau sudah sampai kabari", 3200),
    ("jangan lupa makan", 3400),
    ("jangan lupa minum air", 2800),
    ("jangan lupa istirahat", 3200),
    ("jangan lupa bawa", 2800),
    ("jangan lupa kirim", 2800),
    ("boleh minta tolong", 3400),
    ("bisa tolong kirim", 3000),
    ("tolong kirimkan ke", 2800),
    ("tolong cek dulu", 2800),
    ("nanti saya kabari", 3600),
    ("nanti aku kabari", 3200),
    ("nanti malam jadi", 2800),
    ("besok pagi kita", 3000),
    ("hari ini ada jadwal", 2800),
    ("minggu depan kita", 2800),
    ("bulan depan akan", 2600),
    ("saya mau pesan", 3000),
    ("saya ingin bertanya", 3200),
    ("saya akan segera", 2800),
    ("saya tidak tahu", 3800),
    ("saya belum sempat", 2800),
    ("saya sudah sampai", 3600),
    ("saya sudah selesai", 3200),
    ("saya sudah kirim", 3400),
    ("aku belum tahu", 3000),
    ("aku sudah makan", 3000),
    ("aku mau tidur", 2800),
    ("kita ketemu di", 3200),
    ("kita mulai sekarang", 2800),
    ("kita tunggu sebentar", 3000),
    ("sudah makan belum", 3400),
    ("belum sempat baca", 2600),
    ("belum bisa dipastikan", 2600),
    ("kalau tidak salah", 3200),
    ("kalau ada waktu", 3200),
    ("kalau ada pertanyaan", 3000),
    ("jika ada kendala", 2800),
    ("di rumah sakit", 2600),
    ("di luar kota", 2800),
    ("di kantor pusat", 2600),
    ("ke arah selatan", 2200),
    ("dari kemarin malam", 2600),
    ("sejak tadi pagi", 2800),
    ("sekitar jam berapa", 2800),
    ("jam berapa sekarang", 2800),
    ("jam berapa berangkat", 2600),
    ("untuk sementara waktu", 2800),
    ("pada saat ini", 2800),
    ("pada hari ini", 2600),
    ("di atas meja", 2800),
    ("di bawah ini", 3000),
    ("di sebelah kanan", 2600),
    ("di sebelah kiri", 2600),
    ("salah satu yang", 3000),
    ("lebih baik lagi", 2800),
    ("kurang lebih seperti", 2600),
    ("seperti biasa ya", 2800),
    ("secepatnya akan kami", 2400),
    ("mohon ditunggu sebentar", 3200),
    ("silakan dicoba kembali", 2800),
    ("silakan hubungi kami", 2800),
    ("semoga cepat sembuh", 3400),
    ("semoga lancar selalu", 3000),
    ("semoga sukses terus", 2800),
    ("semoga hari ini", 2800),
    ("selamat beristirahat ya", 2600),
    ("selamat bekerja ya", 2600),
    ("selamat menikmati makan", 2400),
    ("ikut senang mendengarnya", 2600),
    ("siap dilaksanakan pak", 2400),
    ("baik pak terima kasih", 3000),
    ("baik bu terima kasih", 3000),
    ("oke siap nanti", 3000),
    ("ya sudah tidak apa", 2600),
    ("baru saja selesai", 2800),
    ("sedang dalam proses", 3200),
    ("sudah dalam perjalanan", 3000),
    ("sedikit lagi selesai", 2800),
    ("tidak terlalu lama", 2600),
    ("tidak terlalu jauh", 2600),
    ("sangat membantu sekali", 2600),
    ("banyak terima kasih", 3000),
    ("tunggu sebentar ya", 3200),
    ("sebentar ya pak", 2600),
    ("sebentar ya bu", 2600),
    ("kabar baik alhamdulillah", 2600),
    ("setuju dengan pendapat", 2400),
    ("bisa jadi begitu", 2600),
    ("yang penting sehat", 2800),
    ("sehat selalu ya", 2800),
    ("makin sukses ya", 2600),
    ("lain kali saja", 2600),
    ("kapan kapan kita", 2800),
    ("dari tadi nunggu", 2600),
    ("langsung saja ke", 2600),
    ("bukan masalah besar", 2600),
    ("masuk akal juga", 2600),
    ("tentu saja boleh", 2800),
    ("dengan senang hati", 3200),
    ("tanpa basa basi", 2200),
    ("sampai detik ini", 2400),
    ("sampai sekarang belum", 2800),
    ("hampir setiap hari", 2800),
    ("setiap pagi selalu", 2400),
    ("tiap hari kerja", 2400),
    ("pada akhirnya nanti", 2400),
    ("tidak mungkin bisa", 2400),
    ("masih ada waktu", 2800),
    ("masih belum ada", 2800),
    ("sudah ada kabar", 2800),
    ("belum ada balasan", 2800),
    ("tolong ingatkan saya", 2800),
    ("jangan sampai lupa", 3200),
    ("jangan sampai telat", 2800),
    ("paling lambat besok", 2800),
    ("paling cepat besok", 2600),
    ("sekali lagi terima kasih", 3000),
]


def extract_from_phrases(
    phrases: Iterable[tuple[str, float]],
) -> tuple[dict[tuple[str, str], float], dict[tuple[str, str, str], float]]:
    bigrams: dict[tuple[str, str], float] = {}
    trigrams: dict[tuple[str, str, str], float] = {}
    for phrase, weight in phrases:
        tokens = [m.group(0).lower() for m in TOKEN_RE.finditer(phrase)]
        for i in range(len(tokens) - 1):
            key = (tokens[i], tokens[i + 1])
            bigrams[key] = max(bigrams.get(key, 0.0), weight * 0.65)
        for i in range(len(tokens) - 2):
            key = (tokens[i], tokens[i + 1], tokens[i + 2])
            trigrams[key] = max(trigrams.get(key, 0.0), weight)
    return bigrams, trigrams


def load_excluded_sentences(eval_path: pathlib.Path | None) -> set[str]:
    excluded: set[str] = set()
    if not eval_path or not eval_path.exists():
        return excluded
    with eval_path.open("r", encoding="utf-8", errors="ignore") as f:
        for line in f:
            t = line.strip()
            if not t or t.startswith("#"):
                continue
            tokens = [m.group(0).lower() for m in TOKEN_RE.finditer(t)]
            if tokens:
                excluded.add(" ".join(tokens))
    return excluded


def extract_from_corpus(
    corpus_path: pathlib.Path,
    min_count: int,
    max_bigrams: int,
    max_trigrams: int,
    exclude_sentences: set[str] | None = None,
    scale: float = 1.0,
) -> tuple[dict[tuple[str, str], float], dict[tuple[str, str, str], float]]:
    bg_counts: collections.Counter[tuple[str, str]] = collections.Counter()
    tg_counts: collections.Counter[tuple[str, str, str]] = collections.Counter()
    skipped_eval = 0

    with corpus_path.open("r", encoding="utf-8", errors="ignore") as f:
        for line in f:
            if "http://" in line or "https://" in line or "www." in line or "@" in line:
                continue
            for sent in SENT_SPLIT_RE.split(line):
                tokens = [m.group(0).lower() for m in TOKEN_RE.finditer(sent)]
                if len(tokens) < 2:
                    continue
                if exclude_sentences and " ".join(tokens) in exclude_sentences:
                    skipped_eval += 1
                    continue
                for i in range(len(tokens) - 1):
                    bg_counts[(tokens[i], tokens[i + 1])] += 1
                for i in range(len(tokens) - 2):
                    tg_counts[(tokens[i], tokens[i + 1], tokens[i + 2])] += 1

    if skipped_eval:
        print(f"  Skipped {skipped_eval} sentences matching held-out eval set")

    bigrams = {
        k: float(v) * scale
        for k, v in bg_counts.most_common(max_bigrams)
        if v >= min_count
    }
    trigrams = {
        k: float(v) * scale
        for k, v in tg_counts.most_common(max_trigrams)
        if v >= min_count
    }
    return bigrams, trigrams


def read_existing_bigrams(path: pathlib.Path) -> dict[tuple[str, str], float]:
    out: dict[tuple[str, str], float] = {}
    if not path.exists():
        return out
    with path.open("r", encoding="utf-8") as f:
        for line in f:
            t = line.strip()
            if not t or t.startswith("#"):
                continue
            parts = t.split("\t")
            if len(parts) < 2:
                continue
            w = float(parts[2]) if len(parts) >= 3 and parts[2].strip() else 100.0
            key = (parts[0].strip().lower(), parts[1].strip().lower())
            out[key] = max(out.get(key, 0.0), w)
    return out


def write_bigrams(path: pathlib.Path, bigrams: dict[tuple[str, str], float], header: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8") as f:
        f.write(f"# {header}\n")
        for (w1, w2), weight in sorted(bigrams.items()):
            f.write(f"{w1}\t{w2}\t{weight:.1f}\n")


def write_trigrams(path: pathlib.Path, trigrams: dict[tuple[str, str, str], float], header: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8") as f:
        f.write(f"# {header}\n")
        for (w2, w1, nxt), weight in sorted(trigrams.items()):
            f.write(f"{w2}\t{w1}\t{nxt}\t{weight:.1f}\n")


def main() -> None:
    parser = argparse.ArgumentParser(description="OpenT9 N-gram corpus extractor & bootstrapper")
    parser.add_argument("--bootstrap", action="store_true", help="Generate conversational EN/ID trigram TSVs and merge complementary bigrams")
    parser.add_argument("--corpus", type=pathlib.Path, help="Optional plain-text open-licensed corpus path")
    parser.add_argument("--exclude-eval", type=pathlib.Path, help="Held-out eval sentences file to exclude")
    parser.add_argument("--scale", type=float, default=1.0, help="Weight multiplier for extracted counts")
    parser.add_argument("--bigrams-out", type=pathlib.Path)
    parser.add_argument("--trigrams-out", type=pathlib.Path)
    parser.add_argument("--min-count", type=int, default=3)
    parser.add_argument("--max-bigrams", type=int, default=50000)
    parser.add_argument("--max-trigrams", type=int, default=80000)
    args = parser.parse_args()

    base = pathlib.Path("tools/dawg_compiler")
    if args.bootstrap:
        for lang, phrases in [("en", EN_BOOTSTRAP_PHRASES), ("id", ID_BOOTSTRAP_PHRASES)]:
            new_bg, new_tg = extract_from_phrases(phrases)
            bg_path = base / f"{lang}_bigrams.tsv"
            tg_path = base / f"{lang}_trigrams.tsv"

            merged_bg = read_existing_bigrams(bg_path)
            added_bg = 0
            for k, v in new_bg.items():
                if k not in merged_bg:
                    merged_bg[k] = v
                    added_bg += 1
            write_bigrams(bg_path, merged_bg, f"OpenT9 {lang.upper()} bigrams (with conversational bootstrap)")
            write_trigrams(tg_path, new_tg, f"OpenT9 {lang.upper()} conversational bootstrap trigrams")
            print(f"[{lang.upper()}] bigrams={len(merged_bg)} (+{added_bg} new), trigrams={len(new_tg)}")
        return

    if args.corpus:
        if not args.corpus.exists():
            raise SystemExit(f"Corpus not found: {args.corpus}")
        excluded = load_excluded_sentences(args.exclude_eval)
        bigrams, trigrams = extract_from_corpus(
            args.corpus, args.min_count, args.max_bigrams, args.max_trigrams,
            exclude_sentences=excluded, scale=args.scale
        )
        if args.bigrams_out:
            write_bigrams(args.bigrams_out, bigrams, f"Extracted bigrams from {args.corpus.name}")
        if args.trigrams_out:
            write_trigrams(args.trigrams_out, trigrams, f"Extracted trigrams from {args.corpus.name}")
        print(f"Extracted bigrams={len(bigrams)}, trigrams={len(trigrams)} from {args.corpus}")
        return

    parser.print_help()


if __name__ == "__main__":
    main()
