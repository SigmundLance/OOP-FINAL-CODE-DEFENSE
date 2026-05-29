import java.awt.*;
import java.awt.event.*;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javax.sound.sampled.*;
import javax.swing.*;

public class Tetrixel extends JPanel implements KeyListener, MouseListener, MouseMotionListener {

    private final int ROWS = 20;
    private final int COLS = 10;
    private final int BLOCK_SIZE = 32;

    private final int BOARD_X;
    private final int BOARD_Y;

    private Color[][] grid;
    private Tetromino currentPiece;
    private Tetromino nextPiece;

    private final Timer gameTimer;
    
    // --- ADDED MUSIC PLAYER VARIABLE ---
    private final MusicPlayer musicPlayer = new MusicPlayer();

    private boolean inMenu = true;
    private final MainMenuPanel mainMenuPanel;

    private boolean isPaused = false;
    private boolean gameOver = false;

    // --- GAME OVER NAVIGATION ---
    private int gameOverSelectedIndex = 0;
    private final String[] gameOverOptions = {"REPLAY", "LEADERBOARD", "MAIN MENU"};
    private final Rectangle[] gameOverHitboxes = new Rectangle[gameOverOptions.length];

    private final int INITIAL_DELAY = 450; 
    int delay = INITIAL_DELAY;
    private long lastUpdate; 

    // --- SCREEN SHAKE VARIABLES ---
    private int shakeDuration = 0;
    private int shakeMagnitude = 0;
    private int shakeX = 0;
    private int shakeY = 0;
    private boolean shakeTriggered1000 = false;
    private boolean shakeTriggered1900 = false; 
    private int maxShakeDuration = 1;           
    private final Random shakeRand = new Random();

    // Line clear animation
    private final List<BreakEffect> breakEffects = new ArrayList<>();
    
    // Hard drop animation
    private final List<HardDropParticle> dropParticles = new ArrayList<>();

    public Tetrixel() {
        Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
        setPreferredSize(screen);
        setBackground(new Color(10, 15, 20));

        BOARD_X = (screen.width - (COLS * BLOCK_SIZE)) / 2;
        BOARD_Y = 70;

        mainMenuPanel = new MainMenuPanel(screen.width, screen.height);

        // --- WIRE THE MAIN MENU AUDIO TOGGLE TO THE MUSIC PLAYER ---
        mainMenuPanel.setAudioToggleAction(() -> {
            if (mainMenuPanel.isAudioOn()) {
                musicPlayer.playMusic("background.wav"); 
            } else {
                musicPlayer.stopMusic();
            }
        });

        for (int i = 0; i < gameOverHitboxes.length; i++) {
            gameOverHitboxes[i] = new Rectangle();
        }

        setFocusable(true);
        Leaderboard.loadLeaderboard();

        gameTimer = new Timer(16, e -> gameLoop());
        
        // --- START MUSIC ON BOOT IF AUDIO IS ENABLED ---
        if (mainMenuPanel.isAudioOn()) {
            musicPlayer.playMusic("background.wav"); 
        }
    }

    public void initGame() {
        addKeyListener(this);
        addMouseListener(this); 
        addMouseMotionListener(this);
        gameTimer.start();
    }

    private void startGame() {
        grid = new Color[ROWS][COLS];
        Tetromino.resetScore();
        
        delay = INITIAL_DELAY; 
        currentPiece = new Tetromino();
        nextPiece = new Tetromino();

        gameOver = false;
        isPaused = false;
        gameOverSelectedIndex = 0;

        shakeTriggered1000 = false;
        shakeTriggered1900 = false; 
        shakeDuration = 0;
        maxShakeDuration = 1;
        shakeX = 0;
        shakeY = 0;
        
        breakEffects.clear();
        dropParticles.clear();
        
        lastUpdate = System.currentTimeMillis();
    }

    private void gameLoop() {
        long now = System.currentTimeMillis();

        if (!inMenu && !isPaused && !gameOver) {
            if (now - lastUpdate >= delay) {
                updateGame();
                lastUpdate = now;
            }

            int cycleScore = Tetromino.currentScore % 5000;

            // --- CONTINUOUS SCREEN SHAKE LOGIC ---
            if (cycleScore >= 4300 && cycleScore < 4900) {
                // WINDY SHAKE: Left and right horizontal buffeting only
                int windSway = (int)(Math.sin(now * 0.04) * 6); 
                int windJitter = shakeRand.nextInt(9) - 4;      
                shakeX = windSway + windJitter;
                shakeY = 0; 
            } else if (cycleScore >= 3300 && cycleScore < 3900) {
                int avalancheMag = 14; 
                shakeX = shakeRand.nextInt(avalancheMag * 2 + 1) - avalancheMag;
                shakeY = shakeRand.nextInt(avalancheMag * 2 + 1) - avalancheMag;
            } else if (cycleScore >= 2300 && cycleScore <= 2700) {
                int intenseMagnitude = 8; 
                shakeX = shakeRand.nextInt(intenseMagnitude * 2 + 1) - intenseMagnitude;
                shakeY = shakeRand.nextInt(intenseMagnitude * 2 + 1) - intenseMagnitude;
            } else if (cycleScore >= 1500 && cycleScore < 1900) {
                int constantMagnitude = 10; 
                shakeX = shakeRand.nextInt(constantMagnitude * 2 + 1) - constantMagnitude;
                shakeY = shakeRand.nextInt(constantMagnitude * 2 + 1) - constantMagnitude;
            } else if (Tetromino.currentScore >= 5000 && cycleScore < 200) {
                // THEME RESET SHAKE: Re-uses the 1500 constant shake to make the loop transition impactful
                int resetMagnitude = 10; 
                shakeX = shakeRand.nextInt(resetMagnitude * 2 + 1) - resetMagnitude;
                shakeY = shakeRand.nextInt(resetMagnitude * 2 + 1) - resetMagnitude;
            } else if (shakeDuration > 0) {
                double fadeFactor = (double) shakeDuration / maxShakeDuration;
                int currentMag = Math.max(1, (int) (shakeMagnitude * fadeFactor));

                shakeX = shakeRand.nextInt(currentMag * 2 + 1) - currentMag;
                shakeY = shakeRand.nextInt(currentMag * 2 + 1) - currentMag;
                shakeDuration--;
            } else {
                shakeX = 0;
                shakeY = 0;
            }
        } else {
            lastUpdate = now;
            shakeX = 0;
            shakeY = 0;
        }

        repaint();
    }

    private void updateGame() {
        if (!currentPiece.moveDown(grid)) {
            lockAndNext();
        }
    }

    private void lockAndNext() {
        currentPiece.lock(grid);
        checkLines();

        currentPiece = nextPiece;
        nextPiece = new Tetromino();

        if (currentPiece.collision(grid, currentPiece.x, currentPiece.y)) {
            gameOver = true;
            
            // Pause the timer so the game stops completely while typing
            gameTimer.stop();
            
            // Trigger our custom aesthetic pop-up box
            String name = promptForNameAesthetic(Tetromino.currentScore);

            // Save whatever name they typed to the database!
            if (name != null && !name.trim().isEmpty()) {
                Leaderboard.submitScore(name.trim().toUpperCase(), Tetromino.currentScore);
            } else {
                // Fallback if they hit 'Cancel' or leave it blank
                Leaderboard.submitScore("UNKNOWN", Tetromino.currentScore);
            }
            
            // Resume the timer so the custom Game Over menu can render
            gameTimer.start();
        }
        lastUpdate = System.currentTimeMillis(); 
    }

    private void checkLines() {
        int linesCleared = 0;

        for (int r = ROWS - 1; r >= 0; r--) {
            boolean full = true;
            for (int c = 0; c < COLS; c++) {
                if (grid[r][c] == null) {
                    full = false;
                    break;
                }
            }

            if (full) {
                linesCleared++;

                for (int c = 0; c < COLS; c++) {
                    int px = BOARD_X + c * BLOCK_SIZE;
                    int py = BOARD_Y + r * BLOCK_SIZE;
                    breakEffects.add(new BreakEffect(px, py, grid[r][c]));
                }

                for (int moveRow = r; moveRow > 0; moveRow--) {
                    System.arraycopy(grid[moveRow - 1], 0, grid[moveRow], 0, COLS);
                }

                for (int c = 0; c < COLS; c++) {
                    grid[0][c] = null;
                }
                r++;
            }
        }

        if (linesCleared > 0) {
            Tetromino.addScore(linesCleared * 100);
        }

        int cycleScore = Tetromino.currentScore % 5000;

        // Reset the event triggers when entering a new 5000 point cycle
        if (cycleScore < 1000) {
            shakeTriggered1000 = false;
            shakeTriggered1900 = false;
        }

        if (cycleScore >= 1900 && !shakeTriggered1900) {
            shakeDuration = 60;       
            maxShakeDuration = 60;
            shakeMagnitude = 10;      
            shakeTriggered1900 = true;
        } 
        else if (cycleScore >= 1000 && !shakeTriggered1000) {
            shakeDuration = 40;   
            maxShakeDuration = 40;    
            shakeMagnitude = 12;  
            shakeTriggered1000 = true;
        }

        int currentLevel = Tetromino.currentScore / 1000;
        delay = Math.max(50, INITIAL_DELAY - (currentLevel * 45));
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;

        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.translate(shakeX, shakeY);

        if (inMenu) {
            mainMenuPanel.draw(g2);
        } else {
            int cycleScore = Tetromino.currentScore % 5000;

            // DYNAMIC LOOPING BACKGROUND MODE
            if (cycleScore >= 4000) {
                drawAutumnBackground(g2, cycleScore >= 4300 && cycleScore < 4900);
            } else if (cycleScore >= 3000) {
                drawSnowBackground(g2);
            } else if (cycleScore >= 2000) {
                drawLavaBackground(g2);
            } else {
                g2.setColor(new Color(10, 15, 20));
                g2.fillRect(0, 0, getWidth(), getHeight());
            }

            drawGrid(g2);
            drawUI(g2);
            drawBreakEffects(g2);
            drawDropParticles(g2);

            if (currentPiece != null && !gameOver) {
                currentPiece.drawGhost(g2, BLOCK_SIZE, BOARD_X, BOARD_Y, grid);
                currentPiece.draw(g2, BLOCK_SIZE, BOARD_X, BOARD_Y, Tetromino.currentScore);
            }

            // --- FOREGROUND ELEMENTS OVERLAYING THE BOARD ---
            if (cycleScore >= 4300 && cycleScore < 4900) {
                drawAutumnForeground(g2);
            }

            // --- LAVA ATMOSPHERIC OVERLAY SCREEN FILTER ---
            if (cycleScore >= 2300 && cycleScore < 3000) {
                drawLavaAtmosphereOverlay(g2);
            }

            if (isPaused && !gameOver) {
                drawPauseOverlay(g2);
            }

            if (gameOver) {
                drawGameOverOverlay(g2);
            }
        }
        g2.translate(-shakeX, -shakeY);
    }

    private void drawAutumnBackground(Graphics2D g2, boolean intenseWind) {
        long time = System.currentTimeMillis();
        int w = getWidth();
        int h = getHeight();

        GradientPaint bgGrad = new GradientPaint(0, 0, new Color(45, 20, 5), 0, h, new Color(15, 5, 5));
        g2.setPaint(bgGrad);
        g2.fillRect(0, 0, w, h);

        int leafCount = intenseWind ? 250 : 60; 
        
        for (int i = 0; i < leafCount; i++) {
            int speedX = intenseWind ? 20 + (i % 15) : 1 + (i % 3);
            int speedY = intenseWind ? 1 + (i % 3) : 3 + (i % 4);
            
            int x = (int) (((time * speedX / 10) + i * 83) % (w + 200)) - 100;
            int y = (int) (((time * speedY / 10) + i * 113) % (h + 100)) - 50;
            
            int cType = i % 3;
            Color leafColor = switch (cType) {
                case 0 -> new Color(200, 50, 0, 190);
                case 1 -> new Color(220, 120, 0, 190);
                default -> new Color(180, 140, 0, 190);
            };
            g2.setColor(leafColor);
            
            int size = 6 + (i % 8);
            
            if (intenseWind) {
                g2.fillOval(x, y, size * 4, size / 2 + 1);
            } else {
                int wobble = (int)(Math.sin(time * 0.005 + i) * 15);
                g2.fillOval(x + wobble, y, size, size + 4);
            }
        }

        if (intenseWind) {
            g2.setColor(new Color(200, 100, 0, 30));
            g2.fillRect(0, 0, w, h);
        }
    }

    private void drawAutumnForeground(Graphics2D g2) {
        long time = System.currentTimeMillis();
        int w = getWidth();
        int h = getHeight();

        int leafCount = 100; // Extra leaves passing in front of the board
        
        for (int i = 0; i < leafCount; i++) {
            int speedX = 35 + (i % 25); 
            int speedY = 2 + (i % 5);
            
            int x = (int) (((time * speedX / 10) + i * 197) % (w + 400)) - 200;
            int y = (int) (((time * speedY / 10) + i * 211) % (h + 100)) - 50;
            
            int cType = i % 3;
            Color leafColor = switch (cType) {
                case 0 -> new Color(230, 60, 0, 240);
                case 1 -> new Color(255, 130, 0, 240);
                default -> new Color(210, 160, 0, 240);
            };
            g2.setColor(leafColor);
            
            int size = 10 + (i % 14); 
            
            g2.fillOval(x, y, (int)(size * 4.5), size / 2 + 2);
        }
    }

    private void drawLavaBackground(Graphics2D g2) {
        long time = System.currentTimeMillis();
        int w = getWidth();
        int h = getHeight();
        
        GradientPaint bgGrad = new GradientPaint(0, 0, new Color(35, 5, 5), 0, h, new Color(12, 0, 0));
        g2.setPaint(bgGrad);
        g2.fillRect(0, 0, w, h);
        
        for (int i = 0; i < 45; i++) {
            int x = (i * 53) % w;
            int y = (int)((time / (12 + (i % 6)) + i * 140) % (h + 60)) - 60;
            int dripW = 3 + (i % 3);
            int dripH = 15 + (i % 20);
            
            g2.setColor(new Color(255, 60 + (i * 9) % 90, 0, 35)); 
            g2.fillRoundRect(x, y, dripW, dripH, 4, 4);
        }
    }

    private void drawSnowBackground(Graphics2D g2) {
        long time = System.currentTimeMillis();
        int w = getWidth();
        int h = getHeight();

        int cycleScore = Tetromino.currentScore % 5000;
        boolean isAvalanche = cycleScore >= 3300 && cycleScore < 3900;

        GradientPaint bgGrad = new GradientPaint(0, 0, new Color(5, 10, 25), 0, h, new Color(15, 30, 50));
        g2.setPaint(bgGrad);
        g2.fillRect(0, 0, w, h);

        g2.setColor(new Color(255, 255, 255, isAvalanche ? 220 : 180));
        int speedMult = isAvalanche ? 6 : 1;

        for (int i = 0; i < 75; i++) {
            int drift = (int) (Math.sin(time * 0.001 + i) * (isAvalanche ? 60 : 20));
            int wind = isAvalanche ? (int)((time * 0.5) % w) : 0; 
            
            int x = ((i * 41 + drift + wind) % w + w) % w;
            int y = (int) (((time * speedMult / (10 + (i % 5))) + i * 97) % (h + 50)) - 50;
            int size = 2 + (i % 4) + (isAvalanche ? 2 : 0);
            
            g2.fillOval(x, y, size, size);
            
            if (isAvalanche && i % 3 == 0) {
                g2.setColor(new Color(255, 255, 255, 50));
                g2.drawLine(x, y, x - 30, y - 5);
                g2.setColor(new Color(255, 255, 255, 220));
            }
        }
    }

    private void drawLavaAtmosphereOverlay(Graphics2D g2) {
        long time = System.currentTimeMillis();
        int w = getWidth();
        int h = getHeight();

        int pulseAlpha = 35 + (int) (Math.sin(time * 0.003) * 15);

        Color orangeLava = new Color(255, 100, 0, pulseAlpha);
        Color redLava = new Color(210, 5, 5, (int)(pulseAlpha * 0.85));
        Color yellowHeat = new Color(255, 210, 0, (int)(pulseAlpha * 0.6));

        GradientPaint atmosphere = new GradientPaint(0, 0, orangeLava, w, h, redLava);
        g2.setPaint(atmosphere);
        g2.fillRect(0, 0, w, h);

        GradientPaint heatGlow = new GradientPaint(0, h, new Color(0, 0, 0, 0), w, 0, yellowHeat);
        g2.setPaint(heatGlow);
        g2.fillRect(0, 0, w, h);
    }

    private void drawUI(Graphics2D g2) {
        int cycleScore = Tetromino.currentScore % 5000;
        
        boolean isAutumn = cycleScore >= 4000;
        boolean isSnow = cycleScore >= 3000 && cycleScore < 4000;
        boolean isLava = cycleScore >= 2000 && cycleScore < 3000;
        boolean isGlitching = cycleScore >= 3300 && cycleScore < 3900;
        
        Color accentColor;
        Color glowColor;
        Color boxBgColor;

        if (isAutumn) {
            accentColor = Color.ORANGE;
            glowColor = new Color(255, 140, 0, 100);
            boxBgColor = new Color(30, 15, 5, 220);
        } else if (isSnow) {
            accentColor = new Color(150, 220, 255);
            glowColor = new Color(150, 220, 255, 100);
            boxBgColor = new Color(15, 25, 40, 220);
        } else if (isLava) {
            accentColor = Color.RED;
            glowColor = new Color(255, 40, 0, 100);
            boxBgColor = new Color(35, 15, 15, 220);
        } else {
            accentColor = Color.CYAN;
            glowColor = new Color(0, 255, 255, 100);
            boxBgColor = new Color(20, 30, 40, 220);
        }

        if (isGlitching && Math.random() < 0.2) {
            accentColor = Math.random() < 0.5 ? Color.MAGENTA : Color.CYAN;
            glowColor = accentColor;
        }

        int boxX = 30;

        // CONTROLS BOX
        g2.setColor(boxBgColor);
        g2.fillRoundRect(boxX, 60, 240, 190, 20, 20);
        g2.setColor(glowColor);
        g2.drawRoundRect(boxX, 60, 240, 190, 20, 20);

        g2.setFont(new Font("SansSerif", Font.BOLD, 20));
        g2.setColor(accentColor);
        g2.drawString("CONTROLS", boxX + 60, 90);

        g2.setFont(new Font("SansSerif", Font.PLAIN, 15));
        g2.setColor(Color.WHITE);
        int textY = 120;
        g2.drawString("LEFT / RIGHT  - Move", boxX + 20, textY);
        g2.drawString("UP ARROW      - Rotate", boxX + 20, textY + 25);
        g2.drawString("DOWN ARROW    - Soft Drop", boxX + 20, textY + 50);
        g2.drawString("SPACE         - Instant Drop", boxX + 20, textY + 75);
        g2.drawString("ESC           - Pause", boxX + 20, textY + 100);
        g2.drawString("R             - Restart", boxX + 20, textY + 125);

        // SCORE BOX
        int scoreX = BOARD_X + (COLS * BLOCK_SIZE) + 30;
        g2.setColor(boxBgColor);
        g2.fillRoundRect(scoreX, 60, 180, 100, 20, 20);
        g2.setColor(glowColor);
        g2.drawRoundRect(scoreX, 60, 180, 100, 20, 20);

        g2.setColor(accentColor);
        g2.setFont(new Font("SansSerif", Font.BOLD, 24));
        g2.drawString("SCORE", scoreX + 45, 95);

        g2.setColor(Color.WHITE);
        String score = String.valueOf(Tetromino.currentScore);
        int sw = g2.getFontMetrics().stringWidth(score);
        g2.drawString(score, scoreX + (180 - sw) / 2, 130);

        g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
        g2.setColor(Color.LIGHT_GRAY);
        String speedTxt = "SPEED LVL: " + (Tetromino.currentScore / 1000 + 1);
        int stw = g2.getFontMetrics().stringWidth(speedTxt);
        g2.drawString(speedTxt, scoreX + (180 - stw) / 2, 150);

        // NEXT BOX
        g2.setColor(boxBgColor);
        g2.fillRoundRect(scoreX, 190, 180, 150, 20, 20);
        g2.setColor(glowColor);
        g2.drawRoundRect(scoreX, 190, 180, 150, 20, 20);

        g2.setColor(accentColor);
        g2.setFont(new Font("SansSerif", Font.BOLD, 24));
        g2.drawString("NEXT", scoreX + 55, 225);

        if (nextPiece != null) {
            nextPiece.drawPreviewCentered(g2, scoreX, 240, 180, 90, BLOCK_SIZE, Tetromino.currentScore);
        }
    }

    private void drawGrid(Graphics2D g2) {
        int cycleScore = Tetromino.currentScore % 5000;
        
        boolean isAutumn = cycleScore >= 4000;
        boolean isSnow = cycleScore >= 3000 && cycleScore < 4000;
        boolean isLava = cycleScore >= 2000 && cycleScore < 3000;
        boolean isFireStage = cycleScore >= 2300 && cycleScore < 3000;
        boolean isGlitching = cycleScore >= 3300 && cycleScore < 3900;
        long time = System.currentTimeMillis();

        if (isAutumn) g2.setColor(new Color(25, 10, 5));
        else if (isSnow) g2.setColor(new Color(10, 20, 35));
        else if (isLava) g2.setColor(new Color(25, 5, 5));
        else g2.setColor(new Color(5, 20, 25));
        
        g2.fillRect(BOARD_X, BOARD_Y, COLS * BLOCK_SIZE, ROWS * BLOCK_SIZE);

        if (isAutumn) {
            g2.setColor(new Color(255, 150, 50, 30));
        } else if (isSnow) {
            g2.setColor(new Color(150, 200, 255, 30));
        } else if (isFireStage) {
            g2.setColor(new Color(255, 120, 0, 45)); 
        } else {
            g2.setColor(isLava ? new Color(230, 50, 50, 15) : new Color(255, 255, 255, 20));
        }

        for (int r = 0; r <= ROWS; r++) {
            g2.drawLine(BOARD_X, BOARD_Y + r * BLOCK_SIZE, BOARD_X + COLS * BLOCK_SIZE, BOARD_Y + r * BLOCK_SIZE);
        }
        for (int c = 0; c <= COLS; c++) {
            g2.drawLine(BOARD_X + c * BLOCK_SIZE, BOARD_Y, BOARD_X + c * BLOCK_SIZE, BOARD_Y + ROWS * BLOCK_SIZE);
        }

        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                if (grid[r][c] != null) {
                    int px = BOARD_X + c * BLOCK_SIZE;
                    int py = BOARD_Y + r * BLOCK_SIZE;
                    
                    int drawX = px;
                    int drawY = py;

                    // GLITCH EFFECT JITTER
                    if (isGlitching && Math.random() < 0.25) {
                        drawX += (int) (Math.random() * 12 - 6);
                        drawY += (int) (Math.random() * 4 - 2);
                    }

                    GradientPaint gp;

                    if (isSnow) {
                        Color col = grid[r][c];
                        Color iceColor = new Color((col.getRed() + 255) / 2, (col.getGreen() + 255) / 2, 255);
                        gp = new GradientPaint(drawX, drawY, new Color(255, 255, 255, 220), drawX + BLOCK_SIZE, drawY + BLOCK_SIZE, iceColor);
                    } else if (isFireStage) {
                        gp = new GradientPaint(drawX, drawY, new Color(255, 140, 0), drawX + BLOCK_SIZE, drawY + BLOCK_SIZE, new Color(139, 0, 0));
                    } else {
                        gp = new GradientPaint(drawX, drawY, grid[r][c].brighter(), drawX + BLOCK_SIZE, drawY + BLOCK_SIZE, grid[r][c].darker());
                    }
                    
                    g2.setPaint(gp);
                    g2.fillRoundRect(drawX + 1, drawY + 1, BLOCK_SIZE - 2, BLOCK_SIZE - 2, 8, 8);

                    g2.setColor(new Color(0, 0, 0, 40));
                    g2.drawRoundRect(drawX + 2, drawY + 2, BLOCK_SIZE - 4, BLOCK_SIZE - 4, 8, 8);
                    
                    if (isSnow) g2.setColor(new Color(255, 255, 255, 150));
                    else if (isFireStage) g2.setColor(new Color(255, 90, 0));
                    else g2.setColor(new Color(255, 255, 255, 90));

                    g2.drawRoundRect(drawX, drawY, BLOCK_SIZE - 1, BLOCK_SIZE - 1, 8, 8);

                    if (isGlitching && Math.random() < 0.1) {
                        g2.setColor(Math.random() > 0.5 ? Color.CYAN : Color.MAGENTA);
                        g2.fillRect(drawX - 5, drawY + (int)(Math.random() * BLOCK_SIZE), BLOCK_SIZE + 10, 4);
                    }
                }
            }
        }

        if (isAutumn) {
            g2.setColor(new Color(255, 140, 0, 150));
            g2.setStroke(new BasicStroke(3));
            g2.drawRect(BOARD_X, BOARD_Y, COLS * BLOCK_SIZE, ROWS * BLOCK_SIZE);
        } else if (isSnow) {
            g2.setColor(new Color(150, 200, 255, 150));
            g2.setStroke(new BasicStroke(3));
            g2.drawRect(BOARD_X, BOARD_Y, COLS * BLOCK_SIZE, ROWS * BLOCK_SIZE);
        } else if (isFireStage) {
            int flicker = (int) (Math.sin(time * 0.03) * 3); 
            int alphaFlicker = 60 + (int) (Math.sin(time * 0.01) * 20);

            g2.setColor(new Color(255, 69, 0, alphaFlicker));
            g2.setStroke(new BasicStroke(6));
            g2.drawRect(BOARD_X - 3 - flicker, BOARD_Y - 3 - flicker, COLS * BLOCK_SIZE + 6 + flicker * 2, ROWS * BLOCK_SIZE + 6 + flicker * 2);

            g2.setColor(new Color(255, 220, 100));
            g2.setStroke(new BasicStroke(2));
            g2.drawRect(BOARD_X, BOARD_Y, COLS * BLOCK_SIZE, ROWS * BLOCK_SIZE);
        } else {
            g2.setColor(isLava ? Color.RED : new Color(0, 255, 255, 120));
            g2.setStroke(new BasicStroke(2));
            g2.drawRect(BOARD_X, BOARD_Y, COLS * BLOCK_SIZE, ROWS * BLOCK_SIZE);
        }
    }

    private void drawBreakEffects(Graphics2D g2) {
        for (int i = 0; i < breakEffects.size(); i++) {
            BreakEffect b = breakEffects.get(i);
            b.update();
            b.draw(g2);

            if (b.life <= 0) {
                breakEffects.remove(i);
                i--;
            }
        }
    }

    private void createHardDropEffect(Tetromino piece) {
        Random rand = new Random();
        for (int i = 0; i < piece.shape.length; i++) {
            for (int j = 0; j < piece.shape[i].length; j++) {
                if (piece.shape[i][j] != 0) {
                    boolean isBottom = true;
                    for (int k = i + 1; k < piece.shape.length; k++) {
                        if (piece.shape[k][j] != 0) {
                            isBottom = false;
                            break;
                        }
                    }
                    if (isBottom) {
                        int px = BOARD_X + (piece.x + j) * BLOCK_SIZE;
                        int py = BOARD_Y + (piece.y + i + 1) * BLOCK_SIZE; 
                        
                        for (int p = 0; p < 8; p++) {
                            dropParticles.add(new HardDropParticle(px + rand.nextInt(BLOCK_SIZE), py, piece.color));
                        }
                    }
                }
            }
        }
    }

    private void drawDropParticles(Graphics2D g2) {
        for (int i = 0; i < dropParticles.size(); i++) {
            HardDropParticle p = dropParticles.get(i);
            p.update();
            p.draw(g2);

            if (p.life <= 0) {
                dropParticles.remove(i);
                i--;
            }
        }
    }

    static class BreakEffect {
        int life = 20;
        List<MiniParticle> particles = new ArrayList<>();

        BreakEffect(int x, int y, Color color) {
            for (int i = 0; i < 5; i++) {
                particles.add(new MiniParticle(x, y, color));
            }
        }

        void update() {
            life--;
            for (MiniParticle p : particles) p.update();
        }

        void draw(Graphics2D g2) {
            for (MiniParticle p : particles) p.draw(g2);
        }
    }

    static class MiniParticle {
        float x, y, dx, dy;
        int life = 20; 
        Color c;

        MiniParticle(float x, float y, Color c) {
            this.x = x + 32 / 2.0f;
            this.y = y + 32 / 2.0f;
            this.c = c;

            Random r = new Random();
            dx = (r.nextFloat() - 0.5f) * 12;
            dy = (r.nextFloat() - 0.5f) * 12;
        }

        void update() {
            x += dx;
            y += dy;
            dy += 0.5f; 
            life--;
        }

        void draw(Graphics2D g2) {
            if (life <= 0) return;
            g2.setColor(c);
            g2.fillRect((int) x, (int) y, 5, 5);
        }
    }

    static class HardDropParticle {
        float x, y, dx, dy;
        int life, maxLife;
        Color c;

        HardDropParticle(float x, float y, Color c) {
            this.x = x;
            this.y = y;
            this.c = c;
            
            Random r = new Random();
            dx = (r.nextFloat() - 0.5f) * 10; 
            dy = -r.nextFloat() * 12;         
            
            maxLife = 15 + r.nextInt(15);
            life = maxLife;
        }

        void update() {
            x += dx;
            y += dy;
            dy += 0.8f; 
            life--;
        }

        void draw(Graphics2D g2) {
            if (life <= 0) return;
            int alpha = (int) (255 * ((float) life / maxLife));
            g2.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, alpha)));
            g2.fillRect((int) x, (int) y, 4, 4);
        }
    }
    
    private void drawPauseOverlay(Graphics2D g2) {
        g2.setColor(new Color(0, 0, 0, 170));
        g2.fillRect(BOARD_X, BOARD_Y, COLS * BLOCK_SIZE, ROWS * BLOCK_SIZE);

        g2.setFont(new Font("SansSerif", Font.BOLD, 44));
        String text = "PAUSED";
        int tw = g2.getFontMetrics().stringWidth(text);

        g2.setColor(new Color(0, 0, 0, 60));
        g2.drawString(text, BOARD_X + ((COLS * BLOCK_SIZE) - tw) / 2 + 4, BOARD_Y + ROWS * BLOCK_SIZE / 2 + 4);
        g2.setColor(Color.CYAN);
        g2.drawString(text, BOARD_X + ((COLS * BLOCK_SIZE) - tw) / 2, BOARD_Y + ROWS * BLOCK_SIZE / 2);
    }

    private void drawGameOverOverlay(Graphics2D g2) {
        int w = getWidth();
        int h = getHeight();

        g2.setColor(new Color(15, 20, 30, 230));
        g2.fillRect(0, 0, w, h);

        g2.setFont(new Font("SansSerif", Font.BOLD, 68));
        String over = "GAME OVER";
        int ow = g2.getFontMetrics().stringWidth(over);
        int titleY = h / 5;

        g2.setColor(new Color(0, 0, 0, 100));
        g2.drawString(over, (w - ow) / 2 + 4, titleY + 4);
        g2.setColor(Color.RED);
        g2.drawString(over, (w - ow) / 2, titleY);

        g2.setFont(new Font("SansSerif", Font.BOLD, 24));
        g2.setColor(Color.YELLOW);
        String scoreString = "FINAL SCORE: " + Tetromino.currentScore;
        int sw = g2.getFontMetrics().stringWidth(scoreString);
        g2.drawString(scoreString, (w - sw) / 2, titleY + 60);

        g2.setFont(new Font("SansSerif", Font.BOLD, 28));
        int fontHeight = g2.getFontMetrics().getAscent();
        int startY = h / 2 - 30;

        for (int i = 0; i < gameOverOptions.length; i++) {
            String text = gameOverOptions[i];
            int twOption = g2.getFontMetrics().stringWidth(text);
            int tx = (w - twOption) / 2;
            int ty = startY + (i * 65);

            gameOverHitboxes[i].setBounds(tx - 40, ty - fontHeight - 10, twOption + 80, fontHeight + 20);

            if (i == gameOverSelectedIndex) {
                g2.setColor(new Color(255, 0, 0, 30));
                g2.fillRoundRect(gameOverHitboxes[i].x, gameOverHitboxes[i].y, gameOverHitboxes[i].width, gameOverHitboxes[i].height, 12, 12);
                g2.setColor(Color.RED);
                g2.drawRoundRect(gameOverHitboxes[i].x, gameOverHitboxes[i].y, gameOverHitboxes[i].width, gameOverHitboxes[i].height, 12, 12);

                g2.setColor(Color.YELLOW);
                g2.drawString("> " + text + " <", tx - 22, ty);
            } else {
                g2.setColor(Color.WHITE);
                g2.drawString(text, tx, ty);
            }
        }
    }

    private String promptForNameAesthetic(int finalScore) {
        java.awt.Window window = SwingUtilities.getWindowAncestor(this);
        JDialog dialog = new JDialog(window, "Game Over", java.awt.Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setUndecorated(true);
        dialog.setSize(450, 250);
        dialog.setLocationRelativeTo(this);

        JPanel panel = new JPanel(null);
        panel.setBackground(new Color(20, 30, 40)); 
        panel.setBorder(BorderFactory.createLineBorder(Color.CYAN, 3));

        JLabel titleLabel = new JLabel("SYSTEM FAILURE");
        titleLabel.setFont(new Font("SansSerif", Font.BOLD, 32));
        titleLabel.setForeground(Color.RED);
        titleLabel.setBounds(0, 20, 450, 40);
        titleLabel.setHorizontalAlignment(SwingConstants.CENTER);
        panel.add(titleLabel);

        JLabel scoreLabel = new JLabel("FINAL SCORE: " + finalScore);
        scoreLabel.setFont(new Font("SansSerif", Font.BOLD, 18));
        scoreLabel.setForeground(Color.YELLOW);
        scoreLabel.setBounds(0, 70, 450, 30);
        scoreLabel.setHorizontalAlignment(SwingConstants.CENTER);
        panel.add(scoreLabel);

        JLabel promptLabel = new JLabel("ENTER YOUR NAME AND PRESS ENTER:");
        promptLabel.setFont(new Font("SansSerif", Font.BOLD, 14));
        promptLabel.setForeground(Color.CYAN);
        promptLabel.setBounds(0, 120, 450, 20);
        promptLabel.setHorizontalAlignment(SwingConstants.CENTER);
        panel.add(promptLabel);

        JTextField nameField = new JTextField();
        nameField.setFont(new Font("SansSerif", Font.BOLD, 20));
        nameField.setBackground(new Color(10, 15, 20));
        nameField.setForeground(Color.WHITE);
        nameField.setCaretColor(Color.CYAN);
        nameField.setBorder(BorderFactory.createLineBorder(Color.CYAN, 1));
        nameField.setHorizontalAlignment(JTextField.CENTER);
        nameField.setBounds(125, 150, 200, 40);
        panel.add(nameField);

        String[] result = new String[1]; 
        nameField.addActionListener(e -> {
            result[0] = nameField.getText();
            dialog.dispose(); 
        });

        dialog.add(panel);
        dialog.setVisible(true); 

        return result[0];
    }

private void handleGameOverAction() {
        switch (gameOverSelectedIndex) {
            case 0 -> startGame();
            case 1 -> {
                mainMenuPanel.setShowingLeaderboardMenu(true);
                inMenu = true;
                gameOver = false;
            }
            case 2 -> {
                inMenu = true;
                gameOver = false;
            }
        }
    }

    @Override
    public void keyPressed(KeyEvent e) {
        int key = e.getKeyCode();

        if (inMenu) {
            mainMenuPanel.handleKeyPressed(key, () -> {
                inMenu = false;
                startGame();
            });
            repaint();
            return;
        }

        if (gameOver) {
            switch (key) {
                case KeyEvent.VK_UP -> gameOverSelectedIndex = (gameOverSelectedIndex - 1 + gameOverOptions.length) % gameOverOptions.length;
                case KeyEvent.VK_DOWN -> gameOverSelectedIndex = (gameOverSelectedIndex + 1) % gameOverOptions.length;
                case KeyEvent.VK_ENTER -> handleGameOverAction();
            }
            repaint();
            return;
        }

        if (key == KeyEvent.VK_ESCAPE) {
            isPaused = !isPaused;
            repaint();
            return;
        }

        if (isPaused) return;

        switch (key) {
            case KeyEvent.VK_LEFT -> currentPiece.moveSide(grid, -1);
            case KeyEvent.VK_RIGHT -> currentPiece.moveSide(grid, 1);
            case KeyEvent.VK_UP -> currentPiece.rotate(grid);
            case KeyEvent.VK_DOWN -> {
                if (currentPiece.moveDown(grid)) {
                    lastUpdate = System.currentTimeMillis(); 
                } else {
                    lockAndNext();
                }
            }
            case KeyEvent.VK_SPACE -> {
                int oldY = currentPiece.y;
                while (currentPiece.moveDown(grid)) {}
                if (currentPiece.y > oldY) {
                    createHardDropEffect(currentPiece);
                    if (shakeDuration <= 0) { 
                        shakeDuration = 6; 
                        maxShakeDuration = 6;
                        shakeMagnitude = 5;
                    }
                }
                lockAndNext();
            }
            case KeyEvent.VK_R -> startGame();
        }

        repaint();
    }

    @Override
    public void keyReleased(KeyEvent e) {}

    @Override
    public void keyTyped(KeyEvent e) {}

    @Override
    public void mouseClicked(MouseEvent e) {
        int mx = e.getX();
        int my = e.getY();

        if (inMenu) {
            mainMenuPanel.handleMouseClicked(mx, my, () -> {
                inMenu = false;
                startGame();
            });
            repaint();
        } else if (gameOver) {
            for (int i = 0; i < gameOverHitboxes.length; i++) {
                if (gameOverHitboxes[i].contains(mx, my)) {
                    gameOverSelectedIndex = i;
                    handleGameOverAction();
                    repaint();
                    break;
                }
            }
        }
    }

    @Override
    public void mousePressed(MouseEvent e) {}

    @Override
    public void mouseReleased(MouseEvent e) {}

    @Override
    public void mouseEntered(MouseEvent e) {}

    @Override
    public void mouseExited(MouseEvent e) {}

    @Override
    public void mouseMoved(MouseEvent e) {
        int mx = e.getX();
        int my = e.getY();

        if (inMenu) {
            mainMenuPanel.handleMouseMoved(mx, my);
            repaint(); 
        } else if (gameOver) {
            for (int i = 0; i < gameOverHitboxes.length; i++) {
                if (gameOverHitboxes[i].contains(mx, my)) {
                    gameOverSelectedIndex = i;
                    repaint();
                    break;
                }
            }
        }
    }

    @Override
    public void mouseDragged(MouseEvent e) {}


    public static void main(String[] args) {
        JFrame frame = new JFrame("Tetrixel");
        Tetrixel game = new Tetrixel();

        frame.add(game);
        frame.setUndecorated(true);
        frame.setExtendedState(JFrame.MAXIMIZED_BOTH);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.pack();
        frame.setVisible(true);
        
        game.initGame();
        game.requestFocusInWindow();
    }
}

class Tetromino {
    int[][] shape;
    Color color;
    int x, y;

    static Random rand = new Random();
    public static int currentScore = 0;

    static int[][][] shapes = {
            {{1, 1, 1, 1}},
            {{1, 1}, {1, 1}},
            {{0, 1, 0}, {1, 1, 1}},
            {{1, 1, 0}, {0, 1, 1}},
            {{0, 1, 1}, {1, 1, 0}},
            {{1, 0, 0}, {1, 1, 1}},
            {{0, 0, 1}, {1, 1, 1}}
    };

    static Color[] colors = {
            new Color(0, 255, 255),
            Color.YELLOW,
            new Color(255, 0, 255),
            Color.GREEN,
            Color.RED,
            new Color(255, 165, 0),
            new Color(0, 100, 255)
    };

    public Tetromino() {
        int i = rand.nextInt(shapes.length);
        shape = shapes[i];
        color = colors[i];
        resetPosition();
    }

    public static void addScore(int points) {
        currentScore += points;
    }

    public static void resetScore() {
        currentScore = 0;
    }

    public final void resetPosition() {
        x = 3;
        y = 0;
    }

    public boolean moveDown(Color[][] grid) {
        if (!collision(grid, x, y + 1)) {
            y++;
            return true;
        }
        return false;
    }

    public void moveSide(Color[][] grid, int dir) {
        if (!collision(grid, x + dir, y)) {
            x += dir;
        }
    }

    public void rotate(Color[][] grid) {
        int[][] rotated = new int[shape[0].length][shape.length];

        for (int i = 0; i < shape.length; i++) {
            for (int j = 0; j < shape[0].length; j++) {
                rotated[j][shape.length - 1 - i] = shape[i][j];
            }
        }

        int[][] old = shape;
        shape = rotated;

        if (collision(grid, x, y)) {
            if (!collision(grid, x - 1, y)) x--;
            else if (!collision(grid, x + 1, y)) x++;
            else shape = old;
        }
    }

    public boolean collision(Color[][] grid, int nx, int ny) {
        for (int i = 0; i < shape.length; i++) {
            for (int j = 0; j < shape[i].length; j++) {
                if (shape[i][j] != 0) {
                    int gx = nx + j;
                    int gy = ny + i;

                    if (gx < 0 || gx >= 10 || gy >= 20) return true;
                    if (gy >= 0 && grid[gy][gx] != null) return true;
                }
            }
        }
        return false;
    }

    public void lock(Color[][] grid) {
        for (int i = 0; i < shape.length; i++) {
            for (int j = 0; j < shape[i].length; j++) {
                if (shape[i][j] != 0) {
                    grid[y + i][x + j] = color;
                }
            }
        }
    }

    public void draw(Graphics g, int size, int offsetX, int offsetY, int score) {
        drawShape(g, x, y, size, offsetX, offsetY, color, 255, score);
    }

    public void drawGhost(Graphics g, int size, int offsetX, int offsetY, Color[][] grid) {
        int ghostY = y;
        while (!collision(grid, x, ghostY + 1)) {
            ghostY++;
        }
        drawShape(g, x, ghostY, size, offsetX, offsetY, color, 60, currentScore);
    }

    private void drawShape(Graphics g, int tx, int ty, int size, int offsetX, int offsetY, Color c, int alpha, int score) {
        Graphics2D g2 = (Graphics2D) g;

        int cycleScore = score % 5000;
        boolean isSnow = cycleScore >= 3000 && cycleScore < 4000;
        boolean isFireStage = cycleScore >= 2300 && cycleScore < 3000;
        boolean isGlitching = cycleScore >= 3300 && cycleScore < 3900;

        Color fillBrighter = new Color(c.brighter().getRed(), c.brighter().getGreen(), c.brighter().getBlue(), alpha);
        Color fillDarker = new Color(c.darker().getRed(), c.darker().getGreen(), c.darker().getBlue(), alpha);

        for (int i = 0; i < shape.length; i++) {
            for (int j = 0; j < shape[i].length; j++) {
                if (shape[i][j] != 0) {
                    int px = (tx + j) * size + offsetX;
                    int py = (ty + i) * size + offsetY;

                    int drawX = px;
                    int drawY = py;

                    if (isGlitching && Math.random() < 0.25) {
                        drawX += (int) (Math.random() * 12 - 6);
                        drawY += (int) (Math.random() * 4 - 2);
                    }

                    GradientPaint gp;

                    if (isSnow) {
                        Color iceColor = new Color((c.getRed() + 255) / 2, (c.getGreen() + 255) / 2, 255, alpha);
                        gp = new GradientPaint(drawX, drawY, new Color(255, 255, 255, alpha), drawX + size, drawY + size, iceColor);
                    } else if (isFireStage) {
                        gp = new GradientPaint(drawX, drawY, new Color(255, 140, 0, alpha), drawX + size, drawY + size, new Color(139, 0, 0, alpha));
                    } else {
                        gp = new GradientPaint(drawX, drawY, fillBrighter, drawX + size, drawY + size, fillDarker);
                    }
                    
                    g2.setPaint(gp);
                    g2.fillRoundRect(drawX + 1, drawY + 1, size - 2, size - 2, 8, 8);

                    if (isSnow) g2.setColor(new Color(255, 255, 255, (int)(alpha * 0.7)));
                    else if (isFireStage) g2.setColor(new Color(255, 90, 0, alpha));
                    else g2.setColor(new Color(255, 255, 255, alpha));

                    g2.drawRoundRect(drawX, drawY, size - 1, size - 1, 8, 8);

                    if (isGlitching && Math.random() < 0.1) {
                        g2.setColor(Math.random() > 0.5 ? new Color(0, 255, 255, alpha) : new Color(255, 0, 255, alpha));
                        g2.fillRect(drawX - 5, drawY + (int)(Math.random() * size), size + 10, 4);
                    }
                }
            }
        }
    }

    public void drawPreviewCentered(Graphics g, int bx, int by, int bw, int bh, int size, int score) {
        int offsetX = bx + (bw - shape[0].length * size) / 2;
        int offsetY = by + (bh - shape.length * size) / 2 + 5;

        Graphics2D g2 = (Graphics2D) g;
        int cycleScore = score % 5000;
        boolean isSnow = cycleScore >= 3000 && cycleScore < 4000;
        boolean isFireStage = cycleScore >= 2300 && cycleScore < 3000;
        boolean isGlitching = cycleScore >= 3300 && cycleScore < 3900;

        for (int i = 0; i < shape.length; i++) {
            for (int j = 0; j < shape[i].length; j++) {
                if (shape[i][j] != 0) {
                    int px = offsetX + j * size;
                    int py = offsetY + i * size;

                    int drawX = px;
                    int drawY = py;

                    if (isGlitching && Math.random() < 0.2) {
                        drawX += (int) (Math.random() * 8 - 4);
                    }

                    GradientPaint gp;

                    if (isSnow) {
                        Color iceColor = new Color((color.getRed() + 255) / 2, (color.getGreen() + 255) / 2, 255);
                        gp = new GradientPaint(drawX, drawY, Color.WHITE, drawX + size, drawY + size, iceColor);
                    } else if (isFireStage) {
                        gp = new GradientPaint(drawX, drawY, new Color(255, 140, 0), drawX + size, drawY + size, new Color(139, 0, 0));
                    } else {
                        gp = new GradientPaint(drawX, drawY, color.brighter(), drawX + size, drawY + size, color.darker());
                    }
                    
                    g2.setPaint(gp);
                    g2.fillRoundRect(drawX, drawY, size - 2, size - 2, 6, 6);

                    if (isSnow) g2.setColor(new Color(255, 255, 255, 180));
                    else if (isFireStage) g2.setColor(new Color(255, 90, 0));
                    else g2.setColor(new Color(255, 255, 255, 90));

                    g2.drawRoundRect(drawX, drawY, size - 2, size - 2, 6, 6);
                }
            }
        }
    }
}

class MainMenuPanel {
    private final int width;
    private final int height;
    private int selectedIndex = 0;
    private boolean showingLeaderboardMenu = false;
    private final String[] options = {"START GAME", "LEADERBOARD", "EXIT"};
    private final Rectangle[] hitboxes = new Rectangle[options.length];

    // --- ADDED AUDIO TOGGLE SWIFT SWITCH CONTROLS ---
    private boolean audioOn = true;
    private final Rectangle audioHitbox = new Rectangle();
    private boolean audioHovered = false;
    private Runnable audioToggleAction;

    public MainMenuPanel(int width, int height) {
        this.width = width;
        this.height = height;
        for (int i = 0; i < hitboxes.length; i++) {
            hitboxes[i] = new Rectangle();
        }
    }

    public void setShowingLeaderboardMenu(boolean showing) {
        this.showingLeaderboardMenu = showing;
    }

    // --- AUDIO HELPER GETTERS & HOOKS ---
    public boolean isAudioOn() {
        return audioOn;
    }

    public void setAudioToggleAction(Runnable action) {
        this.audioToggleAction = action;
    }

    public void draw(Graphics2D g2) {
        if (showingLeaderboardMenu) {
            g2.setColor(new Color(10, 15, 20));
            g2.fillRect(0, 0, width, height);
            Leaderboard.drawLeaderboard(g2, width, height, true);
            return;
        }

        // --- DRAW AUDIO TOGGLE BUTTON (TOP RIGHT) ---
        audioHitbox.setBounds(width - 180, 40, 140, 45);
        g2.setColor(audioHovered ? new Color(0, 255, 255, 40) : new Color(20, 30, 40, 220));
        g2.fillRoundRect(audioHitbox.x, audioHitbox.y, audioHitbox.width, audioHitbox.height, 10, 10);
        g2.setColor(Color.CYAN);
        g2.drawRoundRect(audioHitbox.x, audioHitbox.y, audioHitbox.width, audioHitbox.height, 10, 10);
        
        g2.setFont(new Font("SansSerif", Font.BOLD, 16));
        g2.setColor(audioOn ? Color.GREEN : Color.RED);
        String audioText = "AUDIO: " + (audioOn ? "ON" : "OFF");
        int atw = g2.getFontMetrics().stringWidth(audioText);
        g2.drawString(audioText, audioHitbox.x + (audioHitbox.width - atw) / 2, audioHitbox.y + 28);

        g2.setColor(Color.CYAN);
        g2.setFont(new Font("SansSerif", Font.BOLD, 72));
        String title = "TETRIXEL";
        int tw = g2.getFontMetrics().stringWidth(title);
        g2.drawString(title, (width - tw) / 2, height / 4);

        g2.setFont(new Font("SansSerif", Font.BOLD, 32));
        int fontHeight = g2.getFontMetrics().getAscent();
        int startY = height / 2 - 30;
        
        for (int i = 0; i < options.length; i++) {
            String txt = options[i];
            int sw = g2.getFontMetrics().stringWidth(txt);
            int sx = (width - sw) / 2;
            int sy = startY + (i * 70);

            hitboxes[i].setBounds(sx - 40, sy - fontHeight - 10, sw + 80, fontHeight + 25);

            if (i == selectedIndex) {
                g2.setColor(new Color(0, 255, 255, 40));
                g2.fillRoundRect(hitboxes[i].x, hitboxes[i].y, hitboxes[i].width, hitboxes[i].height, 15, 15);
                g2.setColor(Color.CYAN);
                g2.drawRoundRect(hitboxes[i].x, hitboxes[i].y, hitboxes[i].width, hitboxes[i].height, 15, 15);

                g2.setColor(Color.YELLOW);
                g2.drawString(txt, sx, sy);
            } else {
                g2.setColor(Color.WHITE);
                g2.drawString(txt, sx, sy);
            }
        }
    }

    public void handleKeyPressed(int keyCode, Runnable onStartGame) {
        if (showingLeaderboardMenu) {
            if (keyCode == KeyEvent.VK_ESCAPE || keyCode == KeyEvent.VK_ENTER) {
                showingLeaderboardMenu = false;
            }
            return;
        }

        switch (keyCode) {
            case KeyEvent.VK_UP -> selectedIndex = (selectedIndex - 1 + options.length) % options.length;
            case KeyEvent.VK_DOWN -> selectedIndex = (selectedIndex + 1) % options.length;
            case KeyEvent.VK_ENTER -> evaluateSelection(onStartGame);
        }
    }

    public void handleMouseMoved(int mx, int my) {
        if (showingLeaderboardMenu) return;
        
        // --- HOVER CHECKS FOR AUDIO TOGGLE ---
        audioHovered = audioHitbox.contains(mx, my);
        
        for (int i = 0; i < hitboxes.length; i++) {
            if (hitboxes[i].contains(mx, my)) {
                selectedIndex = i;
                break;
            }
        }
    }

    public void handleMouseClicked(int mx, int my, Runnable onStartGame) {
        if (showingLeaderboardMenu) {
            showingLeaderboardMenu = false;
            return;
        }
        
        // --- PROCESS MOUSE CLICK ON AUDIO SWITCH ---
        if (audioHitbox.contains(mx, my)) {
            audioOn = !audioOn;
            if (audioToggleAction != null) {
                audioToggleAction.run();
            }
            return;
        }
        
        for (int i = 0; i < hitboxes.length; i++) {
            if (hitboxes[i].contains(mx, my)) {
                selectedIndex = i;
                evaluateSelection(onStartGame);
                break;
            }
        }
    }

    private void evaluateSelection(Runnable onStartGame) {
        switch (selectedIndex) {
            case 0 -> onStartGame.run();
            case 1 -> showingLeaderboardMenu = true;
            case 2 -> System.exit(0);
        }
    }
}

class Leaderboard {
    
    // 1. Create a mini-object to hold BOTH the name and the score together
    static class Record {
        String name;
        int score;
        
        Record(String n, int s) {
            this.name = n;
            this.score = s;
        }
    }

    // 2. Change the list to hold Records instead of just numbers
    private static final List<Record> scores = new ArrayList<>();

    public static void loadLeaderboard() {
        if (scores.isEmpty()) {
            scores.add(new Record("BOT_ALPHA", 5000));
            scores.add(new Record("BOT_BETA", 3500));
            scores.add(new Record("BOT_GAMMA", 1200));
        }
    }

    public static void submitScore(String name, int score) {
        scores.add(new Record(name, score));
        // Sort highest scores to the top!
        scores.sort((a, b) -> b.score - a.score);
    }

    public static void drawLeaderboard(Graphics2D g2, int w, int h, boolean completeScreen) {
        g2.setFont(new Font("SansSerif", Font.BOLD, 38));
        g2.setColor(Color.CYAN);
        String title = "LEADERBOARD";
        int tw = g2.getFontMetrics().stringWidth(title);
        g2.drawString(title, (w - tw) / 2, h / 4);

        g2.setFont(new Font("SansSerif", Font.PLAIN, 24));
        g2.setColor(Color.WHITE);
        
        // 3. Draw the actual names and scores dynamically!
        for (int i = 0; i < Math.min(scores.size(), 5); i++) {
            Record r = scores.get(i);
            String record = (i + 1) + ". " + r.name + " - " + r.score;
            int rw = g2.getFontMetrics().stringWidth(record);
            g2.drawString(record, (w - rw) / 2, h / 2 - 40 + (i * 40));
        }

        g2.setFont(new Font("SansSerif", Font.ITALIC, 16));
        g2.setColor(Color.LIGHT_GRAY);
        String resetMsg = completeScreen ? "Press 'ESC' or Click Anywhere to Return to Main Menu" : "";
        int mw = g2.getFontMetrics().stringWidth(resetMsg);
        g2.drawString(resetMsg, (w - mw) / 2, h - 100);
    }
}

class MusicPlayer {
    private Clip clip;

    public void playMusic(String filePath) {
        try {
            File musicPath = new File(filePath);
            if (musicPath.exists()) {
                AudioInputStream audioInput = AudioSystem.getAudioInputStream(musicPath);
                clip = AudioSystem.getClip();
                clip.open(audioInput);
                
                if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                    FloatControl gainControl = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                    gainControl.setValue(-5.0f); 
                }
                
                clip.loop(Clip.LOOP_CONTINUOUSLY); 
                clip.start();
            } else {
                System.out.println("Cannot find the audio file: " + filePath);
            }
        } catch (UnsupportedAudioFileException | IOException | LineUnavailableException e) {
            System.out.println("Error playing music: " + e.getMessage());
        }
    }

    public void stopMusic() {
        if (clip != null && clip.isRunning()) {
            clip.stop();
        }
    }
}