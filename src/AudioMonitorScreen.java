    // Shared flag path between Java and Python
import java.io.*;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import javax.sound.sampled.*;

public class AudioMonitorScreen extends JFrame {

    private static final String FLAG_PATH = "/Users/mayur/IdeaProjects/backup/";

    private Process recordProcess;
    private Thread readingThread;

    private JLabel predictionLabel = new JLabel("Prediction: None");
    private JLabel locationLabel = new JLabel("Location: N/A");
    private JLabel zoneLabel = new JLabel("Zone: N/A");
    private JLabel statusLabel = new JLabel("Status: Idle");

    private boolean isManualLogout = false;
    private boolean isVerifying = false;

    private String userEmail = null;
    private String username = null;
    private String storedAnswer = null;
    private String storedQuestion = null;

    private static final String FIXED_LOCATION_NAME =
            "Uttarahalli Main Rd, 5th Stage, Rajarajeshwari Nagar, Bengaluru, Karnataka 560098";
    private static final String FIXED_MAP_QUERY =
            "Uttarahalli Main Road, 5th Stage, Rajarajeshwari Nagar, Bengaluru";

    public AudioMonitorScreen() {

        setTitle("Audio Recognition Dashboard");
        setSize(520, 430);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        // Load user from session file
        try (BufferedReader br = new BufferedReader(new FileReader("session.txt"))) {
            username = br.readLine();
            if (username != null && !username.equalsIgnoreCase("false")) {
                userEmail = DatabaseManager.getUserEmail(username.trim());
                storedAnswer = DatabaseManager.getSecurityAnswer(username.trim());
                storedQuestion = DatabaseManager.getSecurityQuestion(username.trim());
                System.out.println("📧 Alert email loaded for user: " + userEmail);
                System.out.println("🔒 Security question: " + storedQuestion);
                System.out.println("🔑 Security answer: " + storedAnswer);
            }
        } catch (Exception ex) {
            System.out.println("⚠️ Could not load user info: " + ex.getMessage());
        }

        // When window closes
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent we) {
                if (isManualLogout) {
                    WelcomeScreen.showWelcome();
                }
            }
        });

        JPanel panel = new JPanel();
        panel.setBackground(new Color(250, 250, 250));
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));

        JLabel title = new JLabel("🎧 Audio Recognition Dashboard");
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        title.setFont(new Font("Segoe UI", Font.BOLD, 24));
        title.setBorder(BorderFactory.createEmptyBorder(20, 0, 30, 0));
        title.setForeground(new Color(50, 50, 50));
        panel.add(title);

        predictionLabel.setFont(new Font("Segoe UI", Font.BOLD, 16));
        predictionLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(predictionLabel);

        panel.add(Box.createRigidArea(new Dimension(0, 10)));

        locationLabel.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        locationLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(locationLabel);

        panel.add(Box.createRigidArea(new Dimension(0, 5)));

        zoneLabel.setFont(new Font("Segoe UI", Font.BOLD, 15));
        zoneLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        zoneLabel.setForeground(Color.DARK_GRAY);
        panel.add(zoneLabel);

        JButton openMapButton = createStyledButton("Open in Google Maps", new Color(33, 150, 243));
        openMapButton.setAlignmentX(Component.CENTER_ALIGNMENT);
        openMapButton.setEnabled(false);
        panel.add(Box.createRigidArea(new Dimension(0, 10)));
        panel.add(openMapButton);

        statusLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        statusLabel.setFont(new Font("Segoe UI", Font.ITALIC, 12));
        panel.add(Box.createRigidArea(new Dimension(0, 10)));
        panel.add(statusLabel);

        JButton startButton = createStyledButton("Start Recognition", new Color(76, 175, 80));
        JButton stopButton = createStyledButton("Stop Recognition", new Color(244, 67, 54));
        JButton logoutButton = createStyledButton("Logout", new Color(120, 144, 156));

        // ================== START ==================
        startButton.addActionListener(e -> {
            try {
                ProcessBuilder pb = new ProcessBuilder(
                        "/Users/mayur/IdeaProjects/backup/.venv/bin/python",
                        "predict_audio.py",
                        userEmail
                );

                pb.directory(new File("/Users/mayur/IdeaProjects/backup"));
                pb.redirectErrorStream(true);
                recordProcess = pb.start();

                System.out.println("🔊 Python process started: " + recordProcess.info());

                SwingUtilities.invokeLater(() -> {
                    title.setText("🎙️ Listening...");
                    statusLabel.setText("Status: Listening...");
                    predictionLabel.setText("Prediction: None");
                    predictionLabel.setForeground(Color.DARK_GRAY);
                    locationLabel.setText("Location: N/A");
                    zoneLabel.setText("Zone: N/A");
                    zoneLabel.setForeground(Color.DARK_GRAY);
                    openMapButton.setEnabled(false);
                });

                readingThread = new Thread(() -> {
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(recordProcess.getInputStream()))) {

                        String outputLine;
                        while ((outputLine = reader.readLine()) != null) {

                            System.out.println("Python output: " + outputLine);
                            final String lineCopy = outputLine.trim();

                            // 🔴 SCREAM DETECTED
                            if ((lineCopy.contains("🚨 SCREAM CONFIRMED!") || lineCopy.equalsIgnoreCase("Scream"))
                                    && !isVerifying) {
                                isVerifying = true;
                                // Stage 1: Immediately update dashboard and show/send location
                                SwingUtilities.invokeLater(() -> {
                                    predictionLabel.setForeground(Color.RED);
                                    predictionLabel.setText("Prediction: Scream detected");
                                    locationLabel.setText("📍 Location: " + FIXED_LOCATION_NAME);
                                    openMapButton.setEnabled(true);
                                    zoneLabel.setText("Zone: 🔴 RED ZONE");
                                    zoneLabel.setForeground(Color.RED);
                                    statusLabel.setText("Status: Scream detected! Awaiting verification...");
                                });
                                // Stage 2: Prompt user with security question and verify spoken answer (blocking)
                                new Thread(() -> {
                                    boolean verificationResult = false;
                                    if (username != null && storedAnswer != null) {
                                        try {
                                            verificationResult = verifySpokenAnswer();
                                        } catch (Exception ex) {
                                            ex.printStackTrace();
                                            final String errMsg = ex.getMessage();
                                            SwingUtilities.invokeLater(() -> {
                                                statusLabel.setText("Status: Verification error.");
                                                JOptionPane.showMessageDialog(
                                                        AudioMonitorScreen.this,
                                                        "❌ Error during verification: " + errMsg
                                                );
                                            });
                                        }
                                    }
                                    if (verificationResult) {
                                        System.out.println("✅ Correct answer — Python will send full video alert.");
                                        // Let Python handle video alert and email sending after verification
                                        SwingUtilities.invokeLater(() -> {
                                            statusLabel.setText("Status: Awaiting verification and alert sent by Python.");
                                            JOptionPane.showMessageDialog(
                                                    AudioMonitorScreen.this,
                                                    "✅ Security answer correct. Video + location alert will be sent by Python."
                                            );
                                        });
                                    } else {
                                        System.out.println("❌ Incorrect answer — no video alert sent.");
                                        SwingUtilities.invokeLater(() -> {
                                            predictionLabel.setForeground(new Color(0, 128, 0));
                                            predictionLabel.setText("Prediction: Scream verification failed");
                                            zoneLabel.setText("Zone: 🟠 VERIFICATION FAILED");
                                            zoneLabel.setForeground(new Color(255, 140, 0));
                                            statusLabel.setText("Status: Verification failed. No video sent.");
                                            JOptionPane.showMessageDialog(
                                                    AudioMonitorScreen.this,
                                                    "❌ Security answer mismatch. No video alert sent."
                                            );
                                        });
                                    }
                                    isVerifying = false;
                                }).start();
                            }

                            // 📍 LOCATION
                            else if (lineCopy.contains("📌 LAT") || lineCopy.contains("📌 LNG") || lineCopy.contains("📍")) {
                                SwingUtilities.invokeLater(() ->
                                        locationLabel.setText("📍 Location: " + FIXED_LOCATION_NAME)
                                );
                            }

                            // ✅ NON-SCREAM
                            else if (lineCopy.equalsIgnoreCase("Non-Scream")
                                    || lineCopy.toLowerCase().contains("non-scream")) {
                                SwingUtilities.invokeLater(() -> {
                                    predictionLabel.setForeground(new Color(0, 128, 0));
                                    predictionLabel.setText("Prediction: Non-Scream");
                                });
                            }
                        }
                    } catch (Exception ex) {
                        ex.printStackTrace();
                    }
                });

                readingThread.start();
                JOptionPane.showMessageDialog(this, "🎙️ Real-time recognition started...");

            } catch (Exception ex) {
                ex.printStackTrace();
                JOptionPane.showMessageDialog(this, "❌ Failed to start recognition: " + ex.getMessage());
            }
        });

        // ================== STOP ==================
        stopButton.addActionListener(e -> {
            try {
                if (recordProcess != null && recordProcess.isAlive()) {
                    recordProcess.destroy();
                    recordProcess.waitFor();

                    if (readingThread != null) {
                        readingThread.interrupt();
                    }

                    predictionLabel.setText("Prediction: None");
                    locationLabel.setText("Location: N/A");
                    zoneLabel.setText("Zone: N/A");
                    zoneLabel.setForeground(Color.DARK_GRAY);
                    openMapButton.setEnabled(false);

                    title.setText("🎧 Audio Recognition Dashboard");
                    statusLabel.setText("Status: Stopped");

                    JOptionPane.showMessageDialog(this, "🛑 Recognition stopped.");
                }
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        });

        // ================== LOGOUT ==================
        logoutButton.addActionListener(e -> {
            int confirm = JOptionPane.showConfirmDialog(
                    this, "Are you sure you want to logout?", "Logout", JOptionPane.YES_NO_OPTION
            );

            if (confirm == JOptionPane.YES_OPTION) {
                isManualLogout = true;
                dispose();
                try (BufferedWriter writer = new BufferedWriter(new FileWriter("session.txt"))) {
                    writer.write("false");
                } catch (IOException ex) {
                    ex.printStackTrace();
                }
            }
        });

        // ================== MAP ==================
        openMapButton.addActionListener(e -> {
            try {
                String encodedLocation = URLEncoder.encode(FIXED_MAP_QUERY, StandardCharsets.UTF_8.toString());
                URI uri = new URI("https://www.google.com/maps/search/?api=1&query=" + encodedLocation);
                Desktop.getDesktop().browse(uri);
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        });

        panel.add(startButton);
        panel.add(Box.createRigidArea(new Dimension(0, 15)));
        panel.add(stopButton);
        panel.add(Box.createRigidArea(new Dimension(0, 15)));
        panel.add(logoutButton);

        add(panel);
        setVisible(true);
    }

    private JButton createStyledButton(String text, Color bgColor) {
        JButton button = new JButton(text);

        button.setAlignmentX(Component.CENTER_ALIGNMENT);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBackground(bgColor);
        button.setForeground(Color.WHITE);
        button.setFont(new Font("Segoe UI", Font.BOLD, 16));
        button.setPreferredSize(new Dimension(280, 45));
        button.setMaximumSize(new Dimension(280, 45));
        button.setBorder(BorderFactory.createEmptyBorder(10, 20, 10, 20));
        button.setOpaque(true);

        return button;
    }

    private boolean recordVerificationAudio() {
        try {
            AudioFormat format = new AudioFormat(16000, 16, 1, true, false);
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);

            if (!AudioSystem.isLineSupported(info)) {
                JOptionPane.showMessageDialog(this, "Microphone not supported.");
                return false;
            }

            // Display the stored security question before recording, and wait for user to click OK
            String questionMsg = "🔒 Security Question:\n" + (storedQuestion != null ? storedQuestion : "N/A") +
                    "\n\n🎤 Please speak your security answer after clicking OK. Recording will be for 5 seconds.";
            try {
                // Ensure dialog is shown on EDT and blocks until user clicks OK
                SwingUtilities.invokeAndWait(() -> JOptionPane.showMessageDialog(this, questionMsg));
            } catch (Exception e) {
                e.printStackTrace();
                JOptionPane.showMessageDialog(this, "❌ Error showing security question dialog: " + e.getMessage());
                return false;
            }

            TargetDataLine mic = (TargetDataLine) AudioSystem.getLine(info);
            mic.open(format);
            mic.start();

            File wavFile = new File("verify_voice.wav");
            AudioInputStream audioStream = new AudioInputStream(mic);

            // Record synchronously for 5 seconds
            int recordTimeMs = 5000;
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            long end = System.currentTimeMillis() + recordTimeMs;
            try {
                while (System.currentTimeMillis() < end) {
                    int numBytes = audioStream.read(buffer, 0, buffer.length);
                    if (numBytes > 0) {
                        baos.write(buffer, 0, numBytes);
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
                JOptionPane.showMessageDialog(this, "❌ Error during audio recording: " + e.getMessage());
                mic.stop();
                mic.close();
                return false;
            }
            mic.stop();
            mic.close();
            // Write recorded bytes to WAV file
            try (ByteArrayInputStream bais = new ByteArrayInputStream(baos.toByteArray())) {
                AudioInputStream ais = new AudioInputStream(bais, format, baos.size() / format.getFrameSize());
                AudioSystem.write(ais, AudioFileFormat.Type.WAVE, wavFile);
            }
            return true;
        } catch (Exception ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(this, "❌ Error during audio verification: " + ex.getMessage());
            return false;
        }
    }

    private boolean verifySpokenAnswer() {
        try {
            if (storedAnswer == null) {
                JOptionPane.showMessageDialog(this, "❌ No stored security answer. Cannot verify.");
                return false;
            }

            boolean recorded = recordVerificationAudio();
            if (!recorded) return false;

            // Create the verification flag for Python to recognize verification is required
            File verifyRequiredFlag = new File(FLAG_PATH + "verify_required.flag");
            verifyRequiredFlag.createNewFile();

            // Convert recorded audio to text
            String spokenAnswer = convertSpeechToText("verify_voice.wav");
            System.out.println("Spoken answer: " + spokenAnswer);

            // Use normalized and fuzzy matching
            String normSpoken = normalize(spokenAnswer.trim());
            String normStored = normalize(storedAnswer.trim());
            // Allow fuzzy match: spoken answer contains stored answer
            boolean match = normSpoken.contains(normStored) || normStored.contains(normSpoken);
            System.out.println("Normalized spoken: " + normSpoken);
            System.out.println("Normalized stored: " + normStored);
            System.out.println("Fuzzy match: " + match);

            // If verification was successful, write the success flag (for Python)
            if (match) {
                File verificationSuccessFlag = new File(FLAG_PATH + "verification_success.flag");
                verificationSuccessFlag.createNewFile();
            }
            return match;

        } catch (Exception ex) {
            ex.printStackTrace();
            return false;
        }
    }

    // Helper to normalize text: remove non-alphanumeric and lowercase
    private String normalize(String text) {
        if (text == null) return "";
        return text.replaceAll("[^a-zA-Z0-9]", "").toLowerCase();
    }

    // Speech-to-text conversion using Whisper (calls external Python script)
    private String convertSpeechToText(String audioFilePath) {
        try {
            ProcessBuilder pb = new ProcessBuilder(
                    "python",
                    "speech_to_text.py",
                    audioFilePath
            );
            pb.redirectErrorStream(true);
            Process process = pb.start();

            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append(" ");
            }

            process.waitFor();
            return sb.toString().trim();

        } catch (Exception e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(this, "❌ Error in speech-to-text: " + e.getMessage());
            return "";
        }
    }


    public static void main(String[] args) {
        SwingUtilities.invokeLater(AudioMonitorScreen::new);
    }
}