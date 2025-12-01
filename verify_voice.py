import sys
import json
from speechbrain.inference import EncoderClassifier
import torchaudio
from scipy.spatial.distance import cosine

def main():
    if len(sys.argv) != 3:
        print("Usage: python verify_voice.py <stored_embedding_json> <verification_audio.wav>")
        sys.exit(1)

    stored_embedding_json = sys.argv[1]
    audio_path = sys.argv[2]

    # Load stored embedding
    stored_embedding = json.loads(stored_embedding_json)

    # Load pre-trained speaker embedding model (ECAPA-TDNN)
    classifier = EncoderClassifier.from_hparams(
        source="speechbrain/spkrec-ecapa-voxceleb",
        savedir="pretrained_models/spkrec-ecapa-voxceleb",
        run_opts={"device":"cpu"}
    )

    # Load verification audio
    signal, fs = torchaudio.load(audio_path)

    # Extract embedding
    embedding = classifier.encode_batch(signal).squeeze().tolist()

    # Compare embeddings using cosine similarity
    distance = cosine(stored_embedding, embedding)
    THRESHOLD = 0.25  # adjust if needed based on testing

    if distance < THRESHOLD:
        print("VERIFIED")
    else:
        print("FAILED")

if __name__ == "__main__":
    main()
