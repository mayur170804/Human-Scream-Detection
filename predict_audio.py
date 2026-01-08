import numpy as np
import sounddevice as sd
import librosa
import smtplib
import os
import sys
import time
import cv2
import traceback
from collections import deque
from tensorflow.keras.models import load_model
from email.message import EmailMessage

# ------------------ CONFIG ------------------
EMAIL_ADDRESS = "mayur.s17084@gmail.com"
EMAIL_PASSWORD = "wfwh mpmt togt nhst"

FIXED_LOCATION_TEXT = "WG29+R4F, Channasandra, Srinivaspura, Bengaluru, Karnataka 560098"
GOOGLE_MAPS_LINK = "https://www.google.com/maps/search/?api=1&query=WG29%2BR4F%2C+Channasandra%2C+Srinivaspura%2C+Bengaluru%2C+Karnataka+560098"
FLAG_PATH = "/Users/mayur/IdeaProjects/backup/"

# AUDIO SETTINGS
DURATION = 2
SAMPLE_RATE = 22050
N_MFCC = 40

MIC_SENSITIVITY_THRESHOLD = 7      # More sensitive mic threshold
CONF_THRESHOLD = 0.55              # Slightly relaxed CNN confidence
CONSECUTIVE_REQUIRED = 1           # 2 detections back-to-back
MAX_HISTORY = 5

MODEL_DIR = "ensemble_predictor"
CNN_PATH = os.path.join(MODEL_DIR, "cnn_scream_model.h5")

# ------------------ LOAD CNN MODEL ------------------
print("📥 Loading CNN model:", CNN_PATH, flush=True)
try:
    cnn_model = load_model(CNN_PATH)
    print("✅ CNN loaded successfully!", flush=True)
except Exception as e:
    print("❌ CNN loading failed:", e)
    traceback.print_exc()
    sys.exit(1)

# ------------------ MFCC FEATURE EXTRACTION ------------------
def extract_mfcc(audio, sr, n_mfcc=40, expected_frames=174):
    # Compute MFCC
    mfcc = librosa.feature.mfcc(
        y=audio,
        sr=sr,
        n_mfcc=n_mfcc,
        hop_length=512,
        n_fft=2048
    )

    # Normalize like training
    mfcc = (mfcc - np.mean(mfcc)) / np.std(mfcc)

    # Pad or trim to EXACT size used in training
    current_frames = mfcc.shape[1]

    if current_frames < expected_frames:
        # pad at end
        pad_len = expected_frames - current_frames
        mfcc = np.pad(mfcc, ((0, 0), (0, pad_len)), mode="constant")
    else:
        # trim extra frames
        mfcc = mfcc[:, :expected_frames]

    # Final shape: (1, 40, 174, 1)
    return mfcc.reshape(1, n_mfcc, expected_frames, 1)

# ------------------ CNN PREDICTION ------------------
def predict_scream_cnn(audio, sr):
    try:
        mfcc = extract_mfcc(audio, sr)

        prediction = cnn_model.predict(mfcc)[0]

        # CASE A: softmax (2-class)
        if len(prediction) == 2:
            conf_scream = float(prediction[1])
            label = int(np.argmax(prediction))

        # CASE B: sigmoid (single output)
        else:
            conf_scream = float(prediction[0])
            label = 1 if conf_scream >= 0.5 else 0

        print(f"[CNN] label={label} conf={conf_scream:.3f}", flush=True)
        return label, conf_scream

    except Exception as e:
        print("❌ CNN prediction error:", e)
        traceback.print_exc()
        return 0, 0.0

# ------------------ RECORD VIDEO ------------------
def record_video(filename="evidence.mp4", duration=5):
    print("🎥 Recording video...", flush=True)

    base, ext = os.path.splitext(filename)
    counter = 1
    while os.path.exists(filename):
        filename = f"{base}_{counter}{ext}"
        counter += 1

    cap = cv2.VideoCapture(0)
    if not cap.isOpened():
        print("❌ Camera not accessible")
        return None

    out = cv2.VideoWriter(filename, cv2.VideoWriter_fourcc(*'mp4v'), 15, (320, 240))
    start = time.time()

    while time.time() - start < duration:
        ret, frame = cap.read()
        if not ret:
            break
        frame_small = cv2.resize(frame, (320, 240))
        out.write(frame_small)

    cap.release()
    out.release()

    print("🎥 Saved video:", filename, flush=True)
    return filename

# ------------------ SEND EMAIL ------------------
def send_email(video_file, location, to_email):
    if not to_email:
        print("⚠️ No email configured")
        return

    print(f"📧 Preparing to send email to: {to_email}", flush=True)

    msg = EmailMessage()
    msg["From"] = EMAIL_ADDRESS
    msg["To"] = to_email
    # Quick alert (no video)
    if not video_file:
        msg["Subject"] = "🚨 Scream Detected - Location Alert"
        msg.set_content(f"""
🚨 SCREAM DETECTED!

Location:
{location}

Google Maps:
{GOOGLE_MAPS_LINK}

Awaiting user verification before sending video evidence.
""")
    else:
        # Full alert with video evidence
        msg["Subject"] = "🚨 Verified Scream - Video Evidence Attached"
        msg.set_content(f"""
🚨 VERIFIED SCREAM ALERT!

Location:
{location}

Google Maps:
{GOOGLE_MAPS_LINK}

Video evidence is attached.
""")

    if video_file and os.path.exists(video_file):
        with open(video_file, "rb") as f:
            msg.add_attachment(f.read(), maintype="video", subtype="mp4", filename=video_file)

    try:
        with smtplib.SMTP_SSL("smtp.gmail.com", 465) as smtp:
            smtp.login(EMAIL_ADDRESS, EMAIL_PASSWORD)
            smtp.send_message(msg)
        print(f"📧 Email sent successfully to: {to_email}", flush=True)
    except Exception as e:
        print(f"❌ Email error while sending to {to_email}:", e)
        traceback.print_exc()

# ------------------ MAIN LOOP ------------------
USER_EMAIL = sys.argv[1] if len(sys.argv) > 1 else None

history = deque(maxlen=MAX_HISTORY)
consecutive = 0

print("🎧 Listening for scream...", flush=True)

while True:
    try:
        # Check if verification_success.flag exists for stage 2 email sending
        if os.path.exists(FLAG_PATH + "verification_success.flag"):
            print("✅ Verification success flag detected.", flush=True)
            video_file = record_video(duration=5)
            send_email(video_file, FIXED_LOCATION_TEXT, USER_EMAIL)
            try:
                os.remove(FLAG_PATH + "verification_success.flag")
                print("🗑️ Removed verification_success.flag", flush=True)
            except Exception as e:
                print("❌ Error removing verification_success.flag:", e, flush=True)
            print("💡 Monitoring continues...\n", flush=True)

        audio = sd.rec(int(DURATION * SAMPLE_RATE), samplerate=SAMPLE_RATE, channels=1)
        sd.wait()

        audio = audio.flatten()

        # 🔊 Increase microphone gain
        audio = audio * 2.0

        # 🔊 RMS-based loudness (more sensitive than peak)
        level = int(np.sqrt(np.mean(audio**2)) * 1000)
        print("LEVEL =", level, flush=True)

        # IGNORE QUIET INPUT
        if level < MIC_SENSITIVITY_THRESHOLD:
            print("🎤 Too quiet → skipped.", flush=True)
            history.append((0, 0.0))
            consecutive = 0
            continue

        label, conf = predict_scream_cnn(audio, SAMPLE_RATE)
        history.append((label, conf))

        # Count only recent consecutive screams
        consecutive = 0
        for l, c in reversed(history):
            if l == 1:
                consecutive += 1
            else:
                break

        avg_conf = np.mean([c for l, c in history if l == 1]) if any(l == 1 for l, c in history) else 0.0
        print(f"Consecutive={consecutive}, AvgConf={avg_conf:.3f}", flush=True)

        if consecutive >= CONSECUTIVE_REQUIRED and avg_conf >= CONF_THRESHOLD:
            print("🚨 SCREAM CONFIRMED!", flush=True)
            print("📍 Sending QUICK LOCATION ALERT...", flush=True)
            send_email(None, FIXED_LOCATION_TEXT, USER_EMAIL)

            print("🔐 Waiting for security verification...", flush=True)

            # Create flag file for verification required
            with open(FLAG_PATH + "verify_required.flag", "w") as f:
                f.write("1")

            history.clear()
            consecutive = 0
            print("💡 Monitoring continues...\n", flush=True)

        else:
            print("✅ No scream detected", flush=True)

    except KeyboardInterrupt:
        print("🛑 Stopped.")
        break
    except Exception as e:
        print("❌ Error:", e)
        traceback.print_exc()