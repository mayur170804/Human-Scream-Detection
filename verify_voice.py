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

    stored_embedding = np.array(json.loads(stored_embedding_json))
    stored_embedding = stored_embedding / np.linalg.norm(stored_embedding)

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
    embedding = embedding / np.linalg.norm(embedding)

    distance = cosine(stored_embedding, embedding)
    print(f"Cosine distance: {distance:.3f}")

    THRESHOLD = 0.4  # adjust based on testing
    if distance < THRESHOLD:
        print("VERIFIED")
    else:
        print("FAILED")

if __name__ == "__main__":
    main()