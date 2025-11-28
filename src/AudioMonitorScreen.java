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
    private JLabel locationLabel = new JLabel("N/A");
    private JLabel zoneLabel = new JLabel("Zone: N/A");
    private JLabel statusLabel = new JLabel("Status: Idle");
    private boolean isManualLogout = false;
    private String userEmail = null;
private static final String FIXED_LOCATION_NAME = "Uttarahalli Main Rd, 5th Stage, Rajarajeshwari Nagar, Bengaluru, Karnataka 560098";
    private static final String FIXED_MAP_QUERY = "Uttarahalli Main Road, 5th Stage, Rajarajeshwari Nagar, Bengaluru";

    public AudioMonitorScreen() {
        setTitle("Audio Recognition Dashboard");
        setSize(520, 430);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        try (BufferedReader br = new BufferedReader(new FileReader("session.txt"))) {
            String username = br.readLine();
            if (username != null && !username.equalsIgnoreCase("false")) {
                userEmail = DatabaseManager.getUserEmail(username.trim());
                System.out.println("📧 Alert email loaded for user: " + userEmail);
            }
        } catch (Exception ex) {
            System.out.println("⚠️ Could not load user email: " + ex.getMessage());
        }

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent we) {
                if (isManualLogout) {
                    WelcomeScreen.showWelcome();
                }
            }
        });

        JPanel panel = new JPanel();
        panel.setBackground(new Color(250, 250, 250)); // Very light background
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));

        JLabel title = new JLabel("🎧 Audio Recognition Dashboard");
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        title.setFont(new Font("Segoe UI", Font.BOLD, 24));
        title.setBorder(BorderFactory.createEmptyBorder(20, 0, 30, 0));
        title.setForeground(new Color(50, 50, 50)); // Dark gray text
        panel.add(title);

        predictionLabel.setFont(new Font("Segoe UI", Font.PLAIN, 16));
        predictionLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(Box.createRigidArea(new Dimension(0, 10)));
        panel.add(predictionLabel);
        locationLabel.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        locationLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        locationLabel.setText("N/A");
        panel.add(Box.createRigidArea(new Dimension(0, 0)));
        panel.add(locationLabel);

        zoneLabel.setFont(new Font("Segoe UI", Font.BOLD, 15));
        zoneLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        zoneLabel.setText("Zone: N/A");
        zoneLabel.setForeground(Color.DARK_GRAY);
        panel.add(Box.createRigidArea(new Dimension(0, 5)));
        panel.add(zoneLabel);

        JButton openMapButton = createStyledButton("Open in Google Maps", new Color(33, 150, 243)); // Blue
        openMapButton.setAlignmentX(Component.CENTER_ALIGNMENT);
        openMapButton.setEnabled(false);
        panel.add(Box.createRigidArea(new Dimension(0, 10)));
        panel.add(openMapButton);

        statusLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        statusLabel.setFont(new Font("Segoe UI", Font.ITALIC, 12));
        panel.add(Box.createRigidArea(new Dimension(0, 10)));
        panel.add(statusLabel);

        JButton startButton = createStyledButton("Start Recognition", new Color(76, 175, 80));  // Green
        JButton stopButton = createStyledButton("Stop Recognition", new Color(244, 67, 54));    // Red
        JButton logoutButton = createStyledButton("Logout", new Color(120, 144, 156));          // Gray-blue

        // Action listeners
        startButton.addActionListener(e -> {
            try {
                ProcessBuilder pb = new ProcessBuilder(
                        "/Users/mayur/IdeaProjects/projects/prediction/.venv/bin/python",
                        "predict_audio.py",
                        userEmail  // pass the email as an argument
                );
                pb.directory(new File("/Users/mayur/IdeaProjects/backup")); // Run predict_audio.py from backup folder
                pb.redirectErrorStream(true);
                recordProcess = pb.start();
                System.out.println("🔊 Python process started: " + recordProcess.info());
                SwingUtilities.invokeLater(() -> {
                    title.setText("🎙️ Listening...");
                    statusLabel.setText("Status: Listening...");
                    predictionLabel.setText("Prediction: None");
                    locationLabel.setText("N/A");
                    zoneLabel.setText("Zone: N/A");
                    zoneLabel.setForeground(Color.DARK_GRAY);
                    openMapButton.setEnabled(false);
                });

                readingThread = new Thread(() -> {
                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(recordProcess.getInputStream()))) {
                        String outputLine;
                        while ((outputLine = reader.readLine()) != null) {
                            System.out.println("Python output: " + outputLine);
                            try (BufferedWriter logWriter = new BufferedWriter(new FileWriter("AudioMonitorLog.txt", true))) {
                                String timestamp = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new java.util.Date());
                                logWriter.write(timestamp + " - " + outputLine);
                                logWriter.newLine();
                            } catch (IOException we) {
                                we.printStackTrace();
                            }
                            final String lineCopy = outputLine;
                            SwingUtilities.invokeLater(() -> {
                                if (lineCopy.contains("🚨 Scream detected")) {
                                    predictionLabel.setText("Prediction: Scream");
                                    openMapButton.setEnabled(true);
                                }
                                else if (lineCopy.contains("📌 LAT") || lineCopy.contains("📌 LNG")) {
                                    locationLabel.setText("📍 Location: " + FIXED_LOCATION_NAME);
                                }
                                else if (lineCopy.contains("🚧 ZONE STATUS")) {
                                    if (lineCopy.contains("RED")) {
                                        zoneLabel.setText("Zone: 🔴 RED ZONE");
                                        zoneLabel.setForeground(Color.RED);
                                    }
                                    else if (lineCopy.contains("WARNING")) {
                                        zoneLabel.setText("Zone: 🟡 WARNING ZONE");
                                        zoneLabel.setForeground(new Color(255, 140, 0)); // orange
                                    }
                                    else {
                                        zoneLabel.setText("Zone: 🟢 NORMAL ZONE");
                                        zoneLabel.setForeground(new Color(0, 128, 0)); // green
                                    }
                                }
                                else if (lineCopy.toLowerCase().contains("non-scream")) {
                                    predictionLabel.setText("Prediction: Non-Scream");
                                }
                            });
                        }
                    } catch (IOException ex) {
                        ex.printStackTrace();
                    }
                });
                readingThread.start();

                SwingUtilities.invokeLater(() ->
                    JOptionPane.showMessageDialog(this, "🎙️ Real-time recognition started...")
                );
            } catch (Exception ex) {
                ex.printStackTrace();
                JOptionPane.showMessageDialog(this, "❌ Failed to start recognition: " + ex.getMessage());
            }
        });
        stopButton.addActionListener(e -> {
            try {
                if (recordProcess != null && recordProcess.isAlive()) {
                    System.out.println("🛑 Terminating Python process...");
                    recordProcess.destroy();
                    recordProcess.waitFor();
                    recordProcess = null;
                    if (readingThread != null && readingThread.isAlive()) {
                        readingThread.interrupt();
                    }
                    readingThread = null;
                    predictionLabel.setText("Prediction: None");
                    locationLabel.setText("N/A");
                    zoneLabel.setText("Zone: N/A");
                    zoneLabel.setForeground(Color.DARK_GRAY);
                    openMapButton.setEnabled(false);
                    JOptionPane.showMessageDialog(this, "🛑 Recognition stopped.");
                    SwingUtilities.invokeLater(() -> {
                        title.setText("🎧 Audio Recognition Dashboard");
                        statusLabel.setText("Status: Stopped");
                    });
                } else {
                    JOptionPane.showMessageDialog(this, "⚠️ No recognition is running.");
                }
            } catch (Exception ex) {
                ex.printStackTrace();
                JOptionPane.showMessageDialog(this, "❌ Failed to stop recognition: " + ex.getMessage());
            }
        });
        logoutButton.addActionListener(e -> {
            int confirm = JOptionPane.showConfirmDialog(this, "Are you sure you want to logout?", "Logout", JOptionPane.YES_NO_OPTION);
            if (confirm == JOptionPane.YES_OPTION) {
                isManualLogout = true;
                dispose();
                try (BufferedWriter writer = new BufferedWriter(new FileWriter("session.txt"))) {
                    writer.write("false");
                } catch (IOException ioException) {
                    ioException.printStackTrace();
                }
            }
        });

        openMapButton.addActionListener(e -> {
            try {
                String encodedLocation = URLEncoder.encode(FIXED_MAP_QUERY, StandardCharsets.UTF_8.toString());
                URI uri = new URI("https://www.google.com/maps/search/?api=1&query=" + encodedLocation);
                Desktop.getDesktop().browse(uri);
            } catch (Exception ex) {
                ex.printStackTrace();
                JOptionPane.showMessageDialog(this, "❌ Failed to open Google Maps: " + ex.getMessage());
            }
        });

        // Add buttons with spacing
        panel.add(startButton);
        panel.add(Box.createRigidArea(new Dimension(0, 15)));
        panel.add(stopButton);
        panel.add(Box.createRigidArea(new Dimension(0, 15)));
        panel.add(logoutButton);

        add(panel);
        setVisible(true);
    }

    private JButton createStyledButton(String text, Color bgColor) {
        JButton button = new JButton(text) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                // Optional shimmer/shine effect (fake ripple)
                Graphics2D g2 = (Graphics2D) g;
                g2.setColor(new Color(255, 255, 255, 40));
                g2.fillRoundRect(0, 0, getWidth(), getHeight() / 2, 20, 20);
            }
        };

        button.setAlignmentX(Component.CENTER_ALIGNMENT);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBackground(bgColor);
        button.setForeground(Color.WHITE);
        button.setFont(new Font("Segoe UI", Font.BOLD, 16));
        button.setPreferredSize(new Dimension(280, 45));
        button.setMaximumSize(new Dimension(280, 45));
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(bgColor.darker(), 1, true),
                BorderFactory.createEmptyBorder(10, 20, 10, 20)
        ));
        button.setOpaque(true);

        // Hover effects
        button.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent evt) {
                button.setBackground(bgColor.darker());
                button.setForeground(Color.WHITE);
            }

            public void mouseExited(MouseEvent evt) {
                button.setBackground(bgColor);
                button.setForeground(Color.WHITE);
            }
        });

        return button;
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            AudioMonitorScreen screen = new AudioMonitorScreen();
            screen.setVisible(true);
        });
    }
}
