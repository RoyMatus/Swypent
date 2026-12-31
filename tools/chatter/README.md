# Swypent's offline speech model

The game ships `app/src/main/assets/chatter/voice.bin`. It contains a UTF-8 word vocabulary and four quantized matrices. Training examples stay here. No server, neural runtime dependency, microphone or user data is needed.

## How a reaction works

1. A committed pickup, turn away from a wall, tail pass or end of a run supplies one signal. The network predicts a tool token. The Kotlin dispatcher accepts exactly two parameterless read-only calls. `recentEvent` returns the previous event within 15 seconds. `runResult` reads the existing new-record decision and is available only after the run ends.
2. The language and the event combined with that reply identify the next input. The model predicts which speaking styles are valid. One style is sampled uniformly. One of the five styles for an ordinary fruit, wall or loss reaction is a gentle tease.
3. For each word, the recurrent state is updated from the previous state, the selected word embedding and the style seed. The network scores the full vocabulary again. Sampling is uniform among outputs above the trained margin. An end token stops generation. Bounded traversal skips the last five lines without retrying indefinitely. There is no phrase lookup table in the APK.
4. Only the completed line goes to an eligible installed offline Android voice. Record reactions are positive. Loss reactions use a slower voice. Pausing, backgrounding and disabling speech cancel pending output.

## Training and verification

Run `python tools/chatter/train.py` from the repository root to regenerate the model. The checked-in model was trained locally with Python 3.12 and NumPy 2.3.5. Android builds use the asset directly. Training is deterministic for the same numerical environment. Different BLAS implementations may yield different weights.

Each training row contains a topic and four original examples. Compatible endings are exchanged during training to build a bounded set of reviewed sentences. The trainer shares identical prefixes, backpropagates through time and trains with a multi-label margin loss. The 19-unit network uses tied input and output word embeddings. Quantization-aware training verifies all next-token decisions again after rounding. Export requires a margin of at least 0.35 and a file no larger than 30 KiB.

The big-endian SVR1 header stores the width, word count, style count and threshold. The newline-separated vocabulary ends with a zero byte. Each matrix starts with its float32 scale, followed by row-major signed bytes. Seed rows follow the order of the four signals, both languages' topics and then speaking styles. Output indices 0 and 1 are tools, 2 ends the sentence, followed by styles and words. Keep the enum order in sync with the trainer.

Run `./gradlew :app:testDebugUnitTest --tests "*ChatterCorpusTest" --tests "*SnakeChatterTest"` after training. The JVM suite independently traverses the actual Kotlin decoder, verifies tool calls and compares every reachable sentence with the reviewed set. Inspect any new combinations for tone, age suitability and natural wording in both languages before accepting a new model.
