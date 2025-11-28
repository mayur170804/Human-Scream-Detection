import java.io.*;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public class AudioMonitorScreen extends JFrame {

    private Process recordProcess;
    private Thread readingThread;

    private JLabel predictionLabel = new JLabel("Prediction: None");
    private JLabel locationLabel = new JLabel("Location: N/A");
    private JLabel zoneLabel = new JLabel("Zone: N/A");
    private JLabel statusLabel = new JLabel("Status: Idle");

    private boolean isManualLogout = false;
    private boolean isVerifying = false;

    private String userEmail = null;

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
            String username = br.readLine();
            if (username != null && !username.equalsIgnoreCase("false")) {
                userEmail = DatabaseManager.getUserEmail(username.trim());
                System.out.println("📧 Alert email loaded for user: " + userEmail);
            }
        } catch (Exception ex) {
            System.out.println("⚠️ Could not load user email: " + ex.getMessage());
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
                            if ((lineCopy.contains("🚨 Scream detected") || lineCopy.equalsIgnoreCase("Scream"))
                                    && !isVerifying) {

                                SwingUtilities.invokeLater(() -> {
                                    isVerifying = true;

                                    predictionLabel.setForeground(Color.RED);
                                    predictionLabel.setText("Prediction: Scream");

                                    if (userEmail != null) {
                                        String question = DatabaseManager.getSecurityQuestion(userEmail);
                                        String correctAnswer = DatabaseManager.getSecurityAnswer(userEmail);

                                        boolean verified = verifySecurityQuestion(question, correctAnswer);

                                        if (verified) {
                                            System.out.println("✅ User verified successfully in Java UI");
                                            openMapButton.setEnabled(true);
                                            zoneLabel.setText("Zone: 🔴 RED ZONE");
                                            zoneLabel.setForeground(Color.RED);
                                        } else {
                                            System.out.println("❌ User verification failed in Java UI");
                                            predictionLabel.setForeground(new Color(0, 128, 0));
                                            predictionLabel.setText("Prediction: Non-Scream");
                                            zoneLabel.setText("Zone: 🟢 NORMAL ZONE");
                                            zoneLabel.setForeground(Color.BLACK);

                                            JOptionPane.showMessageDialog(
                                                    AudioMonitorScreen.this,
                                                    "❌ Security verification failed. Alert not sent."
                                            );
                                        }
                                    }

                                    isVerifying = false;
                                });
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

    public boolean verifySecurityQuestion(String question, String correctAnswer) {

        String userAnswer = JOptionPane.showInputDialog(
                this,
                "Security Question:\n" + question,
                "Verify User",
                JOptionPane.QUESTION_MESSAGE
        );

        if (userAnswer == null) return false;
        return userAnswer.trim().equalsIgnoreCase(correctAnswer.trim());
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(AudioMonitorScreen::new);
    }
}