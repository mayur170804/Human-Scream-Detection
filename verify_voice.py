import sys
import json
import numpy as np
import torchaudio
from speechbrain.inference import EncoderClassifier
from scipy.spatial.distance import cosine

def main():
    if len(sys.argv) != 3:
        print("Usage: python verify_voice.py <stored_embedding_json> <verification_audio.wav>")
        sys.exit(1)

    stored_embedding_json = sys.argv[1]
    audio_path = sys.argv[2]

    raw = json.loads(stored_embedding_json)

    # Support single embedding or list of embeddings
    if isinstance(raw[0], list):
        stored_embeddings = [np.array(e) for e in raw]
    else:
        stored_embeddings = [np.array(raw)]

    valid_embeddings = []
    for emb in stored_embeddings:
        if emb.size > 0 and np.linalg.norm(emb) >= 1e-6:
            valid_embeddings.append(emb / np.linalg.norm(emb))

    if not valid_embeddings:
        print("FAILED")
        sys.exit(0)

    classifier = EncoderClassifier.from_hparams(
        source="speechbrain/spkrec-ecapa-voxceleb",
        savedir="pretrained_models/spkrec-ecapa-voxceleb",
        run_opts={"device": "cpu"}
    )

    signal, fs = torchaudio.load(audio_path)

    # Convert to mono if stereo
    if signal.shape[0] > 1:
        signal = signal.mean(dim=0, keepdim=True)

    # Resample if needed
    if fs != 16000:
        import torchaudio.transforms as T
        resampler = T.Resample(orig_freq=fs, new_freq=16000)
        signal = resampler(signal)

    # Extract embedding
    embedding = classifier.encode_batch(signal).squeeze().numpy()

    # ❌ Reject empty or invalid spoken embedding
    if embedding.size == 0 or np.linalg.norm(embedding) < 1e-6:
        print("FAILED")
        sys.exit(0)

    embedding = embedding / np.linalg.norm(embedding)

    # Compare against all stored embeddings and take minimum distance
    distances = [cosine(emb, embedding) for emb in valid_embeddings]
    min_distance = min(distances)

    print(f"Min cosine distance: {min_distance:.3f}")

    THRESHOLD = 0.28  # stricter threshold to prevent false positives
    if min_distance < THRESHOLD:
        print("VERIFIED")
    else:
        print("FAILED")

if __name__ == "__main__":
    main()