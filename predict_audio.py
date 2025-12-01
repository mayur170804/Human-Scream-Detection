import numpy as np
import sounddevice as sd
import librosa
import smtplib
import os
import sys
import time
import cv2
import mimetypes

from email.message import EmailMessage

# ============ CONFIG =================

EMAIL_ADDRESS = "mayur.s17084@gmail.com"      # Sender Gmail (must be your Gmail address)
EMAIL_PASSWORD = "wfwh mpmt togt nhst"   # 16-character Gmail App Password

# IMPORTANT:
# 1. Go to Google Account → Security → Enable 2‑Step Verification.
# 2. Generate App Password for "Mail" → "Other (Custom)".
# 3. Paste that 16‑character password in EMAIL_PASSWORD above.
# Do NOT use your normal Gmail login password here.

FIXED_LOCATION_TEXT = "Uttarahalli Main Rd, 5th Stage, Rajarajeshwari Nagar, Bengaluru, Karnataka 560098"
GOOGLE_MAPS_LINK = "https://www.google.com/maps/place/68,+Dr.Vishnuvardhan+Rd,+5th+Stage,+Srinivaspura,+Bengaluru,+Karnataka+560098"

DURATION = 2      # Seconds to capture audio
SAMPLE_RATE = 22050
THRESHOLD = 0.3   # Change if needed

# Get USER EMAIL from Java
if len(sys.argv) > 1:
    USER_EMAIL = sys.argv[1]
else:
    USER_EMAIL = None

if "--quick" in sys.argv:
    location_text = sys.argv[2]
    to_email = sys.argv[3]
    send_quick_location_email(to_email, location_text)
    sys.exit(0)

print(f"📧 Target email: {USER_EMAIL}", flush=True)


# ============ VIDEO RECORDING =================

def record_video(filename="evidence.mp4", duration=5):
    # Ensure unique filename if file exists
    base, ext = os.path.splitext(filename)
    counter = 1
    while os.path.exists(filename):
        filename = f"{base}_{counter}{ext}"
        counter += 1

    print("🎥 Turning on camera for evidence...", flush=True)
    cap = cv2.VideoCapture(0)
    if not cap.isOpened():
        print("❌ Camera not accessible", flush=True)
        return None

    ret, frame = cap.read()
    if not ret:
        print("❌ Could not read from camera", flush=True)
        return None

    # Reduce resolution and FPS to decrease file size for email
    out_width, out_height = 320, 240
    fourcc = cv2.VideoWriter_fourcc(*'mp4v')
    out = cv2.VideoWriter(filename, fourcc, 15.0, (out_width, out_height))

    start_time = time.time()
    while int(time.time() - start_time) < duration:
        ret, frame = cap.read()
        if not ret:
            break
        resized_frame = cv2.resize(frame, (out_width, out_height))
        out.write(resized_frame)

    cap.release()
    out.release()
    print(f"✅ Video evidence saved as {filename}", flush=True)
    return filename


# ============ AUDIO FEATURE EXTRACTION =================

def extract_features(audio, sr):
    mfccs = librosa.feature.mfcc(y=audio, sr=sr, n_mfcc=40)
    mfcc_scaled = np.mean(mfccs.T, axis=0)
    return mfcc_scaled.reshape(1, -1)


# ============ FAKE MODEL (Replace with your real model) =================

def predict_scream(audio, sr):
    features = extract_features(audio, sr)

    volume = np.max(np.abs(audio))
    if volume > THRESHOLD:
        return "Scream"
    else:
        return "Non-Scream"


# ============ EMAIL FUNCTION =================

def send_email(video_file, location_text, to_email):

    if to_email is None or to_email == "null":
        print("⚠️ No valid email address. Skipping email.", flush=True)
        return

    msg = EmailMessage()
    msg['Subject'] = "🚨 Scream Detected - Evidence Attached"
    msg['From'] = EMAIL_ADDRESS
    msg['To'] = to_email

    timestamp = time.strftime("%Y-%m-%d %H:%M:%S")
    msg.set_content(f"""
🚨 SCREAM DETECTED!

Time: {timestamp}

Location:
{location_text}

Google Maps Link:
{GOOGLE_MAPS_LINK}

A 5-second video is attached as evidence.
""")

    if video_file and os.path.exists(video_file):
        with open(video_file, "rb") as f:
            file_data = f.read()

        msg.add_attachment(file_data,
                           maintype="video",
                           subtype="mp4",
                           filename=video_file)

    with smtplib.SMTP_SSL("smtp.gmail.com", 465) as smtp:
        smtp.login(EMAIL_ADDRESS, EMAIL_PASSWORD)
        smtp.send_message(msg)

    print("📧 Email + video evidence sent successfully!", flush=True)

def send_quick_location_email(to_email, location_text):

    if to_email is None or to_email == "null":
        print("⚠️ No valid email address. Skipping quick alert.", flush=True)
        return

    msg = EmailMessage()
    msg['Subject'] = "⚠️ Scream Detected - Quick Location Alert"
    msg['From'] = EMAIL_ADDRESS
    msg['To'] = to_email

    timestamp = time.strftime("%Y-%m-%d %H:%M:%S")
    msg.set_content(f"""
⚠️ SCREAM DETECTED!

Time: {timestamp}

Location:
{location_text}

Google Maps Link:
{GOOGLE_MAPS_LINK}

*Video evidence will be sent once user voice is verified.*
""")

    with smtplib.SMTP_SSL("smtp.gmail.com", 465) as smtp:
        smtp.login(EMAIL_ADDRESS, EMAIL_PASSWORD)
        smtp.send_message(msg)

    print("📧 Quick location email sent successfully!", flush=True)


# ============ MAIN LOOP =================

print("🎙️ Listening for scream... (Press Ctrl+C to stop)", flush=True)

while True:
    try:
        # Record audio
        audio = sd.rec(int(DURATION * SAMPLE_RATE),
                       samplerate=SAMPLE_RATE,
                       channels=1)
        sd.wait()

        audio = audio.flatten()

        # Calculate audio level
        audio_level = np.max(np.abs(audio)) * 100
        print(f"LEVEL: {int(audio_level)}", flush=True)

        # Predict
        result = predict_scream(audio, SAMPLE_RATE)

        # Print for Java UI
        print(result, flush=True)

        # If scream detected → ACTION
        if result == "Scream":
            print("🚨 Scream detected!", flush=True)
            timestamp = time.strftime("%Y-%m-%d %H:%M:%S")
            print(f"🕒 Time: {timestamp}", flush=True)
            print(f"📍 Location: {FIXED_LOCATION_TEXT}", flush=True)

            # Record 5-second video
            video_file = record_video("evidence.mp4", 5)

            # Send alert email
            send_email(video_file, FIXED_LOCATION_TEXT, USER_EMAIL)

            # Continue listening immediately without stopping
            print("💡 Continuing real-time audio monitoring...", flush=True)

        else:
            print("✅ No danger detected", flush=True)

    except KeyboardInterrupt:
        print("🛑 Stopped by user", flush=True)
        break

    except Exception as e:
        print("❌ Error:", str(e), flush=True)