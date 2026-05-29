import java.awt.*;
import java.awt.event.*;
import javax.swing.*;

public class GamePanel extends JPanel implements ActionListener {

    Board board;
    Timer timer;

    boolean leftPressed = false;
    boolean rightPressed = false;
    boolean downPressed = false;

    int moveDelay = 0;
    int moveSpeed = 5;

    int flashAlpha = 0;
    int lastLevel = 0;
    
    // 1. ADDED: A flag to ensure the pop-up only happens ONCE per game over
    boolean scoreSaved = false; 

    public GamePanel() {
        setPreferredSize(new Dimension(360, 640));
        setBackground(Color.BLACK);

        board = new Board();
        timer = new Timer(1000 / 60, this);
        setFocusable(true);
        setupControls();
    }

    public void startGame() {
        timer.start();
        requestFocusInWindow();
    }

    private void setupControls() {
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (board.gameOver && e.getKeyCode() == KeyEvent.VK_R) {
                    board.reset();
                    
                    // 2. ADDED: Reset the flag so the pop-up can appear again next time you lose
                    scoreSaved = false; 
                    
                    lastLevel = 0;
                    board.dropSpeed = 35;
                    return;
                }

                switch (e.getKeyCode()) {
                    case KeyEvent.VK_LEFT -> leftPressed = true;
                    case KeyEvent.VK_RIGHT -> rightPressed = true;
                    case KeyEvent.VK_DOWN -> downPressed = true;
                    case KeyEvent.VK_UP -> board.rotate();

                    case KeyEvent.VK_SPACE -> {
                        board.hardDrop();
                        board.update();
                        flashAlpha = 70;
                    }
                }
            }

            @Override
            public void keyReleased(KeyEvent e) {
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_LEFT -> leftPressed = false;
                    case KeyEvent.VK_RIGHT -> rightPressed = false;
                    case KeyEvent.VK_DOWN -> downPressed = false;
                }
            }
        });
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        
        // 3. ADDED: Intercept the game loop if the game is over!
        if (board.gameOver) {
            if (!scoreSaved) {
                scoreSaved = true; // Mark as saved so this doesn't loop forever
                
                timer.stop(); // Pause the game temporarily so the pop-up functions cleanly
                
                // Show our custom, aesthetic pop-up
                String name = promptForNameAesthetic(board.score);

                // If they typed something and hit Enter, save it to the database!
                if (name != null && !name.trim().isEmpty()) {
                    Leaderboard.submitScore(name.trim(), board.score);
                } else {
                    // Fallback if they manage to close it without entering a name
                    Leaderboard.submitScore("UNKNOWN", board.score);
                }
                
                timer.start(); // Resume the timer so the screen can draw the "Press R" text
            }
            
            repaint();
            return; // Skip the rest of the movement logic below
        }

        moveDelay++;

        if (moveDelay >= moveSpeed) {
            if (leftPressed) board.move(-1);
            if (rightPressed) board.move(1);
            moveDelay = 0;
        }

        if (downPressed && !board.gameOver) {
            board.update();
        }

        board.update();

        int level = board.score / 300;

        if (level != lastLevel) {
            lastLevel = level;
            board.dropSpeed = Math.max(10, 35 - (level * 3));
        }

        if (flashAlpha > 0) {
            flashAlpha -= 4;
        }

        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;

        g2.setRenderingHint(
            RenderingHints.KEY_ANTIALIASING,
            RenderingHints.VALUE_ANTIALIAS_ON
        );

        GradientPaint bg = new GradientPaint(
            0, 0,
            new Color(12, 12, 20),
            0, getHeight(),
            new Color(5, 5, 10)
        );

        g2.setPaint(bg);
        g2.fillRect(0, 0, getWidth(), getHeight());

        board.draw(g2);

        if (flashAlpha > 0) {
            g2.setColor(new Color(0, 255, 255, flashAlpha));
            g2.fillRect(0, 0, getWidth(), getHeight());
        }

        g2.setFont(new Font("Arial", Font.PLAIN, 12));
        g2.setColor(Color.LIGHT_GRAY);

        g2.drawString("← → Move", 10, 20);
        g2.drawString("↑ Rotate", 10, 40);
        g2.drawString("↓ Soft Drop", 10, 60);
        g2.drawString("SPACE Instant Drop", 10, 80);
        g2.drawString("R Restart", 10, 100);

        if (board.gameOver) {
            g2.setColor(new Color(0, 0, 0, 180));
            g2.fillRect(0, 0, getWidth(), getHeight());

            g2.setFont(new Font("Arial", Font.BOLD, 32));
            g2.setColor(Color.RED);
            g2.drawString("SYSTEM FAILURE", 35, 280);

            g2.setFont(new Font("Arial", Font.BOLD, 18));
            g2.setColor(Color.WHITE);
            g2.drawString("PRESS R TO RESTART", 70, 330);
        }
    }

    // --- ADDED: Custom Aesthetic Dialog ---
    private String promptForNameAesthetic(int finalScore) {
        // 1. Create an undecorated modal dialog (pauses the game while open)
        java.awt.Window window = SwingUtilities.getWindowAncestor(this);
        JDialog dialog = new JDialog(window, "Game Over", java.awt.Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setUndecorated(true);
        dialog.setSize(450, 250);
        dialog.setLocationRelativeTo(this);

        // 2. Create the main background panel matching your game's UI boxes
        JPanel panel = new JPanel(null);
        panel.setBackground(new Color(20, 30, 40)); 
        panel.setBorder(BorderFactory.createLineBorder(Color.CYAN, 3));

        // 3. Add the Game Over Title
        JLabel titleLabel = new JLabel("SYSTEM FAILURE");
        titleLabel.setFont(new Font("SansSerif", Font.BOLD, 32));
        titleLabel.setForeground(Color.RED);
        titleLabel.setBounds(0, 20, 450, 40);
        titleLabel.setHorizontalAlignment(SwingConstants.CENTER);
        panel.add(titleLabel);

        // 4. Add the Score Display
        JLabel scoreLabel = new JLabel("FINAL SCORE: " + finalScore);
        scoreLabel.setFont(new Font("SansSerif", Font.BOLD, 18));
        scoreLabel.setForeground(Color.YELLOW);
        scoreLabel.setBounds(0, 70, 450, 30);
        scoreLabel.setHorizontalAlignment(SwingConstants.CENTER);
        panel.add(scoreLabel);

        // 5. Add the Prompt Text
        JLabel promptLabel = new JLabel("ENTER YOUR NAME AND PRESS ENTER:");
        promptLabel.setFont(new Font("SansSerif", Font.BOLD, 14));
        promptLabel.setForeground(Color.CYAN);
        promptLabel.setBounds(0, 120, 450, 20);
        promptLabel.setHorizontalAlignment(SwingConstants.CENTER);
        panel.add(promptLabel);

        // 6. Add the Input Field (styled to look like a terminal input)
        JTextField nameField = new JTextField();
        nameField.setFont(new Font("SansSerif", Font.BOLD, 20));
        nameField.setBackground(new Color(10, 15, 20));
        nameField.setForeground(Color.WHITE);
        nameField.setCaretColor(Color.CYAN);
        nameField.setBorder(BorderFactory.createLineBorder(Color.CYAN, 1));
        nameField.setHorizontalAlignment(JTextField.CENTER);
        nameField.setBounds(125, 150, 200, 40);
        panel.add(nameField);

        // 7. Handle the logic to extract the name when the user hits 'Enter'
        String[] result = new String[1]; 
        nameField.addActionListener(e -> {
            result[0] = nameField.getText();
            dialog.dispose(); // Closes the window and resumes the code
        });

        dialog.add(panel);
        dialog.setVisible(true); // The thread stops here until dialog.dispose() is called

        return result[0];
    }
}