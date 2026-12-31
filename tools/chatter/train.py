"""Train the bilingual Swypent word RNN and export the six-bit weights used by Android."""
import os
os.environ["OPENBLAS_NUM_THREADS"] = "2"
os.environ["MKL_NUM_THREADS"] = "2"

from collections import defaultdict
from pathlib import Path
import struct
import zlib

import numpy as np


ROOT = Path(__file__).resolve().parents[2]
DATA = Path(__file__).parent
OUTPUT = ROOT / "app/src/main/assets/chatter/voice.bin"
WIDTH = 21
THRESHOLD = 5.0
TOOLS = ["recentEvent", "runResult"]
SIGNALS = ["FRUIT", "WALL", "TAIL", "END"]
TOPICS = ["FRUIT", "WALL", "TAIL", "RECORD", "LOSS", "FRUIT_WALL", "WALL_WALL",
          "FRUIT_FRUIT", "WALL_FRUIT"]
LANGUAGES = ["ru", "en"]


def examples(row):
    """Augment a set of originals by swapping compatible endings at a common word."""
    words = [sentence.split() for sentence in row]
    pivots = [word for word in words[0] if all(word in line for line in words)]
    options = set()
    for word in pivots:
        heads = {tuple(line[:line.index(word) + 1]) for line in words}
        tails = {tuple(line[line.index(word) + 1:]) for line in words}
        choices = {left + right for left in heads for right in tails}
        if len(choices) > len(options):
            options = choices
    assert len(options) >= 12 and all(len(s) <= 12 and len(" ".join(s)) <= 44 for s in options)
    return sorted(options)


def corpus():
    controls = [[(0,)], [(0,)], [(0,)], [(1,)]]
    groups, vocab = [], set()
    for language in LANGUAGES:
        target = {key: [] for key in TOPICS}
        for row in (DATA / (language + ".txt")).read_text(encoding="utf-8").splitlines():
            topic, *lines = row.split("|")
            sentences = examples(lines)
            target[topic].append((3 + len(groups),))
            vocab.update(word for sentence in sentences for word in sentence)
            groups.append(sentences)
        controls.extend(target.values())
    tokens = sorted(vocab)
    ids = {w: i + 3 + len(groups) for i, w in enumerate(tokens)}
    encoded = [[tuple(ids[w] for w in line) + (2,) for line in group] for group in groups]
    return controls + encoded, tokens, len(groups)


def batches(rows):
    # Share recurrent states for identical training prefixes. Nothing from this index is shipped.
    layers = defaultdict(dict)
    for cue, lines in enumerate(rows):
        for line in lines:
            for n, token in enumerate(line):
                layers[n].setdefault((cue, line[:n]), set()).add(token)
    parent = {}
    groups, pairs = [], []
    offset = 0
    for depth, layer in sorted(layers.items()):
        keys = sorted(layer)
        cue = np.array([c for c, _ in keys])
        prev = np.array([parent[(c, p[:-1])] for c, p in keys]) if depth else None
        word = np.array([p[-1] for _, p in keys]) if depth else None
        groups.append((slice(offset, offset + len(keys)), cue, prev, word))
        parent = {k: i for i, k in enumerate(keys)}
        pairs += [(i + offset, token) for i, key in enumerate(keys) for token in sorted(layer[key])]
        offset += len(keys)
    return groups, tuple(np.array(pairs).T)


def forward(params, layers):
    seeds, vectors, recurrent, projection = params
    states = []
    for _, cue, prev, word in layers:
        x = seeds[cue]
        if states:
            x += states[-1][prev] @ recurrent + vectors[word] @ projection
        states.append(np.tanh(x))
    hidden = np.concatenate(states)
    return hidden, hidden @ vectors.T


def gradient(params, layers, hidden, diff):
    seeds, vectors, recurrent, projection = params
    dseeds, dvectors, dr, dp = [np.zeros_like(p) for p in params]
    dvectors += diff.T @ hidden
    grad = diff @ vectors
    for i in reversed(range(len(layers))):
        sl, cue, prev, word = layers[i]
        delta = grad[sl] * (1 - hidden[sl] ** 2)
        np.add.at(dseeds, cue, delta)
        if i:
            before = layers[i - 1][0]
            dr += hidden[before][prev].T @ delta
            dp += vectors[word].T @ delta
            np.add.at(dvectors, word, delta @ projection.T)
            np.add.at(grad[before], prev, delta @ recurrent.T)
    return [dseeds, dvectors, dr, dp]


def quantize(params):
    # Per-tensor symmetric quantization. During backpropagation use the same rounded values as Android.
    for matrix in params:
        scale = np.abs(matrix).max() / np.float32(31)
        weights = np.rint(matrix / scale).astype(np.int8)
        yield scale, weights


def rounded(params):
    return [weights.astype(np.float32) * scale for scale, weights in quantize(params)]


def pack(params, words, group_count):
    vocab = zlib.compress("\n".join(words).encode("utf-8"), level=9)
    data = struct.pack(">4sHHHfH", b"SVR2", WIDTH, len(words), group_count, THRESHOLD, len(vocab)) + vocab
    for scale, weights in quantize(params):
        # Four 6-bit values in three bytes. Pad only at matrix boundaries.
        unsigned = (weights.ravel() + 32).astype(np.uint8)
        bits = np.unpackbits(unsigned[:, None], axis=1)[:, 2:]
        data += struct.pack(">f", scale) + np.packbits(bits).tobytes()
    return data


def train():
    rows, words, group_count = corpus()
    layers, positives = batches(rows)
    print("Cues, vocabulary, groups, sentences, states:", len(rows), len(words), group_count,
          sum(map(len, rows[-group_count:])), layers[-1][0].stop, flush=True)
    rng = np.random.default_rng(136)
    shapes = [(len(rows), WIDTH), (len(words) + group_count + 3, WIDTH), (WIDTH, WIDTH), (WIDTH, WIDTH)]
    params = [rng.normal(0, sd, shape).astype(np.float32) for sd, shape in zip([.32, .32, .13, .2], shapes)]
    momentum, variance = [[np.zeros_like(p) for p in params] for _ in range(2)]
    size = len(pack(params, words, group_count))
    print("Serialized bytes:", size, flush=True)
    if size > 30720:
        raise ValueError("Too many parameters for the asset budget")
    for step in range(1, 3001):
        active = rounded(params) if step > 800 else params
        hidden, scores = forward(active, layers)
        # Multi-label margin loss. Several next words may be valid. Others must stay below threshold.
        pos = scores[positives]
        diff = scores
        diff -= THRESHOLD - 1.0
        np.maximum(diff, 0, out=diff)
        diff[positives] = np.minimum(pos - (THRESHOLD + 1.0), 0)
        if step >= 600:
            # Give the least confident decisions more weight as the network converges.
            diff *= np.abs(diff)
        if step == 1 or step % 25 == 0:
            quantized = rounded(params)
            _, actual = forward(quantized, layers)
            minimum = actual[positives].min()
            missing = (actual[positives] < THRESHOLD).sum()
            actual[positives] = -100
            extra = (actual >= THRESHOLD).sum()
            margin = min(minimum - THRESHOLD, THRESHOLD - actual.max())
            print(step, "missing", missing, "extra", extra, "margin", round(float(margin), 4), flush=True)
            if margin >= .20:
                data = pack(params, words, group_count)
                OUTPUT.parent.mkdir(parents=True, exist_ok=True)
                OUTPUT.write_bytes(data)
                print("Verified", len(data), "bytes", flush=True)
                return
        gradients = gradient(active, layers, hidden, diff)
        lr = .025 if step < 400 else .012 if step < 800 else .003 if step < 1700 else .00065
        for p, g, m, v in zip(params, gradients, momentum, variance):
            m *= .9
            m += .1 * g
            v *= .999
            v += .001 * g * g
            p -= lr * (m / (1 - .9 ** step)) / (np.sqrt(v / (1 - .999 ** step)) + 1e-7)
    raise RuntimeError("The quantized model did not meet the minimum margin")


if __name__ == "__main__":
    train()
