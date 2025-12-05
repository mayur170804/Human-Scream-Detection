import sys
import whisper

def main():
    if len(sys.argv) != 2:
        print("Usage: python speech_to_text.py <audio_file.wav>")
        sys.exit(1)

    audio_path = sys.argv[1]
    model = whisper.load_model("base")  # or "tiny", "small" depending on speed/accuracy
    result = model.transcribe(audio_path)
    print(result["text"])

if __name__ == "__main__":
    main()