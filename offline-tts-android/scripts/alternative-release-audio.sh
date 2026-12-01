#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$(realpath -m "$1")"
assets="$(realpath app/src/main/assets)"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp"/{hima,clone,ecapa,indic,classes} "$out"
fetch() {
  local url="$1" dest="$2" mirror="https://maven-central.storage-download.googleapis.com/maven2/"
  if curl --fail --location --silent --show-error --retry 3 "$url" -o "$dest"; then return; fi
  if [[ "$url" != "$mirror"* ]]; then return 1; fi
  curl --fail --location --silent --show-error --retry 3 "https://repo.maven.apache.org/maven2/${url#"$mirror"}" -o "$dest"
}
hf=https://huggingface.co
hima="$hf/Prahaladha/hima-tts-nano-te-ONNX/resolve/8fd92e3956163815892f6adcf7e3aae91e70272b"
for gender in male female; do
  if [[ $gender == male ]]; then
    revision=6650e4cb5e553e80af13e5b079ffaf86c30ac19b
    model_sha=022ffde2ceb933aa61230ab0bbeff9b23d0b91bc2493f483eed1fc14604338ed
    tokens_sha=d451ccb72770d6bf15094a27a5eeee566799fb1ac8162663875d1286026c0c0e
  else
    revision=24682cdcc245b8930f177cc57108baca7103e0fb
    model_sha=0ceb91c9f4628ba8766ba0b4e23eb63b238449f25c767f501351d0af708bea48
    tokens_sha=05f3a237c7b2710bfb51fff70cc4281e0e5edc30a97dda34516a1655405c19fc
  fi
  pack="$tmp/syspin-$gender"
  mkdir -p "$pack"
  for asset in model.onnx tokens.txt; do
    fetch "$hf/codebucketsolutions/bolo-syspin-telugu-$gender/resolve/$revision/$asset" "$pack/$asset"
  done
  (cd "$pack" && echo "$model_sha  model.onnx" | sha256sum -c - && echo "$tokens_sha  tokens.txt" | sha256sum -c -)
done
for p in prefix.safetensors tokenizer.model voices/voices.safetensors onnx/decoder_int8.onnx onnx/voices/step_int8.onnx onnx/voices/frame_int8.onnx; do
  fetch "$hima/$p" "$tmp/hima/$(basename "$p")"
done
for p in step_int8.onnx frame_int8.onnx; do fetch "$hima/onnx/base/$p" "$tmp/clone/$p"; done
fetch "$hf/Prahaladha/hima-tts-nano-te/resolve/af61ec03fa408d48effdaa4ee0d5ad9e54e6e4fd/codec.safetensors" "$tmp/clone/codec.safetensors"
for p in ecapa-speaker-v1.onnx fbank-80x201-f32.bin; do
  fetch "$hf/vedk00/ecapa-voxceleb-speaker-embedding-onnx/resolve/a9cb9321b07b4ee5b0ea47fdd25242d9cacd824a/model/$p" "$tmp/ecapa/$p"
done
fetch "$hf/helo-ayush/itantra-models/resolve/78f9e2ce6fc3a508e4d68a67146579adfd7add42/te-IN-1.0.0.itantra" "$tmp/te.zip"
(cd "$tmp" && echo '79fa256cac907c2e86a8093f9c1d1bcab14d9ee1c7cc1f0b4b578386c07bf68b  te.zip' | sha256sum -c -)
unzip -j -q "$tmp/te.zip" tts/fastpitch.onnx tts/hifigan.onnx -d "$tmp/indic"
# Exercise the graphs actually installed by Android's APK asset pipeline.
if [[ -n ${2:-} ]]; then
  unzip -p "$2" assets/fastpitch-pace.pb.bin | gzip -dc > "$tmp/indic/fastpitch-pace.pb"
  unzip -p "$2" assets/hima-encoder.pb.bin | gzip -dc > "$tmp/clone/encoder.pb"
else
  gzip -dc "$assets/fastpitch-pace.pb.bin" > "$tmp/indic/fastpitch-pace.pb"
  gzip -dc "$assets/hima-encoder.pb.bin" > "$tmp/clone/encoder.pb"
fi
maven=https://maven-central.storage-download.googleapis.com/maven2
fetch "$maven/com/microsoft/onnxruntime/onnxruntime/1.31.0/onnxruntime-1.31.0.jar" "$tmp/ort.jar"
fetch "$maven/org/json/json/20240303/json-20240303.jar" "$tmp/json.jar"
bash native/rnnoise/build.sh host "$tmp/librnnoise_offline.so"
javac -encoding UTF-8 -sourcepath app/src/main/java -cp "$tmp/ort.jar:$tmp/json.jar" -d "$tmp/classes" tools/AlternativeReleaseAudio.java
java -Djava.library.path="$tmp" -cp "$tmp/classes:$tmp/ort.jar:$tmp/json.jar" in.aitechapp.teluguoffline.AlternativeReleaseAudio "$tmp" "$out"

mkdir -p "$tmp/audition"
unzip -q "$tmp/te.zip" stt/indicconformer_int8.onnx stt/vocab.json -d "$tmp"
javac -encoding UTF-8 -sourcepath app/src/main/java -cp "$tmp/classes:$tmp/ort.jar:$tmp/json.jar" -d "$tmp/classes" ../tools/narration-audit/NarratorComparison.java
java -Djava.library.path="$tmp" -cp "$tmp/classes:$tmp/ort.jar:$tmp/json.jar" in.aitechapp.teluguoffline.NarratorComparison "$tmp" "$assets" "$tmp/audition"
python3 -m venv "$tmp/venv"
"$tmp/venv/bin/pip" -q install 'onnxruntime>=1.23,<2' scipy soundfile numpy imageio-ffmpeg
"$tmp/venv/bin/python" ../tools/narration-audit/transcribe.py "$tmp" "$tmp/audition"
(cd "$tmp/audition" && sha256sum *.mp3 > SHA256SUMS.txt && zip -q "$out/YouTube-Voice-Comparison.zip" *.mp3 *.txt *.json)
cp "$tmp/audition/recognition.json" "$out/narration-recognition.json"

mkdir -p "$tmp/demo"
java -Djava.library.path="$tmp" -cp "$tmp/classes:$tmp/ort.jar:$tmp/json.jar" in.aitechapp.teluguoffline.NarratorComparison "$tmp" "$assets" "$tmp/demo" --demo
"$tmp/venv/bin/python" - "$tmp/demo" "$out" <<'PYTHON'
import imageio_ffmpeg, pathlib, subprocess, sys
work, out = map(pathlib.Path, sys.argv[1:])
for voice in ("srinivas","bhavana","karthik"):
    subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(), "-v", "error", "-y", "-i", str(work/f"hima-{voice}.wav"),
                    "-ac","1","-b:a","96k",str(out/f"{voice}-full-demo.mp3")],check=True)
PYTHON

mkdir -p "$tmp/technical"
java -Djava.library.path="$tmp" -cp "$tmp/classes:$tmp/ort.jar:$tmp/json.jar" in.aitechapp.teluguoffline.NarratorComparison "$tmp" "$assets" "$tmp/technical" --technical
"$tmp/venv/bin/python" ../tools/narration-audit/transcribe.py "$tmp" "$tmp/technical"
(cd "$tmp/technical" && zip -q "$out/Technical-Telugu-Comparison.zip" *.mp3 *.txt recognition.json)

javac -encoding UTF-8 -sourcepath app/src/main/java -cp "$tmp/classes:$tmp/ort.jar:$tmp/json.jar" -d "$tmp/classes" ../tools/narration-audit/ScriptCoverageAudio.java
java -Djava.library.path="$tmp" -cp "$tmp/classes:$tmp/ort.jar:$tmp/json.jar" in.aitechapp.teluguoffline.ScriptCoverageAudio "$tmp" "$assets" "$tmp/script-check"
(cd "$tmp/script-check" && zip -q "$out/Srinivas-script-check.zip" *.wav script-and-recognition.txt)

# Exercise the English voice with the same pinned pack, CPU engine and mastering used by Studio.
mkdir -p "$tmp/english"
python3 - "$tmp/english" <<'PYTHON'
import hashlib, pathlib, re, subprocess, sys
source = pathlib.Path("app/src/main/java/in/aitechapp/teluguoffline/AlternativePack.java").read_text()
pack = source.split("Asset[] SUPERTONIC = {", 1)[1].split("};", 1)[0]
config = source.split("if (!check && voice.english()) {", 1)[1].split("return;", 1)[0]
revision = re.search(r'revision = "([a-f0-9]{40})"', config)[1]
base = re.search(r'url = "(https://[^"]+/resolve/)"', config)[1]
files = re.findall(r'new Asset\("([^"]+)", (\d+)L, "([a-f0-9]{64})"\)', pack)
assert len(files) == 6
for name, size, digest in files:
    dest = pathlib.Path(sys.argv[1], name)
    subprocess.run(["curl", "-fsSL", "--retry", "3", base + revision + "/" + name, "-o", str(dest)], check=True)
    assert dest.stat().st_size == int(size) and hashlib.sha256(dest.read_bytes()).hexdigest() == digest, name
PYTHON
javac -encoding UTF-8 -sourcepath app/src/main/java -cp "$tmp/classes:$tmp/ort.jar:$tmp/json.jar" -d "$tmp/classes" ../tools/narration-audit/EnglishAudition.java
java -Djava.library.path="$tmp" -cp "$tmp/classes:$tmp/ort.jar:$tmp/json.jar" in.aitechapp.teluguoffline.EnglishAudition "$tmp/english" "$out/English-Presenter.wav"
