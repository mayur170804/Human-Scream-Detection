import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.io.*;
import javax.sound.sampled.*;
import com.sun.speech.freetts.Voice;
import com.sun.speech.freetts.VoiceManager;
import com.google.gson.Gson;

public class RegisterScreen extends JFrame {

    private JPasswordField passwordField;
    private JPasswordField confirmPasswordField;
    private JProgressBar strengthBar;
    private JLabel strengthLabel;
    private JComboBox<String> securityQuestionCombo;
    private JTextField securityAnswerField;
    private java.util.List<String> generatedVoiceEmbeddings = new java.util.ArrayList<>();

    public RegisterScreen() {
        setTitle("Register - Human Scream Detection");
        setSize(500, 550);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        JPanel mainPanel = new JPanel(new GridBagLayout());
        mainPanel.setBackground(Color.WHITE);

        JPanel innerPanel = new JPanel();
        innerPanel.setLayout(new BoxLayout(innerPanel, BoxLayout.Y_AXIS));
        innerPanel.setBackground(Color.WHITE);
        innerPanel.setBorder(BorderFactory.createEmptyBorder(30, 40, 30, 40));

        JLabel title = new JLabel("📝 Create a New Account");
        title.setFont(new Font("Segoe UI", Font.BOLD, 22));
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        title.setBorder(BorderFactory.createEmptyBorder(0, 0, 20, 0));

        JTextField usernameField = createStyledTextField("Username");
        JTextField emailField = createStyledTextField("Email");

        String[] questions = {
            "What is your favourite colour?",
            "What is your favourite food?",
            "What is your favourite animal?"
        };
        securityQuestionCombo = new JComboBox<>(questions);
        securityQuestionCombo.setMaximumSize(new Dimension(400, 30));
        securityQuestionCombo.setAlignmentX(Component.CENTER_ALIGNMENT);

        innerPanel.add(Box.createRigidArea(new Dimension(0, 10)));
        innerPanel.add(new JLabel("Security Question:"));
        innerPanel.add(securityQuestionCombo);

        securityAnswerField = createStyledTextField("Answer to security question");
        innerPanel.add(Box.createRigidArea(new Dimension(0, 5)));
        innerPanel.add(securityAnswerField);

        JButton recordVoiceButton = createStyledButton("🎤 Record Voice Answer", new Color(255, 87, 34));
        recordVoiceButton.addActionListener(ev -> recordVoiceAndGenerateEmbedding(usernameField));
        innerPanel.add(Box.createRigidArea(new Dimension(0, 10)));
        innerPanel.add(recordVoiceButton);

        passwordField = createStyledPasswordField();
        JButton passwordToggle = createEyeButton(passwordField);
        JPanel passwordPanel = createPasswordPanel(passwordField, passwordToggle, "Password");

        confirmPasswordField = createStyledPasswordField();
        JButton confirmToggle = createEyeButton(confirmPasswordField);
        JPanel confirmPanel = createPasswordPanel(confirmPasswordField, confirmToggle, "Confirm Password");

        strengthLabel = new JLabel("Password Strength:");
        strengthLabel.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        strengthLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        strengthBar = new JProgressBar(0, 100);
        strengthBar.setValue(0);
        strengthBar.setStringPainted(true);
        strengthBar.setAlignmentX(Component.CENTER_ALIGNMENT);
        strengthBar.setMaximumSize(new Dimension(300, 20));

        passwordField.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { updatePasswordStrength(new String(passwordField.getPassword())); }
            public void removeUpdate(DocumentEvent e) { updatePasswordStrength(new String(passwordField.getPassword())); }
            public void changedUpdate(DocumentEvent e) { updatePasswordStrength(new String(passwordField.getPassword())); }
        });

        JButton registerButton = createStyledButton("Register", new Color(76, 175, 80));
        JButton backButton = createStyledButton("← Back to Login", new Color(33, 150, 243));

        registerButton.addActionListener(e -> handleRegister(usernameField, emailField));

        backButton.addActionListener(e -> {
            dispose();
            new LoginScreen();
        });

        innerPanel.add(title);
        innerPanel.add(usernameField);
        innerPanel.add(emailField);
        innerPanel.add(passwordPanel);
        innerPanel.add(confirmPanel);
        innerPanel.add(Box.createRigidArea(new Dimension(0, 10)));
        innerPanel.add(strengthLabel);
        innerPanel.add(strengthBar);
        innerPanel.add(Box.createRigidArea(new Dimension(0, 25)));
        innerPanel.add(registerButton);
        innerPanel.add(Box.createRigidArea(new Dimension(0, 15)));
        innerPanel.add(backButton);

        mainPanel.add(innerPanel);
        add(mainPanel);
        setVisible(true);
    }

    private void recordVoiceAndGenerateEmbedding(JTextField usernameField) {
        speakText("Please hold your mic and speak your answer clearly. You will be asked to speak three times.");
        JOptionPane.showMessageDialog(this, "🎤 Please hold your mic and speak your answer clearly.");
        try {
            AudioFormat format = new AudioFormat(16000, 16, 1, true, false);
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);

            if (!AudioSystem.isLineSupported(info)) {
                JOptionPane.showMessageDialog(this, "Microphone not supported.");
                return;
            }

            for (int i = 1; i <= 3; i++) {

                speakText("Recording voice sample " + i);
                JOptionPane.showMessageDialog(this, "🎤 Recording voice sample " + i);

                TargetDataLine microphone = (TargetDataLine) AudioSystem.getLine(info);
                microphone.open(format);
                microphone.start();

                File wavFile = new File("voice_answer_" + i + ".wav");
                AudioInputStream audioStream = new AudioInputStream(microphone);

                Thread recorderThread = new Thread(() -> {
                    try {
                        AudioSystem.write(audioStream, AudioFileFormat.Type.WAVE, wavFile);
                    } catch (Exception ex) {
                        ex.printStackTrace();
                    }
                });
                recorderThread.start();

                Thread.sleep(3000);
                microphone.stop();
                microphone.close();
                recorderThread.join();

                ProcessBuilder pb = new ProcessBuilder(
                    "python",
                    "/Users/mayur/IdeaProjects/backup/generate_embedding.py",
                    wavFile.getAbsolutePath()
                );
                pb.redirectErrorStream(true);

                Process process = pb.start();
                BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
                StringBuilder output = new StringBuilder();
                String line;

                while ((line = reader.readLine()) != null) {
                    output.append(line);
                }
                process.waitFor();

                String embedding = output.toString().trim();

                if (!embedding.isEmpty() && embedding.length() > 50) {
                    generatedVoiceEmbeddings.add(embedding);
                    System.out.println("Embedding " + i + " captured.");
                } else {
                    JOptionPane.showMessageDialog(this, "⚠️ Voice sample " + i + " was too weak. Try again.");
                    i--; // retry same index
                }
            }
            JOptionPane.showMessageDialog(this, "✅ Voice enrollment completed successfully!");

        } catch (Exception ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(this, "Error during voice recording or embedding generation.");
        }
    }

    private void handleRegister(JTextField usernameField, JTextField emailField) {
        String username = usernameField.getText().trim();
        String email = emailField.getText().trim();
        String securityQuestion = (String) securityQuestionCombo.getSelectedItem();
        String securityAnswer = securityAnswerField.getText().trim();
        String password = new String(passwordField.getPassword());
        String confirmPassword = new String(confirmPasswordField.getPassword());

        if (username.isEmpty() || password.isEmpty() || confirmPassword.isEmpty()) {
            JOptionPane.showMessageDialog(this, "⚠️ Please fill in all fields.");
            return;
        }

        if (securityAnswer.isEmpty()) {
            JOptionPane.showMessageDialog(this, "⚠️ Please provide an answer for the security question.");
            return;
        }

        if (email.isEmpty() || !email.contains("@") || !email.contains(".")) {
            JOptionPane.showMessageDialog(this, "⚠️ Please enter a valid email address.");
            return;
        }

        if (!password.equals(confirmPassword)) {
            JOptionPane.showMessageDialog(this, "❗ Passwords do not match.");
            return;
        }

        if (DatabaseManager.userExists(username)) {
            JOptionPane.showMessageDialog(this, "❌ Username already exists. Choose another.");
            return;
        }

        if (generatedVoiceEmbeddings.isEmpty()) {
            JOptionPane.showMessageDialog(this, "⚠️ Please record your voice answer (3 samples required).");
            return;
        }

        String hashedPassword = PasswordUtils.hashPassword(password);
        String embeddingsJson = new Gson().toJson(generatedVoiceEmbeddings);

        if (DatabaseManager.addUser(username, hashedPassword, email, securityQuestion, securityAnswer, embeddingsJson)) {
            JOptionPane.showMessageDialog(this, "✅ Registration successful. Please login.");
            dispose();
            new LoginScreen();
        } else {
            JOptionPane.showMessageDialog(this, "❌ Error occurred during registration.");
        }
    }

    private void speakText(String text) {
        System.setProperty("freetts.voices","com.sun.speech.freetts.en.us.cmu_us_kal.KevinVoiceDirectory");
        VoiceManager vm = VoiceManager.getInstance();
        Voice voice = vm.getVoice("kevin16");
        if (voice != null) { voice.allocate(); voice.speak(text); voice.deallocate(); }
    }

    private JTextField createStyledTextField(String placeholder) {
        JTextField field = new JTextField();
        field.setMaximumSize(new Dimension(300, 45));
        field.setFont(new Font("Segoe UI", Font.PLAIN, 16));
        field.setBorder(BorderFactory.createTitledBorder(placeholder));
        field.setAlignmentX(Component.CENTER_ALIGNMENT);
        return field;
    }

    private JPasswordField createStyledPasswordField() {
        JPasswordField field = new JPasswordField();
        field.setFont(new Font("Segoe UI", Font.PLAIN, 16));
        field.setEchoChar('•');
        field.setBorder(null);
        return field;
    }

    private JPanel createPasswordPanel(JPasswordField passwordField, JButton eyeButton, String title) {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.X_AXIS));
        panel.setMaximumSize(new Dimension(300, 45));
        panel.setBorder(BorderFactory.createTitledBorder(title));
        panel.setBackground(Color.WHITE);
        passwordField.setPreferredSize(new Dimension(260, 30));
        passwordField.setMaximumSize(new Dimension(260, 30));
        panel.add(passwordField);
        panel.add(Box.createRigidArea(new Dimension(5, 0)));
        panel.add(eyeButton);
        return panel;
    }

    private JButton createEyeButton(JPasswordField targetField) {
        JButton button = new JButton("👁");
        button.setFocusable(false);
        button.setPreferredSize(new Dimension(35, 30));
        button.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        button.setBackground(Color.WHITE);
        button.setBorderPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.addActionListener(e -> {
            if (targetField.getEchoChar() == (char) 0) targetField.setEchoChar('•');
            else targetField.setEchoChar((char) 0);
        });
        return button;
    }

    private JButton createStyledButton(String text, Color bgColor) {
        JButton button = new JButton(text);
        button.setAlignmentX(Component.CENTER_ALIGNMENT);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBackground(bgColor);
        button.setForeground(Color.WHITE);
        button.setFont(new Font("Segoe UI", Font.BOLD, 16));
        button.setPreferredSize(new Dimension(300, 45));
        button.setMaximumSize(new Dimension(300, 45));
        button.setOpaque(true);
        button.setBorderPainted(false);
        button.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseEntered(java.awt.event.MouseEvent evt) { button.setBackground(bgColor.darker()); }
            public void mouseExited(java.awt.event.MouseEvent evt) { button.setBackground(bgColor); }
        });
        return button;
    }

    private void updatePasswordStrength(String password) {
        int strength = 0;
        if (password.length() >= 8) strength += 20;
        if (password.matches(".*[a-z].*")) strength += 20;
        if (password.matches(".*[A-Z].*")) strength += 20;
        if (password.matches(".*\\d.*")) strength += 20;
        if (password.matches(".*[!@#$%^&*(),.?\":{}|<>].*")) strength += 20;
        strengthBar.setValue(strength);
        if (strength < 40) { strengthBar.setForeground(Color.RED); strengthBar.setString("Weak"); }
        else if (strength < 80) { strengthBar.setForeground(Color.ORANGE); strengthBar.setString("Medium"); }
        else { strengthBar.setForeground(new Color(0, 128, 0)); strengthBar.setString("Strong"); }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(RegisterScreen::new);
    }
}