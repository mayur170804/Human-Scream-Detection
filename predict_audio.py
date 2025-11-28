import numpy as np
import sounddevice as sd
import librosa
import queue
from tensorflow.keras.models import load_model
import os
import warnings
import time
import smtplib
from email.message import EmailMessage
import cv2
from urllib.parse import quote
import sys
import sqlite3
from datetime import datetime

# For voice verification
from gtts import gTTS
import playsound
import speech_recognition as sr

# get the email passed from Java
if len(sys.argv) > 1:
    target_email = sys.argv[1]
else:
    target_email = ""
    print("⚠️ No email argument passed from Java. Emails will not be sent.", flush=True)

# Suppress TensorFlow and Python warnings
os.environ['TF_CPP_MIN_LOG_LEVEL'] = '3'
warnings.filterwarnings("ignore")

# Load the trained model
MODEL_PATH = os.path.join("ensemble_predictor", "cnn_scream_model.h5")
model = load_model(MODEL_PATH)

# Audio settings
SAMPLE_RATE = 22050
DURATION = 1  # seconds
BLOCK_SIZE = int(SAMPLE_RATE * DURATION)

# Shared queue to pass audio blocks from callback to main thread
audio_queue = queue.Queue()

def calculate_rms_level(audio_data):
    rms = np.sqrt(np.mean(audio_data**2))
    level = int(min(100, (rms * 10000)))  # Scale RMS to 0–100 range
    print(f"LEVEL: {level}", flush=True)

# ---------- HARD-CODED LOCATION FUNCTION ----------
def get_location_info():
    lat, lng = 12.9327, 77.5707  # approximate coordinates
    print(f"📌 LAT: {lat}", flush=True)
    print(f"📌 LNG: {lng}", flush=True)
    return lat, lng

# ---------- ALERT DATABASE & RED ZONE FUNCTIONS ----------
ALERT_DB = "alerts.db"

# Create table if it doesn't exist
with sqlite3.connect(ALERT_DB) as conn:
    c = conn.cursor()
    c.execute("""
        CREATE TABLE IF NOT EXISTS alerts (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            timestamp TEXT NOT NULL,
            latitude REAL NOT NULL,
            longitude REAL NOT NULL
        )
    """)
    conn.commit()


def save_alert_to_db(lat, lng):
    with sqlite3.connect(ALERT_DB) as conn:
        c = conn.cursor()
        c.execute(
            "INSERT INTO alerts (timestamp, latitude, longitude) VALUES (?, ?, ?)",
            (datetime.now().strftime('%Y-%m-%d %H:%M:%S'), lat, lng)
        )
        conn.commit()


def get_zone_status(lat, lng):
    with sqlite3.connect(ALERT_DB) as conn:
        c = conn.cursor()
        c.execute(
            """
            SELECT COUNT(*) FROM alerts
            WHERE ABS(latitude - ?) < 0.002
            AND ABS(longitude - ?) < 0.002
            """,
            (lat, lng)
        )
        count = c.fetchone()[0]

    if count >= 4:
        return "🔴 RED ZONE"
    elif count >= 2:
        return "🟡 WARNING ZONE"
    else:
        return "🟢 NORMAL ZONE"

# Speak a text message
def speak(text):
    tts = gTTS(text=text, lang='en')
    filename = "question.mp3"
    tts.save(filename)
    playsound.playsound(filename)
    os.remove(filename)

# Listen for the user's spoken answer
def listen_answer(timeout=10):
    r = sr.Recognizer()
    with sr.Microphone() as source:
        print("🎤 Listening for answer...")
        audio = r.listen(source, timeout=timeout)
    try:
        text = r.recognize_google(audio)
        print("User said:", text)
        return text.strip().lower()
    except sr.UnknownValueError:
        print("Could not understand audio")
        return ""
    except sr.RequestError as e:
        print("STT request failed:", e)
        return ""

def get_security_question_answer(username):
    conn = sqlite3.connect("users.db")
    cur = conn.cursor()
    cur.execute("SELECT security_question, security_answer FROM users WHERE username = ?", (username,))
    row = cur.fetchone()
    conn.close()
    if row:
        return row[0], row[1].lower()  # store answer in lower case
    return None, None

# ---------- PREDICTION FUNCTION ----------
def predict_label_from_audio(audio_data, sample_rate=22050):
    mfcc = librosa.feature.mfcc(y=audio_data, sr=sample_rate, n_mfcc=40)

    if mfcc.shape[1] < 174:
        pad_width = 174 - mfcc.shape[1]
        mfcc = np.pad(mfcc, pad_width=((0, 0), (0, pad_width)), mode='constant')
    else:
        mfcc = mfcc[:, :174]

    mfcc = mfcc[..., np.newaxis]
    mfcc = np.expand_dims(mfcc, axis=0)

    probs = model.predict(mfcc, verbose=0)[0]
    confidence = float(probs)
    if confidence >= 0.95:
        label = "Scream"
    else:
        label = "Non-Scream"
    return label, confidence

# ---------- EMAIL FUNCTIONS ----------
def send_email_with_log_file(file_path):
    try:
        if not target_email:
            print("⚠️ No target email found. Skipping email send.", flush=True)
            return  # Stop sending email if no email is available

        msg = EmailMessage()
        msg['Subject'] = '🚨 Scream Detected - Location Log'
        msg['From'] = "mayur.s17084@gmail.com"
        msg['To'] = target_email
        print(f"📨 Sending log mail to: {target_email}", flush=True)
        msg.set_content("A scream was detected. Attached is the location log.")

        with open(file_path, 'rb') as f:
            file_data = f.read()
            file_name = os.path.basename(file_path)

        msg.add_attachment(file_data, maintype='text', subtype='plain', filename=file_name)

        with smtplib.SMTP_SSL('smtp.gmail.com', 465) as smtp:
            smtp.login("mayur.s17084@gmail.com", "dedo jxdz obgr svng")
            smtp.send_message(msg)
        print("📧 Email sent successfully!", flush=True)
    except Exception as e:
        print(f"❌ Failed to send email: {e}", flush=True)


def send_email_with_video(video_path):
    try:
        if not target_email:
            print("⚠️ No target email found. Skipping email send.", flush=True)
            return  # Stop sending email if no email is available

        msg = EmailMessage()
        msg['Subject'] = '🚨 Scream Detected - Video Clip'
        msg['From'] = "mayur.s17084@gmail.com"
        msg['To'] = target_email
        print(f"📨 Sending video mail to: {target_email}", flush=True)
        msg.set_content("Attached is the video clip recorded after a scream detection.")

        with open(video_path, 'rb') as f:
            video_data = f.read()
            video_name = os.path.basename(video_path)

        msg.add_attachment(video_data, maintype='video', subtype='avi', filename=video_name)

        with smtplib.SMTP_SSL('smtp.gmail.com', 465) as smtp:
            smtp.login("mayur.s17084@gmail.com", "dedo jxdz obgr svng")
            smtp.send_message(msg)
        print("📧 Video email sent successfully!", flush=True)
    except Exception as e:
        print(f"❌ Failed to send video email: {e}", flush=True)

# ---------- AUDIO STREAM ----------
def audio_callback(indata, frames, time_info, status):
    if status:
        print("⚠️", status)
    audio_queue.put(indata[:, 0].copy())

def listen_and_predict():
    print("⏳ Initializing audio stream...")
    with sd.InputStream(callback=audio_callback, channels=1, samplerate=SAMPLE_RATE, blocksize=BLOCK_SIZE):
        print("🎙️ Listening for screams... (Press Ctrl+C to stop)")
        try:
            while True:
                if not audio_queue.empty():
                    audio_data = audio_queue.get()
                    rms = np.sqrt(np.mean(audio_data**2))
                    calculate_rms_level(audio_data)
                    if rms > 0.02:
                        label, conf = predict_label_from_audio(audio_data)
                        print(label, flush=True)

                        if label == "Scream":
                            lat, lng = get_location_info()
                            # Perform voice-based verification
                            # Replace target_email or session username as needed
                            username = target_email.split('@')[0] if target_email else "default_user"
                            question, correct_answer = get_security_question_answer(username)
                            if question and correct_answer:
                                speak(f"Security question: {question}")
                                user_answer = listen_answer()
                                if user_answer == correct_answer:
                                    print("✅ Verification passed", flush=True)
                                else:
                                    print("❌ Verification failed, alert not sent", flush=True)
                                    continue  # skip sending alert if verification fails

                            # Save to alerts database
                            save_alert_to_db(lat, lng)

                            # Get zone status
                            zone_status = get_zone_status(lat, lng)
                            print(f"🚧 ZONE STATUS: {zone_status}", flush=True)

                            print(f"🚨 Scream detected at {time.strftime('%H:%M:%S')}!")
                            print(f"📌 LAT: {lat}", flush=True)
                            print(f"📌 LNG: {lng}", flush=True)

                            # Log the timestamp, zone status, lat, lng, and Google Maps URL to a text file
                            timestamp = time.strftime('%Y-%m-%d %H:%M:%S')
                            maps_url = f"https://www.google.com/maps/search/?api=1&query={lat},{lng}"
                            with open("scream_location_log.txt", "a") as f:
                                f.write(f"{timestamp} - {zone_status} - LAT: {lat} - LNG: {lng} - Map: {maps_url}\n")

                            send_email_with_log_file("scream_location_log.txt")
                    else:
                        print("🔇 Too quiet - skipping", flush=True)
        except KeyboardInterrupt:
            print("\n🛑 Stopped listening.")

if __name__ == "__main__":
    listen_and_predict()