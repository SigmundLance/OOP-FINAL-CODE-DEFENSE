import java.awt.*;
import java.awt.event.KeyEvent;

public class MainMenuPanel {

    // --- STATES ---
    private boolean showingTitleScreen = true; 
    private boolean showingLeaderboardMenu = false;
    private boolean showingOptionsMenu = false;
    private boolean showingInstructionsMenu = false;
    
    private int selectedMenuOption = 0; // 0: Start, 1: Leaderboards, 2: Options, 3: Exit
    private int selectedOptionIndex = 0; // 0: Audio, 1: Instructions, 2: Back
    
    private final int width;
    private final int height;

    // --- AUDIO CALLBACK ---
    private boolean isAudioOn = true;
    private Runnable onToggleAudio;

    // --- HITBOXES & TEXT ---
    private final String[] menuOptions = {"START GAME", "LEADER BOARDS", "OPTIONS", "EXIT"};
    private final String[] settingsOptions = {"AUDIO: ON", "INSTRUCTIONS", "BACK"};
    
    private final Rectangle[] mainHitboxes = new Rectangle[menuOptions.length];
    private final Rectangle[] settingsHitboxes = new Rectangle[settingsOptions.length];

    public MainMenuPanel(int width, int height) {
        this.width = width;
        this.height = height;
        for (int i = 0; i < mainHitboxes.length; i++) {
            mainHitboxes[i] = new Rectangle();
        }
        for (int i = 0; i < settingsHitboxes.length; i++) {
            settingsHitboxes[i] = new Rectangle();
        }
    }

    // Connects the UI toggle to your music player in the main class
    public void setAudioToggleAction(Runnable onToggleAudio) {
        this.onToggleAudio = onToggleAudio;
    }
    public boolean isAudioOn() { return isAudioOn; }
    
    public boolean isShowingLeaderboardMenu() { return showingLeaderboardMenu; }
    public void setShowingLeaderboardMenu(boolean showing) { this.showingLeaderboardMenu = showing; }

    // --- MOUSE INPUT HANDLERS ---

    public void handleMouseMoved(int mx, int my) {
        if (showingTitleScreen || showingLeaderboardMenu || showingInstructionsMenu) return;

        if (showingOptionsMenu) {
            for (int i = 0; i < settingsHitboxes.length; i++) {
                if (settingsHitboxes[i].contains(mx, my)) {
                    selectedOptionIndex = i;
                    break;
                }
            }
            return;
        }

        for (int i = 0; i < mainHitboxes.length; i++) {
            if (mainHitboxes[i].contains(mx, my)) {
                selectedMenuOption = i;
                break;
            }
        }
    }

    public void handleMouseClicked(int mx, int my, Runnable onStartGame) {
        if (showingTitleScreen) { showingTitleScreen = false; return; }
        if (showingInstructionsMenu) { showingInstructionsMenu = false; return; }
        if (showingLeaderboardMenu) { showingLeaderboardMenu = false; return; }

        if (showingOptionsMenu) {
            for (int i = 0; i < settingsHitboxes.length; i++) {
                if (settingsHitboxes[i].contains(mx, my)) {
                    selectedOptionIndex = i;
                    executeOptionSelection();
                    break;
                }
            }
            return;
        }

        for (int i = 0; i < mainHitboxes.length; i++) {
            if (mainHitboxes[i].contains(mx, my)) {
                selectedMenuOption = i;
                executeMainSelection(onStartGame);
                break;
            }
        }
    }

    // --- KEYBOARD INPUT HANDLER ---

    public void handleKeyPressed(int key, Runnable onStartGame) {
        if (showingTitleScreen) {
            if (key == KeyEvent.VK_ENTER) showingTitleScreen = false;
            return;
        }

        if (showingInstructionsMenu) {
            if (key == KeyEvent.VK_ESCAPE || key == KeyEvent.VK_ENTER) showingInstructionsMenu = false;
            return;
        }

        if (showingLeaderboardMenu) {
            if (key == KeyEvent.VK_ESCAPE || key == KeyEvent.VK_ENTER) showingLeaderboardMenu = false;
            return;
        }

        if (showingOptionsMenu) {
            if (key == KeyEvent.VK_UP || key == KeyEvent.VK_W) {
                selectedOptionIndex = (selectedOptionIndex - 1 + settingsOptions.length) % settingsOptions.length;
            } else if (key == KeyEvent.VK_DOWN || key == KeyEvent.VK_S) {
                selectedOptionIndex = (selectedOptionIndex + 1) % settingsOptions.length;
            } else if (key == KeyEvent.VK_ENTER) {
                executeOptionSelection();
            } else if (key == KeyEvent.VK_ESCAPE) {
                showingOptionsMenu = false;
            }
            return;
        }

        // Main Menu Navigation
        if (key == KeyEvent.VK_UP || key == KeyEvent.VK_W) {
            selectedMenuOption = (selectedMenuOption - 1 + menuOptions.length) % menuOptions.length;
        } else if (key == KeyEvent.VK_DOWN || key == KeyEvent.VK_S) {
            selectedMenuOption = (selectedMenuOption + 1) % menuOptions.length;
        } else if (key == KeyEvent.VK_ENTER) {
            executeMainSelection(onStartGame);
        }
    }

    private void executeMainSelection(Runnable onStartGame) {
        if (selectedMenuOption == 0) onStartGame.run();
        else if (selectedMenuOption == 1) showingLeaderboardMenu = true;
        else if (selectedMenuOption == 2) showingOptionsMenu = true;
        else if (selectedMenuOption == 3) System.exit(0);
    }

    private void executeOptionSelection() {
        if (selectedOptionIndex == 0) {
            isAudioOn = !isAudioOn;
            settingsOptions[0] = isAudioOn ? "AUDIO: ON" : "AUDIO: OFF";
            if (onToggleAudio != null) onToggleAudio.run(); // Fires trigger to Tetrixel.java
        } else if (selectedOptionIndex == 1) {
            showingInstructionsMenu = true;
        } else if (selectedOptionIndex == 2) {
            showingOptionsMenu = false;
            selectedOptionIndex = 0; // Reset index for next time
        }
    }

    // --- RENDER METHODS ---

    public void draw(Graphics2D g2) {
        if (showingTitleScreen) {
            drawTitleScreen(g2);
        } else if (showingInstructionsMenu) {
            drawInstructions(g2);
        } else if (showingLeaderboardMenu) {
            drawMenuBackground(g2);
            
            // --- THE FIX: Try-Catch Safety Net ---
            try {
                Leaderboard.drawLeaderboard(g2, width, height, true);
            } catch (Exception e) {
                // Prevents the renderer from crashing if the DB throws an error
                g2.setColor(Color.RED);
                g2.setFont(new Font("SansSerif", Font.BOLD, 24));
                String errorMsg = "ERROR: Database Crash! Check Terminal.";
                int ew = g2.getFontMetrics().stringWidth(errorMsg);
                g2.drawString(errorMsg, (width - ew) / 2, height / 2);
                
                g2.setFont(new Font("SansSerif", Font.ITALIC, 16));
                g2.setColor(Color.LIGHT_GRAY);
                String resetMsg = "Press ESC or Click Anywhere to Return";
                int mw = g2.getFontMetrics().stringWidth(resetMsg);
                g2.drawString(resetMsg, (width - mw) / 2, height - 100);
                
                System.err.println("CRASH DURING LEADERBOARD DRAW:");
                e.printStackTrace();
            }
            
        } else if (showingOptionsMenu) {
            drawOptionsMenu(g2);
        } else {
            drawMainMenu(g2);
        }
    }

    private void drawMenuBackground(Graphics2D g2) {
        GradientPaint bg = new GradientPaint(0, 0, new Color(5, 10, 20), 0, height, new Color(15, 30, 50));
        g2.setPaint(bg);
        g2.fillRect(0, 0, width, height);

        g2.setColor(new Color(255, 255, 255, 15));
        for (int i = 0; i < width; i += 40) g2.drawLine(i, 0, i, height);
        for (int i = 0; i < height; i += 40) g2.drawLine(0, i, width, i);
    }

    private void drawTitleScreen(Graphics2D g2) {
        drawMenuBackground(g2);
        g2.setFont(new Font("SansSerif", Font.BOLD, 100));
        String title = "TETRIXEL";
        int tw = g2.getFontMetrics().stringWidth(title);

        g2.setColor(new Color(0, 0, 0, 60));
        g2.drawString(title, (width - tw) / 2 + 5, height / 2 - 45); 
        g2.setColor(new Color(0, 255, 255));
        g2.drawString(title, (width - tw) / 2, height / 2 - 50);

        boolean showBlinkText = (System.currentTimeMillis() / 600) % 2 == 0;
        if (showBlinkText) {
            g2.setFont(new Font("SansSerif", Font.BOLD, 28));
            String prompt = "PRESS ENTER";
            int pw = g2.getFontMetrics().stringWidth(prompt);
            g2.setColor(Color.WHITE);
            g2.drawString(prompt, (width - pw) / 2, height / 2 + 50);
        }
    }

    private void drawMainMenu(Graphics2D g2) {
        drawMenuBackground(g2);
        drawHeader(g2, "TETRIXEL");
        drawInteractiveList(g2, menuOptions, mainHitboxes, selectedMenuOption);
    }

    private void drawOptionsMenu(Graphics2D g2) {
        drawMenuBackground(g2);
        drawHeader(g2, "SETTINGS");
        drawInteractiveList(g2, settingsOptions, settingsHitboxes, selectedOptionIndex);
    }
    
    private void drawInstructions(Graphics2D g2) {
        drawMenuBackground(g2);
        drawHeader(g2, "CONTROLS");

        g2.setFont(new Font("SansSerif", Font.PLAIN, 24));
        g2.setColor(Color.WHITE);
        
        String[] instructions = {
            "LEFT / RIGHT - Move",
            "UP ARROW   - Rotate",
            "DOWN ARROW - Soft Drop",
            "SPACE      - Instant Drop",
            "ESC        - Pause",
            "R          - Restart"
        };

        int startY = height / 4 + 60;
        for (int i = 0; i < instructions.length; i++) {
            int w = g2.getFontMetrics().stringWidth(instructions[i]);
            g2.drawString(instructions[i], (width - w) / 2, startY + (i * 40));
        }
        
        g2.setFont(new Font("SansSerif", Font.BOLD, 20));
        g2.setColor(Color.YELLOW);
        String back = "> CLICK OR PRESS ENTER TO RETURN <";
        int bw = g2.getFontMetrics().stringWidth(back);
        g2.drawString(back, (width - bw) / 2, height - 80);
    }

    // --- REUSABLE UI HELPERS ---

    private void drawHeader(Graphics2D g2, String title) {
        g2.setFont(new Font("SansSerif", Font.BOLD, 90));
        int tw = g2.getFontMetrics().stringWidth(title);
        g2.setColor(new Color(0, 0, 0, 60));
        g2.drawString(title, (width - tw) / 2 + 5, height / 4 + 5);
        g2.setColor(new Color(0, 255, 255));
        g2.drawString(title, (width - tw) / 2, height / 4);
    }

    private void drawInteractiveList(Graphics2D g2, String[] options, Rectangle[] hitboxes, int selectedIndex) {
        g2.setFont(new Font("SansSerif", Font.BOLD, 28));
        int fontHeight = g2.getFontMetrics().getAscent();
        int startY = height / 2 - 20;

        for (int i = 0; i < options.length; i++) {
            String text = options[i];
            int twOption = g2.getFontMetrics().stringWidth(text);
            int tx = (width - twOption) / 2;
            int ty = startY + (i * 60);

            hitboxes[i].setBounds(tx - 30, ty - fontHeight - 10, twOption + 60, fontHeight + 20);

            if (i == selectedIndex) {
                g2.setColor(new Color(0, 255, 255, 30));
                g2.fillRoundRect(hitboxes[i].x, hitboxes[i].y, hitboxes[i].width, hitboxes[i].height, 10, 10);
                g2.setColor(new Color(0, 255, 255, 100));
                g2.drawRoundRect(hitboxes[i].x, hitboxes[i].y, hitboxes[i].width, hitboxes[i].height, 10, 10);

                g2.setColor(Color.YELLOW);
                g2.drawString("> " + text + " <", tx - 25, ty);
            } else {
                g2.setColor(Color.WHITE);
                g2.drawString(text, tx, ty);
            }
        }
    }
}