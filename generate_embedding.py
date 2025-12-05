import sys
import json
from speechbrain.inference import EncoderClassifier
import torchaudio

def main():
    if len(sys.argv) != 2:
        print("Usage: python generate_embedding.py <audio_file.wav>")
        sys.exit(1)

    audio_path = sys.argv[1]

    # Load pre-trained speaker embedding model (ECAPA-TDNN)
    classifier = EncoderClassifier.from_hparams(
        source="speechbrain/spkrec-ecapa-voxceleb",
        savedir="pretrained_models/spkrec-ecapa-voxceleb",
        run_opts={"device":"cpu"}  # ensures it works on Mac M1/M4
    )

    # Load audio file
    signal, fs = torchaudio.load(audio_path)

    # Extract embedding
    embedding = classifier.encode_batch(signal).squeeze().tolist()

    # Print JSON embedding to stdout for Java to read
    print(json.dumps(embedding))

if __name__ == "__main__":
    main()