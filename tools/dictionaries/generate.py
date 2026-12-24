#!/usr/bin/env python3
"""Makes the bundled dictionaries in app/src/main/assets/dict (lb, fr, de, en).

Sources (downloaded into a work folder, not kept in the repo):
- Word counts and capital letters: Wikipedia, 1 December 2020, as packaged by TensorFlow Datasets
  (storage.googleapis.com/tfds-data/datasets/wikipedia/20201201.<language>). CC BY-SA 3.0.
- fr, de, en word frequencies: wordfreq 3.1.1 by Robyn Speer (PyPI). Data CC BY-SA 4.0.
- lb spelling: dictionary-lb 4.0.0 (npm), the spellchecker.lu word list by Michel Weimerskirch and
  Sandra Souza Morais. EUPL 1.1.
- lb_everyday.txt: common words that hardly occur in an encyclopedia. Edit it freely.

Needs: pip install wordfreq, and the program "hunspell".
Usage: generate.py <work folder> [language ...]

The result is the word tree that app/src/main/cpp/dictionary.cpp reads (its first format, without
word pairs). Equal branches are stored once, which makes the files about half as big.
"""
import collections
import math
import os
import re
import struct
import subprocess
import sys
import tarfile
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '../../app/src/main/assets/dict')
WIKI = ('https://storage.googleapis.com/tfds-data/datasets/wikipedia/20201201.{0}/1.0.0/'
        'wikipedia-train.tfrecord-{1:05d}-of-{2:05d}')
# Which parts of each Wikipedia to count, and how many there are.
PARTS = {'lb': ([0], 1), 'fr': ([5, 30], 64), 'de': ([5, 30], 64), 'en': ([5, 30], 256)}
SPELLING_LB = 'https://registry.npmjs.org/dictionary-lb/-/dictionary-lb-4.0.0.tgz'

MAX_WORDS = 80_000
MAX_LENGTH = 30
WORD = re.compile(r"[^\W\d_]+(?:['’-][^\W\d_]+)*")
LETTERS = re.compile(r"[A-Za-zÀ-ÖØ-öø-ÿŒœŸ]+(?:['-][A-Za-zÀ-ÖØ-öø-ÿŒœŸ]+)*")
# "d'Haus", "l'eau": the keyboard looks up the part after the apostrophe (Suggest.java).
ELISION = re.compile(r"(?:[cdjlmnstz]|qu|jusqu|lorsqu|puisqu|quoiqu)'(?=.)", re.I)
SINGLE_LETTERS = {'lb': 'aeu', 'fr': 'aày', 'de': '', 'en': 'aI'}


def fetch(url, path):
    if not os.path.exists(path):
        print('download', url)
        urllib.request.urlretrieve(url, path + '.part')
        os.rename(path + '.part', path)
    return path


# ---- Counting words in Wikipedia ----

def varint(data, i):
    result = shift = 0
    while True:
        byte = data[i]
        i += 1
        result |= (byte & 127) << shift
        shift += 7
        if byte < 128:
            return result, i


def fields(data):
    """The parts of a protocol buffer message that only holds messages and strings."""
    i = 0
    while i < len(data):
        tag, i = varint(data, i)
        size, i = varint(data, i)
        yield tag >> 3, data[i:i + size]
        i += size


def articles(path):
    """The article texts in a TFRecord file of tf.train.Example messages."""
    with open(path, 'rb') as f:
        while header := f.read(12):
            data = f.read(struct.unpack('<Q', header[:8])[0])
            f.read(4)
            for _, features in fields(data):
                for _, entry in fields(features):
                    feature = dict(fields(entry))
                    if feature[1] == b'text':
                        yield dict(fields(dict(fields(feature[2]))[1]))[1].decode()


def count(lang, work):
    """How often each word occurs inside a sentence, and at the start of one (capital letter)."""
    parts, total = PARTS[lang]
    inside, start = collections.Counter(), collections.Counter()
    for part in parts:
        path = fetch(WIKI.format(lang, part, total), os.path.join(work, f'{lang}{part}.tfrecord'))
        for text in articles(path):
            for line in text.split('\n'):
                if len(line) < 60:
                    continue  # headings and lists
                end, first = 0, True
                for m in WORD.finditer(line):
                    if any(c in line[end:m.start()] for c in '.!?:„“"«»(–-'):
                        first = True
                    word = m.group().replace('’', "'")
                    if lang in ('lb', 'fr') and (elided := ELISION.match(word)):
                        word, first = word[elided.end():], False
                    (start if first else inside)[word] += 1
                    first, end = False, m.end()
    return inside, start


# ---- Choosing the words ----

def zipf(n, total):
    """Frequency on wordfreq's scale: 3 = once in a million words, 6 = once in a thousand."""
    return math.log10(max(n, 0.3) / total * 1e9)


def usable(word, lang):
    if len(word) == 1:
        return word in SINGLE_LETTERS[lang]
    return len(word) <= MAX_LENGTH and LETTERS.fullmatch(word)


def cased(word, inside, start, lang):
    """The word as written inside sentences: "Haus", "Paris", "NATO", or both "essen" and "Essen"."""
    forms = {w: inside[w] for w in {word, word.capitalize(), word.upper()} if inside[w]}
    if not forms:
        return {}
    total = sum(forms.values())
    lower = forms.get(word, 0)
    if lang != 'de':  # capitals in titles and names say little about the word itself
        if lower >= 0.1 * total:
            return {word: 1.0}
        return {max(forms, key=forms.get): 1.0}
    return {w: n / total for w, n in forms.items() if n >= 0.1 * total}


def words_from_wordfreq(lang, inside, start):
    from wordfreq import get_frequency_dict
    result = {}
    ranked = get_frequency_dict(lang, wordlist='large')
    for word in sorted(ranked, key=ranked.get, reverse=True):
        if len(result) >= MAX_WORDS:
            break
        if word == 'i' and lang == 'en':
            word = 'I'
        if not usable(word, lang):
            continue
        # Also in Wikipedia: leaves out chat noise and most foreign words.
        if sum(inside[w] + start[w] for w in {word, word.capitalize(), word.upper()}) < 3:
            continue
        frequency = ranked[word.lower()]
        for form, share in (cased(word, inside, start, lang) or {}).items():
            result[form] = math.log10(frequency * share * 1e9)
    return result


def words_lb(inside, start, work):
    folder = os.path.join(work, 'spelling-lb')
    if not os.path.exists(folder):
        with tarfile.open(fetch(SPELLING_LB, os.path.join(work, 'spelling-lb.tgz'))) as tar:
            tar.extractall(folder, filter='data')
    base = os.path.join(folder, 'package', 'index')
    with open(base + '.dic', encoding='utf-8') as f:
        listed = {line.split('\t')[0].split(' ')[0].split('/')[0] for line in list(f)[1:]
                  if '!0' not in line}
    with open(os.path.join(HERE, 'lb_everyday.txt'), encoding='utf-8') as f:
        everyday = {w for line in f if not line.startswith('#') for w in line.split()}

    candidates = {w for w in inside.keys() | start.keys() | listed | everyday if usable(w, 'lb')}
    # hunspell -G prints the correctly spelled words.
    correct = set(subprocess.run(['hunspell', '-i', 'utf-8', '-d', base, '-G'],
                                 input='\n'.join(sorted(candidates)) + '\n', text=True, check=True,
                                 capture_output=True).stdout.split('\n'))
    unknown = sorted(everyday - correct)
    if unknown:
        print('lb_everyday.txt, not in the spelling list:', ' '.join(unknown))

    total = sum(inside.values()) + sum(start.values())
    result = {}
    for word in candidates:
        n = inside[word]
        lower = word.lower()
        if word in correct:
            if word != lower and lower in correct and n < 0.2 * inside[lower]:
                continue  # "Vun": just the start of a sentence
            if n + start[word] < 2 and word not in listed:
                continue
            z = zipf(n + (start[word] if word != lower else start[word.capitalize()]), total)
            # Nouns that fill the tables of film and village articles aren't that common.
            result[word] = z if word == lower else min(z, 5.3)
        elif word[0].isupper() and n >= 60 and lower not in correct:
            result[word] = min(zipf(n, total), 3.5)  # names
    for word in everyday & correct:
        result[word] = max(result.get(word, 0), 5.3)
    return result


# ---- Writing the tree ----

def write(words, path):
    """words: {word: zipf}. Each node: count, then per letter: the letter (3 bytes from 255 on),
    end-of-word bit (128) and child bit (64) with the child's address (22 bits), frequency."""
    root = {}
    for word, z in words.items():
        node = root
        for letter in word[:-1]:
            node = node.setdefault(letter, [0, {}])[1]
        # 1.5 to 7.5 becomes 15 to 255, in steps of 8 so that more branches are equal.
        frequency = 15 + round((min(max(z, 1.5), 7.5) - 1.5) / 6 * 30) * 8
        node.setdefault(word[-1], [0, {}])[0] = frequency

    # Equal branches get one number.
    numbers, nodes = {}, []

    def number(node):
        key = tuple((letter, frequency, number(child) if child else -1)
                    for letter, (frequency, child) in sorted(node.items()))
        if key not in numbers:
            numbers[key] = len(nodes)
            nodes.append(key)
        return numbers[key]

    top = number(root)
    order = [top] + [i for i in range(len(nodes)) if i != top]  # the reader starts at 0

    def size(key):
        return 1 + sum((1 if ord(c) < 255 else 3) + (3 if child >= 0 else 1) + (1 if freq else 0)
                       for c, freq, child in key)

    address, at = {}, 0
    for i in order:
        address[i] = at
        at += size(nodes[i])
    assert at < 1 << 22, 'too big for 22-bit addresses'
    data = bytearray()
    for i in order:
        # The first byte of the file must stay below 200, or it looks like the newer format.
        assert len(nodes[i]) < 200
        data.append(len(nodes[i]))
        for letter, frequency, child in nodes[i]:
            code = ord(letter)
            data += bytes([code]) if code < 255 else bytes([255, code >> 8, code & 255])
            flag = 128 if frequency else 0
            if child >= 0:
                a = address[child]
                data += bytes([flag | 64 | a >> 16, a >> 8 & 255, a & 255])
            else:
                data.append(flag)
            if frequency:
                data.append(frequency)
    with open(path, 'wb') as f:
        f.write(data)
    return len(data)


def main():
    work = sys.argv[1]
    os.makedirs(work, exist_ok=True)
    os.makedirs(OUT, exist_ok=True)
    for lang in sys.argv[2:] or PARTS:
        inside, start = count(lang, work)
        words = (words_lb(inside, start, work) if lang == 'lb'
                 else words_from_wordfreq(lang, inside, start))
        size = write(words, os.path.join(OUT, lang + '.dict'))
        with open(os.path.join(work, lang + '.txt'), 'w', encoding='utf-8') as f:
            for word in sorted(words, key=words.get, reverse=True):
                f.write(f'{word}\t{words[word]:.2f}\n')
        print(lang, len(words), 'words,', size, 'bytes')


if __name__ == '__main__':
    main()
