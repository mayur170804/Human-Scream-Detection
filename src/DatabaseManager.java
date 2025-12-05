import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseManager {

    // Absolute path to the database file
    private static final String DB_URL = "jdbc:sqlite:/Users/mayur/IdeaProjects/backup/users.db";

    // Static block to load the driver (optional with older SQLite JDBC, but safe)
    static {
        try {
            Class.forName("org.sqlite.JDBC");
            System.out.println("✅ SQLite JDBC driver loaded successfully");
        } catch (ClassNotFoundException e) {
            throw new RuntimeException("❌ SQLite JDBC driver not found! Make sure the JAR is on classpath.", e);
        }
    }

    static {
        initialize();
    }

    // Get a connection
    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL);
    }

    // Initialize the database (create users table)
    public static void initialize() {
        String sql = """
            CREATE TABLE IF NOT EXISTS users (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                username TEXT NOT NULL UNIQUE,
                password TEXT NOT NULL,
                email TEXT NOT NULL,
                security_question TEXT NOT NULL,
                security_answer TEXT NOT NULL,
                voice_embedding TEXT
            );
        """;

        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {

            stmt.execute(sql);
            System.out.println("✅ Users table created (or already exists)");

        } catch (SQLException e) {
            System.err.println("❌ Error initializing DB: " + e.getMessage());
        }
    }

    // Check if a user exists
    public static boolean userExists(String username) {
        String sql = "SELECT 1 FROM users WHERE username = ?";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, username);
            ResultSet rs = stmt.executeQuery();
            return rs.next();

        } catch (SQLException e) {
            System.err.println("❌ Error checking user: " + e.getMessage());
            return false;
        }
    }

    // Add a new user
    public static boolean addUser(String username, String hashedPassword, String email, String securityQuestion, String securityAnswer, String voiceEmbedding) {
        String sql = "INSERT INTO users (username, password, email, security_question, security_answer, voice_embedding) VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, username);
            stmt.setString(2, hashedPassword);
            stmt.setString(3, email);
            stmt.setString(4, securityQuestion);
            stmt.setString(5, securityAnswer);
            stmt.setString(6, voiceEmbedding);
            stmt.executeUpdate();
            return true;

        } catch (SQLException e) {
            System.err.println("❌ Error adding user: " + e.getMessage());
            return false;
        }
    }

    // Update voice embedding for an existing user
    public static boolean updateVoiceEmbedding(String username, String voiceEmbedding) {
        String sql = "UPDATE users SET voice_embedding = ? WHERE username = ?";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, voiceEmbedding);
            stmt.setString(2, username);
            int rows = stmt.executeUpdate();
            return rows > 0;

        } catch (SQLException e) {
            System.err.println("❌ Error updating voice embedding: " + e.getMessage());
            return false;
        }
    }

    // Get user password hash
    public static String getUserPasswordHash(String username) {
        String sql = "SELECT password FROM users WHERE username = ?";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, username);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                return rs.getString("password");
            }

        } catch (SQLException e) {
            System.err.println("❌ Error fetching password: " + e.getMessage());
        }

        return null;
    }

    public static String getUserEmail(String username) {
        String sql = "SELECT email FROM users WHERE username = ?";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, username);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                return rs.getString("email");
            }

        } catch (SQLException e) {
            System.err.println("❌ Error fetching email: " + e.getMessage());
        }

        return null;
    }

    // Get the security question for a user by email
    public static String getSecurityQuestion(String email) {
        String question = "";
        String sql = "SELECT security_question FROM users WHERE email = ?";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, email);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                question = rs.getString("security_question");
            }

        } catch (SQLException e) {
            System.err.println("❌ Error fetching security question: " + e.getMessage());
        }
        return question;
    }

    // Get the security answer for a user by email
    public static String getSecurityAnswer(String email) {
        String answer = "";
        String sql = "SELECT security_answer FROM users WHERE email = ?";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, email);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                answer = rs.getString("security_answer");
            }

        } catch (SQLException e) {
            System.err.println("❌ Error fetching security answer: " + e.getMessage());
        }
        return answer;
    }

    public static String getVoiceEmbedding(String username) {
        String sql = "SELECT voice_embedding FROM users WHERE username = ?";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, username);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                return rs.getString("voice_embedding");
            }

        } catch (SQLException e) {
            System.err.println("❌ Error fetching voice embedding: " + e.getMessage());
        }
        return null;
    }

    // Delete a user (optional)
    public static boolean deleteUser(String username) {
        String sql = "DELETE FROM users WHERE username = ?";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, username);
            int rows = stmt.executeUpdate();
            return rows > 0;

        } catch (SQLException e) {
            System.err.println("❌ Error deleting user: " + e.getMessage());
            return false;
        }
    }
}