import java.awt.*;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class Leaderboard {
    // Points to the new SQLite database file
    private static final String DB_URL = "jdbc:sqlite:leaderboard.db";
    public static final int MAX_LEADERBOARD_SIZE = 5;
    public static List<ScoreEntry> scores = new ArrayList<>();

    public static class ScoreEntry {
        public String name;
        public int score;

        public ScoreEntry(String name, int score) {
            this.name = name;
            this.score = score;
        }
    }

    // Connects to DB and creates the table if it's the first time running
    public static void loadLeaderboard() {
        try (Connection conn = DriverManager.getConnection(DB_URL);
             Statement stmt = conn.createStatement()) {

            String createTableSQL = "CREATE TABLE IF NOT EXISTS leaderboard (" +
                                    "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                                    "name TEXT NOT NULL, " +
                                    "score INTEGER NOT NULL" +
                                    ");";
            stmt.execute(createTableSQL);

            // Fetch the scores right after ensuring the table exists
            refreshTopScores();

        } catch (SQLException e) {
            System.out.println("Database initialization error: " + e.getMessage());
        }
    }

    // Queries the database to get the top 5 highest scores
    private static void refreshTopScores() {
        scores.clear();
        String selectSQL = "SELECT name, score FROM leaderboard ORDER BY score DESC LIMIT " + MAX_LEADERBOARD_SIZE;

        try (Connection conn = DriverManager.getConnection(DB_URL);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(selectSQL)) {

            while (rs.next()) {
                scores.add(new ScoreEntry(rs.getString("name"), rs.getInt("score")));
            }
        } catch (SQLException e) {
            System.out.println("Error fetching top scores: " + e.getMessage());
        }
    }

    // Inserts a new score into the database, then refreshes the visual list
    public static void submitScore(String playerName, int score) {
        if (playerName == null || playerName.trim().isEmpty()) {
            playerName = "PLY";
        }

        String insertSQL = "INSERT INTO leaderboard(name, score) VALUES(?, ?)";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(insertSQL)) {

            pstmt.setString(1, playerName.toUpperCase());
            pstmt.setInt(2, score);
            pstmt.executeUpdate();

            // Refresh UI list so the new score shows up immediately
            refreshTopScores();

        } catch (SQLException e) {
            System.out.println("Error submitting score to database: " + e.getMessage());
        }
    }

    // Your custom UI code (unchanged!)
    public static void drawLeaderboard(Graphics g, int panelWidth, int panelHeight, boolean fromMenu) {
        Graphics2D g2 = (Graphics2D) g;

        int boxW = 440;
        int boxH = 400;
        int boxX = (panelWidth - boxW) / 2;
        int boxY = 200;

        g2.setColor(new Color(20, 30, 40, 240));
        g2.fillRoundRect(boxX, boxY, boxW, boxH, 25, 25);
        g2.setColor(Color.CYAN);
        g2.drawRoundRect(boxX, boxY, boxW, boxH, 25, 25);

        g2.setFont(new Font("SansSerif", Font.BOLD, 30));
        g2.drawString("LEADERBOARD", boxX + 100, boxY + 50);

        g2.setFont(new Font("SansSerif", Font.BOLD, 20));
        int y = boxY + 110;

        for (int i = 0; i < MAX_LEADERBOARD_SIZE; i++) {
            if (i < scores.size()) {
                ScoreEntry e = scores.get(i);
                g2.setColor(Color.WHITE);
                g2.drawString((i + 1) + ". " + e.name, boxX + 50, y);
                g2.setColor(Color.YELLOW);
                g2.drawString(String.valueOf(e.score), boxX + 330, y);
            } else {
                g2.setColor(new Color(255, 255, 255, 40));
                g2.drawString((i + 1) + ". ---", boxX + 50, y);
                g2.drawString("0", boxX + 330, y);
            }
            y += 50;
        }

        g2.setColor(Color.LIGHT_GRAY);
        g2.setFont(new Font("SansSerif", Font.PLAIN, 16));
        if (fromMenu) {
            g2.drawString("PRESS ESC OR ENTER TO RETURN TO MAIN MENU", boxX + 40, boxY + 360);
        } else {
            g2.drawString("PRESS R TO RESTART  |  ESC TO MAIN MENU", boxX + 55, boxY + 360);
        }
    }
}