import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.FlowLayout;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Vector;
import java.util.concurrent.TimeUnit;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.Timer;

// 서버 응답을 표시하고 버튼 입력을 기존 명령 전송에 연결한다.
public class GamePanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private final JavaChatClientView client;
    private final double scale;
    private final JLabel[] names = new JLabel[4];
    private final JLabel[] playerStates = new JLabel[4];
    private final JLabel[] extraLabels = new JLabel[4];
    private final JPanel[] cardRows = new JPanel[4];
    private final JPanel[] extras = new JPanel[4];
    private static final int CARDS_PER_ROW = 8;
    private static final int CARD_AREA_WIDTH = 624;
    private static final int CARD_AREA_HEIGHT = 172;
    private static final int CARD_FRAME_MS = 16;
    private static final long FLIP_DURATION_NANOS = TimeUnit.MILLISECONDS.toNanos(380);
    private static final int PREVIEW_WIDTH = 144;
    private static final int PREVIEW_HEIGHT = 225;
    private static final int PREVIEW_SHADOW_RADIUS = 22;
    private static final int PREVIEW_SHADOW_OFFSET = 3;
    private static final double PREVIEW_CENTER_X = 0.38;
    private static final double PREVIEW_CENTER_Y = 0.385;
    private static final double PREVIEW_START_SCALE = 0.92;
    private static final int PREVIEW_FADE_IN_MS = 150;
    private static final int PREVIEW_HOLD_MS = 700;
    private static final int PREVIEW_FADE_OUT_MS = 200;
    private static final int PREVIEW_FADE_OUT_START_MS = PREVIEW_FADE_IN_MS + PREVIEW_HOLD_MS;
    private final JButton drawButton;
    private final JButton guessOrRevealButton;
    private final JButton hintButton;
    private final JButton readyOrEndTurnButton;
    private final JButton leaveButton;
    private final JButton[] consonantButtons = new JButton[CardRules.CONSONANT_ORDER.length() + 1];
    private final JLabel roomLabel;
    private final JLabel countLabel;
    private final JLabel deckLabel;
    private final JLabel turnLabel;
    private final JLabel timeLabel;
    private final JTextArea statusLabel;
    private final JLabel selectionLabel;
    private final JTextArea chatArea;
    private final JTextField chatInput;
    private final DeckPilePanel deckPilePanel;
    private final JPanel board;
    private final Timer timer;
    final GameSounds gameSounds = new GameSounds();
    private final GameEventOverlay eventOverlay = new GameEventOverlay(gameSounds);
    private boolean turnSoundFinished;
    private boolean timeWarningShown;
    private final Timer flipTimer = new Timer(CARD_FRAME_MS, e -> updateCardFlips());
    private final Map<String, CardFlip> cardFlips = new HashMap<>();
    private final List<JavaChatClientView.ScreenCard> finalHandCards = new ArrayList<>();
    private final Timer previewTimer = new Timer(CARD_FRAME_MS, e -> updateDrawPreview());
    private BufferedImage drawPreview;
    private long previewStartedAt;
    private double previewElapsedMs;
    private JDialog hintDialog;
    private final Myaction listener = new Myaction();

    public GamePanel(JavaChatClientView client, int height) {
        this.client = client;
        scale = height / 887.0;
        setPreferredSize(new Dimension(height * 2, height));
        setLayout(null);
        setBackground(GuiAssets.INK);

        board = new ImagePanel(GuiAssets.GAME_PAPER) {
            private static final long serialVersionUID = 1L;
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D lines = (Graphics2D)g.create();
                lines.setColor(new Color(118, 76, 36, 160));
                lines.drawLine(px(665), px(16), px(665), px(568));
                lines.drawLine(px(16), px(292), px(1314), px(292));
                String id = client.turnPlayerId;
                if (!client.winnerId.isEmpty()) id = client.winnerId;
                int seat = seatFor(id);
                if (seat >= 0) {
                    int x = 11 + (seat % 2) * 665;
                    int y = 11 + (seat / 2) * 292;
                    lines.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    lines.setColor(new Color(255, 215, 66));
                    lines.setStroke(new BasicStroke(px(3)));
                    lines.drawRoundRect(px(x), px(y), px(643), px(270), px(12), px(12));
                }
                lines.dispose();
            }
        };
        put(board, 10, 10, 1330, 584);

        for (int i = 0; i < 4; i++) {
            int x = 10 + (i % 2) * 665;
            int y = 10 + (i / 2) * 292;
            names[i] = label("대기중…", x + 28, y + 22, 205, 40, 18, GuiAssets.IVORY);
            names[i].setIcon(GuiAssets.icon(GuiAssets.GAME_NAMEPLATE, px(205), px(40)));
            names[i].setHorizontalTextPosition(SwingConstants.CENTER);
            names[i].setVerticalTextPosition(SwingConstants.CENTER);
            playerStates[i] = label("", x + 250, y + 27, 180, 30, 17, GuiAssets.INK);
            extraLabels[i] = label("", x + 482, y + 17, 160, 20, 12, GuiAssets.INK);
            extras[i] = new JPanel(null);
            extras[i].setOpaque(false);
            put(extras[i], x + 482, y + 39, 160, 60);
            cardRows[i] = new JPanel(null);
            cardRows[i].setOpaque(false);
            put(cardRows[i], x + 20, y + 105, CARD_AREA_WIDTH, CARD_AREA_HEIGHT);
        }

        ImagePanel utility = new ImagePanel(GuiAssets.GAME_PAPER) {
            private static final long serialVersionUID = 1L;
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                g.setColor(new Color(118, 76, 36, 150));
                g.drawLine(px(615), px(20), px(615), px(252));
            }
        };
        put(utility, 10, 605, 1330, 272);
        JLabel deckIcon = label("", 30, 619, 38, 40, 18, GuiAssets.INK);
        deckIcon.setIcon(GuiAssets.icon(GuiAssets.GAME_DECK_ICON, px(38), px(40)));
        JLabel deckTitle = label("남은 카드", 77, 619, 135, 40, 24, GuiAssets.INK);
        deckTitle.setHorizontalAlignment(SwingConstants.LEFT);
        skin(GuiAssets.LOBBY_ROW, 222, 621, 92, 36);
        deckLabel = label("—", 222, 621, 92, 36, 23, GuiAssets.GOLD);
        deckPilePanel = new DeckPilePanel(client.deckDisplay, scale, slot -> {
            gameSounds.click(true);
            client.deckDisplay.selectedSlot = slot;
            refreshActions();
        });
        put(deckPilePanel, 25, 659, 580, 158);

        statusLabel = new JTextArea("서버에 접속하는 중입니다…");
        statusLabel.setEditable(false);
        statusLabel.setFocusable(false);
        statusLabel.setOpaque(false);
        statusLabel.setLineWrap(true);
        statusLabel.setWrapStyleWord(true);
        statusLabel.setForeground(GuiAssets.INK);
        statusLabel.setFont(GuiAssets.font(px(17), true));
        put(statusLabel, 650, 618, 650, 48);
        selectionLabel = label("상대 카드 선택 → 자음 선택", 650, 835, 650, 28, 17, GuiAssets.INK);
        selectionLabel.setHorizontalAlignment(SwingConstants.LEFT);
        for (int i = 0; i < consonantButtons.length; i++) {
            JButton key;
            String value;
            if (i == CardRules.CONSONANT_ORDER.length()) {
                value = "JOKER";
                key = new JokerButton();
                put(key, 1210, 676, 92, 140);
            } else {
                value = String.valueOf(CardRules.CONSONANT_ORDER.charAt(i));
                key = new ImageButton(value, GuiAssets.LOBBY_INPUT, GuiAssets.LOBBY_INPUT);
                put(key, 650 + (i % 7) * 78, 676 + (i / 7) * 76, 68, 64);
            }
            key.setActionCommand("LETTER " + value);
            key.setFont(GuiAssets.font(px(31), true));
            key.setForeground(GuiAssets.INK);
            key.setBorderPainted(true);
            key.setToolTipText(value.equals("JOKER") ? "조커 추리" : value + " 추리");
            key.addActionListener(listener);
            consonantButtons[i] = key;
        }

        skin(GuiAssets.LOBBY_ROW, 1360, 20, 180, 48);
        skin(GuiAssets.LOBBY_ROW, 1550, 20, 144, 48);
        roomLabel = label("방 대기", 1370, 22, 160, 44, 20, GuiAssets.IVORY);
        put(new StatusIcon(false), 1565, 31, 30, 28);
        countLabel = label("0 / 2", 1598, 22, 86, 44, 20, GuiAssets.IVORY);
        put(new SoundButton(gameSounds), 1710, 20, 48, 48);
        skin(GuiAssets.LOBBY_ROW, 1360, 90, 398, 60);
        label("▶  현재 턴", 1372, 100, 146, 40, 21, GuiAssets.GOLD);
        turnLabel = label("대기 중", 1520, 100, 225, 40, 22, GuiAssets.GOLD);
        skin(GuiAssets.LOBBY_ROW, 1360, 160, 398, 60);
        put(new StatusIcon(true), 1378, 175, 26, 29);
        label("남은 시간", 1413, 170, 133, 40, 21, GuiAssets.IVORY);
        timeLabel = label("—", 1565, 170, 172, 40, 26, GuiAssets.IVORY);
        skin(GuiAssets.LOBBY_ROW, 1360, 235, 398, 340);
        JLabel chatTitle = label("채팅", 1380, 249, 80, 38, 25, GuiAssets.IVORY);
        chatTitle.setHorizontalAlignment(SwingConstants.LEFT);
        chatArea = new JTextArea();
        chatArea.setEditable(false);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        chatArea.setOpaque(false);
        chatArea.setForeground(GuiAssets.IVORY);
        chatArea.setFont(GuiAssets.font(px(16), false));
        JScrollPane chatScroll = new JScrollPane(chatArea);
        chatScroll.setOpaque(false);
        chatScroll.getViewport().setOpaque(false);
        chatScroll.setBorder(BorderFactory.createEmptyBorder());
        put(chatScroll, 1380, 299, 354, 203);
        skin(GuiAssets.LOBBY_INPUT, 1377, 519, 364, 40);
        chatInput = new JTextField();
        chatInput.setOpaque(false);
        chatInput.setBorder(BorderFactory.createEmptyBorder());
        chatInput.setForeground(GuiAssets.INK);
        chatInput.setCaretColor(GuiAssets.INK);
        chatInput.setFont(GuiAssets.font(px(17), false));
        chatInput.setActionCommand("CHAT");
        chatInput.addActionListener(listener);
        put(chatInput, 1386, 522, 300, 33);
        clearButton("→", "CHAT", 1690, 520, 42, 37).setForeground(GuiAssets.INK);

        drawButton = imageButton("카드 뽑기", "DRAW", 225, 831, 180, 33, 17);
        guessOrRevealButton = imageButton("추리 실행", "GUESS_OR_REVEAL", 1360, 592, 398, 64, 26);
        hintButton = imageButton("힌트", "HINT", 1360, 668, 398, 64, 26);
        readyOrEndTurnButton = imageButton("준비하기", "READY_OR_END_TURN", 1360, 744, 398, 64, 26);
        leaveButton = imageButton("방 나가기", "LEAVE_ROOM", 1360, 836, 398, 34, 17);
        put(eventOverlay, 0, 0, 1774, 887);
        timer = new Timer(200, new ActionListener() {
            public void actionPerformed(ActionEvent e) { updateTime(); }
        });
        timer.start();
        refresh();
    }

    private int px(double value) { return Math.max(1, (int)Math.round(value * scale)); }

    private void put(java.awt.Component component, int x, int y, int w, int h) {
        component.setBounds(px(x), px(y), px(w), px(h));
        add(component, 0);
    }

    private void skin(BufferedImage image, int x, int y, int w, int h) {
        put(new ImagePanel(image), x, y, w, h);
    }

    private JLabel label(String text, int x, int y, int w, int h, int size, Color color) {
        JLabel label = new JLabel(text, SwingConstants.CENTER);
        label.setFont(GuiAssets.font(px(size), true));
        label.setForeground(color);
        put(label, x, y, w, h);
        return label;
    }

    private JButton imageButton(String text, String command, int x, int y, int w, int h, int size) {
        JButton button = new ImageButton(text, GuiAssets.LOBBY_ROW, GuiAssets.LOBBY_DISABLED);
        button.setActionCommand(command);
        button.setFont(GuiAssets.font(px(size), true));
        button.setForeground(GuiAssets.GOLD);
        button.addActionListener(listener);
        put(button, x, y, w, h);
        return button;
    }

    private JButton clearButton(String text, String command, int x, int y, int w, int h) {
        JButton button = new JButton(text);
        button.setActionCommand(command);
        button.setFont(GuiAssets.font(px(32), true));
        button.setForeground(GuiAssets.IVORY);
        button.setOpaque(false);
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setMargin(new java.awt.Insets(0, 0, 0, 0));
        button.addActionListener(listener);
        put(button, x, y, w, h);
        return button;
    }

    class JokerButton extends ImageButton {
        private static final long serialVersionUID = 1L;
        JokerButton() { super("", GuiAssets.LOBBY_INPUT, GuiAssets.LOBBY_INPUT); }
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D text = (Graphics2D)g.create();
            text.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            text.setColor(GuiAssets.INK);
            if (!isEnabled()) text.setColor(new Color(126, 110, 89));
            text.setFont(GuiAssets.font(px(16), true));
            text.drawString("조커", (getWidth() - text.getFontMetrics().stringWidth("조커")) / 2, px(28));
            text.setFont(GuiAssets.font(px(52), true));
            text.drawString("★", (getWidth() - text.getFontMetrics().stringWidth("★")) / 2, px(103));
            text.dispose();
        }
    }

    // 글꼴에 따라 기호가 깨지지 않도록 인원과 모래시계를 도형으로 그린다.
    class StatusIcon extends JPanel {
        private static final long serialVersionUID = 1L;
        private final boolean hourglass;
        StatusIcon(boolean hourglass) { this.hourglass = hourglass; setOpaque(false); }
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D icon = (Graphics2D)g.create();
            icon.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            icon.scale(getWidth() / 30.0, getHeight() / 30.0);
            icon.setColor(GuiAssets.IVORY);
            icon.setStroke(new BasicStroke(2));
            if (hourglass) {
                icon.drawLine(4, 2, 26, 2); icon.drawLine(4, 28, 26, 28);
                icon.drawPolyline(new int[]{7, 8, 22, 23}, new int[]{3, 8, 22, 27}, 4);
                icon.drawPolyline(new int[]{23, 22, 8, 7}, new int[]{3, 8, 22, 27}, 4);
                icon.fillPolygon(new int[]{10, 20, 15}, new int[]{8, 8, 13}, 3);
                icon.fillPolygon(new int[]{15, 8, 22}, new int[]{20, 26, 26}, 3);
            } else {
                icon.fillOval(3, 3, 10, 10); icon.fillOval(18, 6, 8, 8);
                icon.fillRoundRect(0, 16, 17, 12, 7, 7);
                icon.fillRoundRect(18, 17, 12, 11, 6, 6);
            }
            icon.dispose();
        }
    }

    // 서버 P1/P2를 왼쪽 위/오른쪽 아래에 배치한다. 빈 두 칸은 그대로 둔다.
    private int seatFor(String id) {
        if (id.equals("P1")) return 0;
        if (id.equals("P2")) return 3;
        if (id.equals("P3")) return 1;
        if (id.equals("P4")) return 2;
        return -1;
    }

    private String idForSeat(int seat) {
        if (seat == 0) return "P1";
        if (seat == 3) return "P2";
        if (seat == 1) return "P3";
        return "P4";
    }

    public void setStatus(String message) {
        statusLabel.setText(message);
        statusLabel.setToolTipText(message);
    }

    public void appendLog(String message) {
        chatArea.append(message + "\n");
        chatArea.setCaretPosition(chatArea.getDocument().getLength());
    }

    public void clearChat() { chatArea.setText(""); }

    public void stopTimer() {
        timer.stop();
        clearCardFlips();
        clearDrawPreview();
        closeHint();
        eventOverlay.clearEvents();
        gameSounds.close();
    }

    void showEvent(GameEventOverlay.Event event) {
        if (event == GameEventOverlay.Event.TIME_OUT || event == GameEventOverlay.Event.ELIMINATED
                || event == GameEventOverlay.Event.YOU_WIN || event == GameEventOverlay.Event.YOU_LOSE
                || event == GameEventOverlay.Event.GAME_ABORT) {
            turnSoundFinished = true;
            gameSounds.stopTimer();
        }
        eventOverlay.showEvent(event);
    }

    void beginTurn() {
        timeWarningShown = false;
        turnSoundFinished = false;
        gameSounds.stopTimer();
        eventOverlay.clearTimeWarning();
    }

    void resetEvents(boolean keepResult) {
        timeWarningShown = false;
        turnSoundFinished = false;
        gameSounds.reset(keepResult && eventOverlay.isResultVisible());
        if (!keepResult || !eventOverlay.isResultVisible()) eventOverlay.clearEvents();
    }

    private static class CardFlip {
        final String previousConsonant;
        final long startedAt = System.nanoTime();
        JButton button;
        boolean revealSoundPlayed;

        CardFlip(String previousConsonant) {
            this.previousConsonant = previousConsonant;
        }

        double progress(long now) {
            return Math.min(1.0, (now - startedAt) / (double) FLIP_DURATION_NANOS);
        }
    }

    void startCardFlip(String cardId, String previousConsonant) {
        cardFlips.put(cardId, new CardFlip(previousConsonant));
        flipTimer.start();
    }

    void playGuessReveal(String cardId) {
        CardFlip flip = cardFlips.get(cardId);
        if (flip == null || flip.revealSoundPlayed) return;
        flip.revealSoundPlayed = true;
        gameSounds.playFlip();
    }

    void waitForGameResult() {
        turnSoundFinished = true;
        gameSounds.waitForGameResult();
    }

    private void updateCardFlips() {
        long now = System.nanoTime();
        cardFlips.values().removeIf(flip -> {
            if (flip.button != null) flip.button.repaint();
            return flip.progress(now) >= 1.0;
        });
        if (!cardFlips.isEmpty()) return;

        flipTimer.stop();
        if (!finalHandCards.isEmpty()) {
            finalHandCards.clear();
            refresh();
        }
    }

    void finishCardFlips() {
        // 대기 상태로 즉시 돌아가도 마지막 공개가 끝날 때까지 손패 그림만 유지한다.
        if (!cardFlips.isEmpty()) finalHandCards.addAll(client.cards);
    }

    void clearCardFlips() {
        flipTimer.stop();
        cardFlips.clear();
        finalHandCards.clear();
    }

    void showDrawPreview(JavaChatClientView.ScreenCard card) {
        gameSounds.playDraw();
        // 이후 공개나 손패 삽입과 관계없이 뽑은 순간의 카드 앞면만 표시한다.
        int w = px(PREVIEW_WIDTH), h = px(PREVIEW_HEIGHT);
        int radius = px(PREVIEW_SHADOW_RADIUS), offset = px(PREVIEW_SHADOW_OFFSET);
        int padding = radius + offset;
        drawPreview = new BufferedImage(w + 2 * padding, h + 2 * padding, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = drawPreview.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.translate(padding, padding);
        // 카드에서 멀어질수록 옅어지는 그림자를 앞면과 함께 한 번만 그려 둔다.
        g.setComposite(AlphaComposite.Src);
        for (int i = radius; i > 0; i--) {
            double strength = (radius - i + 1.0) / radius;
            int arc = px(16) + 2 * i;
            g.setColor(new Color(35, 16, 5, (int)(116 * strength * strength)));
            g.fillRoundRect(-i, offset - i, w + 2 * i, h + 2 * i, arc, arc);
        }
        g.setComposite(AlphaComposite.SrcOver);
        drawCardFace(g, card, card.consonant, w, h, true);
        g.dispose();
        previewStartedAt = System.nanoTime();
        previewElapsedMs = 0;
        previewTimer.start();
    }

    private Rectangle previewBounds() {
        int w = drawPreview.getWidth(), h = drawPreview.getHeight();
        int x = (int)Math.round(getWidth() * PREVIEW_CENTER_X - w / 2.0);
        int y = (int)Math.round(getHeight() * PREVIEW_CENTER_Y - h / 2.0);
        return new Rectangle(x, y, w, h);
    }

    private void updateDrawPreview() {
        boolean entering = previewElapsedMs < PREVIEW_FADE_IN_MS;
        previewElapsedMs = (System.nanoTime() - previewStartedAt) / 1_000_000.0;
        if (previewElapsedMs >= PREVIEW_FADE_OUT_START_MS + PREVIEW_FADE_OUT_MS) {
            clearDrawPreview();
        } else if (entering || previewElapsedMs >= PREVIEW_FADE_OUT_START_MS) {
            // 유지 구간에는 같은 그림을 반복해서 갱신하지 않는다.
            repaint(previewBounds());
        }
    }

    void clearDrawPreview() {
        previewTimer.stop();
        if (drawPreview != null) {
            repaint(previewBounds());
            drawPreview = null;
        }
    }

    // 아래쪽 버튼만 다시 그리는 경우에도 확대 카드가 가려지지 않게 한다.
    @Override
    protected boolean isPaintingOrigin() { return drawPreview != null; }

    @Override
    protected void paintChildren(Graphics g) {
        super.paintChildren(g);
        if (drawPreview == null) return;

        double alpha = 1, zoom = 1;
        if (previewElapsedMs < PREVIEW_FADE_IN_MS) {
            double t = 1 - previewElapsedMs / PREVIEW_FADE_IN_MS;
            alpha = 1 - t * t;
            zoom = PREVIEW_START_SCALE + (1 - PREVIEW_START_SCALE) * alpha;
        } else if (previewElapsedMs > PREVIEW_FADE_OUT_START_MS) {
            double t = (previewElapsedMs - PREVIEW_FADE_OUT_START_MS) / PREVIEW_FADE_OUT_MS;
            alpha = 1 - t * t;
        }

        Rectangle bounds = previewBounds();
        Graphics2D g2 = (Graphics2D)g.create();
        g2.setComposite(AlphaComposite.SrcOver.derive((float)alpha));
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.translate(bounds.getCenterX(), bounds.getCenterY());
        g2.scale(zoom, zoom);
        g2.translate(-bounds.width / 2.0, -bounds.height / 2.0);
        g2.drawImage(drawPreview, 0, 0, null);
        g2.dispose();
    }

    public void showHint(String hint) {
        closeHint();
        final JDialog dialog = new JDialog(client, "힌트 안내", false);
        hintDialog = dialog;
        dialog.setUndecorated(true);
        dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);

        JPanel content = new JPanel(new BorderLayout(px(12), px(14)));
        content.setBackground(GuiAssets.INK);
        content.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(GuiAssets.GOLD, px(2)),
                BorderFactory.createEmptyBorder(px(18), px(24), px(18), px(24))));
        JLabel title = new JLabel("힌트 안내", SwingConstants.CENTER);
        title.setFont(GuiAssets.font(px(22), true));
        title.setForeground(GuiAssets.GOLD);
        content.add(title, BorderLayout.NORTH);

        JTextArea text = new JTextArea(hint);
        text.setEditable(false);
        text.setFocusable(false);
        text.setOpaque(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setFont(GuiAssets.font(px(22), true));
        text.setForeground(GuiAssets.IVORY);
        text.setPreferredSize(new Dimension(px(400), px(72)));
        content.add(text, BorderLayout.CENTER);

        JButton confirm = new ImageButton("확인", GuiAssets.LOBBY_GOLD, null);
        confirm.setFont(GuiAssets.font(px(20), true));
        confirm.setPreferredSize(new Dimension(px(130), px(42)));
        confirm.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                gameSounds.click(false);
                if (hintDialog == dialog) closeHint();
            }
        });
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        buttons.setOpaque(false);
        buttons.add(confirm);
        content.add(buttons, BorderLayout.SOUTH);
        dialog.setContentPane(content);
        dialog.getRootPane().setDefaultButton(confirm);
        dialog.pack();
        dialog.setLocationRelativeTo(client);
        dialog.setVisible(true);
        confirm.requestFocusInWindow();
    }

    public void closeHint() {
        if (hintDialog != null) {
            hintDialog.dispose();
            hintDialog = null;
        }
    }

    private void updateTime() {
        if (client.displayDeadline == 0) {
            timeLabel.setText("—");
            gameSounds.updateTimer(false);
            return;
        }
        long nanos = Math.max(0, client.displayDeadline - System.nanoTime());
        long seconds = (nanos + 999_999_999L) / 1_000_000_000L;
        timeLabel.setText(seconds + "초");
        timeLabel.setForeground(GuiAssets.IVORY);
        if (seconds <= 10) timeLabel.setForeground(new Color(255, 148, 106));
        boolean liveTurn = client.connected && client.roomState.equals("PLAYING") && client.isMyTurn()
                && client.timerPlayer.equals(client.turnPlayerId) && !turnSoundFinished
                && !client.turnPhase.equals("PLACING_JOKERS");
        gameSounds.updateTimer(liveTurn && seconds > 0 && seconds <= 10);
        if (!timeWarningShown && !turnSoundFinished && seconds > 0 && seconds <= 10
                && client.connected && client.roomState.equals("PLAYING")
                && client.isMyTurn() && client.timerPlayer.equals(client.turnPlayerId)
                && !client.turnPhase.equals("PLACING_JOKERS")) {
            timeWarningShown = true;
            showEvent(GameEventOverlay.Event.TEN_SECONDS);
        }
        // 표시만 줄인다. 시간 종료와 다음 차례 결정은 서버 응답을 기다린다.
    }

    public void refresh() {
        roomLabel.setText("방 선택");
        if (!client.roomId.isEmpty()) {
            roomLabel.setText(client.roomName.isEmpty() ? client.roomId : client.roomName);
        }
        roomLabel.setToolTipText(client.roomId + " · " + client.roomName);
        countLabel.setText(client.members.size() + " / " + client.capacity);
        deckLabel.setText("—");
        if (client.deckDisplay.remaining >= 0) deckLabel.setText(client.deckDisplay.remaining + "장");
        turnLabel.setText("대기 중");
        if (client.turnPhase.equals("PLACING_JOKERS")) turnLabel.setText("초기 배치");
        else if (client.roomState.equals("FINISHED")) turnLabel.setText("게임 종료");
        else if (!client.turnPlayerId.isEmpty()) turnLabel.setText(client.playerName(client.turnPlayerId));
        updateTime();

        if (client.turnPhase.equals("PLACING_JOKERS") && client.selectedPlacement.isEmpty()) {
            for (JavaChatClientView.ScreenCard card : client.cards) {
                if (card.owner.equals(client.ownPlayerId) && card.place.equals("UNPLACED")) {
                    client.selectedPlacement = card.id;
                    break;
                }
            }
        }
        for (int i = 0; i < 4; i++) refreshSeat(i);
        refreshActions();
        board.repaint();
        repaint();
    }

    private void refreshSeat(int seat) {
        String id = idForSeat(seat);
        String name = "";
        boolean ready = false;
        for (JavaChatClientView.RoomMember member : client.members) {
            if (("P" + member.number).equals(id)) { name = member.name; ready = member.ready; }
        }
        for (JavaChatClientView.ScreenPlayer player : client.players) {
            if (player.id.equals(id)) name = player.name;
        }
        names[seat].setText("대기중…");
        names[seat].setForeground(GuiAssets.IVORY);
        playerStates[seat].setText("");
        if (!name.isEmpty()) {
            String shown = name;
            if (name.equals(client.UserName)) { shown += " (나)"; names[seat].setForeground(GuiAssets.GOLD); }
            names[seat].setText(shown);
            names[seat].setToolTipText(shown);
            String state = "준비 전";
            if (ready) state = "준비 완료";
            if (client.roomState.equals("PLAYING")) state = id;
            if (client.turnPhase.equals("PLACING_JOKERS")) state = "초기 배치 중";
            if (client.roomState.equals("FINISHED")) state = "게임 종료";
            for (JavaChatClientView.ScreenPlayer player : client.players) {
                if (player.id.equals(id) && player.eliminated) state = "카드 모두 공개";
            }
            if (id.equals(client.winnerId)) state = "승리!";
            playerStates[seat].setText(state);
        }

        JPanel row = cardRows[seat]; row.removeAll();
        extras[seat].removeAll(); extraLabels[seat].setText("");
        Vector<JavaChatClientView.ScreenCard> hand = handFor(id);
        boolean own = id.equals(client.ownPlayerId);
        boolean placement = own && !client.selectedPlacement.isEmpty()
                && (client.turnPhase.equals("PLACING_JOKERS") || client.turnPhase.equals("DRAW_DONE"));
        int count = hand.size();
        boolean placeholders = count == 0 && !name.isEmpty() && client.turnPhase.equals("PLACING_JOKERS") && !own;
        if (placeholders) count = client.initialCardCount;
        
        int rowCount = Math.max(1, (count + CARDS_PER_ROW - 1) / CARDS_PER_ROW);
        int cardWidth = 64;
        int cardHeight = 100;
        int gap = 12;
        int rowGap = 8;
        int top = (CARD_AREA_HEIGHT - cardHeight) / 2;
        if (rowCount > 1) {
            cardHeight = Math.min(78, (CARD_AREA_HEIGHT - (rowCount - 1) * rowGap) / rowCount);
            cardWidth = cardHeight * 2 / 3;
            gap = 18;
            top = (CARD_AREA_HEIGHT - rowCount * cardHeight - (rowCount - 1) * rowGap) / 2;
        }
        for (int line = 0; line < rowCount; line++) {
            int first = line * CARDS_PER_ROW;
            int columns = Math.min(CARDS_PER_ROW, count - first);
            int lineWidth = columns * cardWidth + (columns + 1) * gap;
            int left = (CARD_AREA_WIDTH - lineWidth) / 2;
            int y = top + line * (cardHeight + rowGap);
            for (int column = 0; column < columns; column++) {
                int index = first + column;
                int x = left + gap + column * (cardWidth + gap);
                if (placement && slotAllowed(index) && (line == 0 || column > 0)) {
                    addSlot(row, index, x - gap / 2, y + cardHeight / 2);
                }
                JavaChatClientView.ScreenCard card = null;
                if (!placeholders) card = hand.get(index);
                CardButton button = new CardButton(card);
                button.setBounds(px(x), px(y), px(cardWidth), px(cardHeight));
                row.add(button);
            }
            // 줄 끝과 다음 줄 시작이 같은 슬롯이므로 줄 끝에 한 번만 표시한다.
            int endSlot = first + columns;
            if (placement && slotAllowed(endSlot)) {
                int x = left + gap + columns * (cardWidth + gap) - gap / 2;
                addSlot(row, endSlot, x, y + cardHeight / 2);
            }
        }
        if (count == 0 && !name.isEmpty() && client.roomState.equals("WAITING")) {
            JLabel waiting = new JLabel("2명 이상 모두 준비하면 시작합니다.", SwingConstants.CENTER);
            waiting.setForeground(new Color(112, 74, 36));
            waiting.setFont(GuiAssets.font(px(18), false));
            waiting.setBounds(0, px(60), px(CARD_AREA_WIDTH), px(40));
            row.add(waiting);
        }
        int extraIndex = 0;
        for (JavaChatClientView.ScreenCard card : client.cards) {
            if (!card.owner.equals(id) || card.place.equals("HAND")) continue;
            if (!card.place.equals("DRAWN") && !card.place.equals("UNPLACED")) continue;
            CardButton button = new CardButton(card);
            button.setBounds(px(28 + extraIndex * 50), 0, px(38), px(58));
            extras[seat].add(button);
            extraIndex++;
            extraLabels[seat].setText("뽑은 카드");
            if (card.place.equals("UNPLACED")) extraLabels[seat].setText("배치할 조커");
        }
        row.revalidate(); row.repaint();
        extras[seat].revalidate(); extras[seat].repaint();
    }

    private void addSlot(JPanel row, int slot, int centerX, int centerY) {
        JButton button = new JButton("+");
        button.setMargin(new java.awt.Insets(0, 0, 0, 0));
        button.setFont(GuiAssets.font(px(18), true));
        button.setBackground(new Color(250, 228, 177));
        button.setForeground(GuiAssets.INK);
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createLineBorder(new Color(155, 111, 45), 1));
        if (slot == client.selectedSlot) button.setBackground(GuiAssets.GOLD);
        button.setActionCommand("SLOT " + slot);
        button.setToolTipText("이 위치에 배치");
        button.addActionListener(listener);
        button.setBounds(px(centerX - 9), px(centerY - 14), px(18), px(28));
        row.add(button);
    }

    private Vector<JavaChatClientView.ScreenCard> handFor(String id) {
        Vector<JavaChatClientView.ScreenCard> hand = new Vector<>();
        List<JavaChatClientView.ScreenCard> cards = finalHandCards.isEmpty() ? client.cards : finalHandCards;
        for (JavaChatClientView.ScreenCard card : cards) {
            if (!card.owner.equals(id) || !card.place.equals("HAND")) continue;
            int index = 0;
            while (index < hand.size() && hand.get(index).slot <= card.slot) index++;
            hand.add(index, card);
        }
        return hand;
    }

    private boolean slotAllowed(int slot) {
        if (client.turnPhase.equals("PLACING_JOKERS")) return true;
        return client.isMyTurn() && client.validSlots.contains(slot);
    }

    private boolean canGuess() {
        return client.connected && client.roomState.equals("PLAYING") && client.isMyTurn()
                && (client.turnPhase.equals("DRAW_DONE") || client.turnPhase.equals("GUESS_NO_DRAW"));
    }

    private boolean canTarget(JavaChatClientView.ScreenCard card) {
        return canGuess() && !client.actionPending
                && card != null
                && !card.owner.equals(client.ownPlayerId)
                && card.place.equals("HAND")
                && !card.open;
    }

    private boolean isInGame() {
        return !client.ownPlayerId.isEmpty() && !client.roomState.equals("WAITING");
    }

    private void refreshActions() {
        boolean online = client.connected;
        boolean lobby = client.roomId.isEmpty();
        boolean playing = isInGame();
        boolean canDraw = online && client.roomState.equals("PLAYING") && client.isMyTurn()
                && client.turnPhase.equals("WAIT_DRAW") && !client.actionPending;
        deckPilePanel.refreshSlots(canDraw);

        boolean slotSelected = playing && client.deckDisplay.isAvailable(client.deckDisplay.selectedSlot);
        drawButton.setText(slotSelected ? "카드 뽑기 (" + client.deckDisplay.selectedSlot + "번)" : "카드 뽑기");
        drawButton.setEnabled(slotSelected && canDraw);

        if (playing && client.isMyTurn() && client.turnPhase.equals("CHOOSE_PENALTY")) {
            guessOrRevealButton.setText("선택 카드 공개");
            guessOrRevealButton.setEnabled(online && !client.selectedTarget.isEmpty() && !client.actionPending);
        } else {
            guessOrRevealButton.setText("추리 실행");
            guessOrRevealButton.setEnabled(canGuess() && !client.selectedTarget.isEmpty()
                    && !client.selectedConsonant.isEmpty() && !client.actionPending);
        }

        hintButton.setText("힌트 (" + client.hintCount + "개)");
        hintButton.setToolTipText(client.hintUsedThisTurn ? "이번 차례에 이미 사용했습니다."
                : "추리 성공 시 1개씩 최대 2개까지 적립됩니다. 상대 카드를 선택해 차례당 한 번 사용하세요.");
        hintButton.setEnabled(client.hintCount > 0 && !client.hintUsedThisTurn
                && canTarget(client.findCard(client.selectedTarget)));

        if (playing) {
            readyOrEndTurnButton.setText("턴 종료");
            readyOrEndTurnButton.setEnabled(canGuess() && client.guessedCorrectly && !client.actionPending);
        } else {
            readyOrEndTurnButton.setText(client.ownReady() ? "준비 취소" : "준비하기");
            readyOrEndTurnButton.setEnabled(online && !lobby && client.roomState.equals("WAITING") && !client.actionPending);
        }

        leaveButton.setEnabled(online && !lobby && !client.isRoomLeaveBlocked());
        if (client.isRoomLeaveBlocked()) {
            leaveButton.setToolTipText("3~4인으로 시작한 게임이 끝난 뒤 나갈 수 있습니다.");
        } else {
            leaveButton.setToolTipText("방을 나가고 로비로 돌아갑니다.");
        }
        for (JButton button : List.of(drawButton, guessOrRevealButton, hintButton, readyOrEndTurnButton, leaveButton)) {
            button.setForeground(button.isEnabled() ? GuiAssets.GOLD : GuiAssets.IVORY);
        }
        for (JButton key : consonantButtons) {
            key.setEnabled(canGuess() && !client.actionPending);
            key.setBorder(BorderFactory.createLineBorder(new Color(120, 85, 44), 1));
            if (key.getActionCommand().equals("LETTER " + client.selectedConsonant)) {
                key.setBorder(BorderFactory.createLineBorder(new Color(185, 102, 10), px(3)));
            }
        }
        selectionLabel.setText("상대 카드 → 자음 선택");
        if (!client.selectedTarget.isEmpty()) {
            String letter = client.selectedConsonant;
            if (letter.equals("JOKER")) letter = "조커";
            selectionLabel.setText("카드 선택됨 · " + letter);
        }
        chatInput.setEnabled(online);
    }

    private void sendAction(String command) {
        client.actionPending = true;
        client.sendCommand(command);
        refreshActions();
    }

    class Myaction implements ActionListener {
        public void actionPerformed(ActionEvent e) {
            String command = e.getActionCommand();
            if (e.getSource() instanceof JButton) {
                gameSounds.click(command.startsWith("CARD ") || command.startsWith("LETTER ")
                        || command.startsWith("SLOT "));
            }
            if (!client.connected) return;
            if (command.equals("CHAT")) {
                String text = chatInput.getText().trim();
                if (!text.isEmpty()) { client.sendCommand(text); chatInput.setText(""); }
                chatInput.requestFocusInWindow();
            } else if (command.startsWith("LETTER ")) {
                client.selectedConsonant = command.substring(7); refreshActions();
            } else if (command.startsWith("SLOT ")) {
                int slot = Integer.parseInt(command.substring(5));
                if (client.turnPhase.equals("PLACING_JOKERS")) {
                    client.sendCommand("/PLACE_JOKER " + client.selectedPlacement + " " + slot);
                } else client.sendCommand("/PLACE_DRAWN " + slot);
            } else if (command.startsWith("CARD ")) {
                JavaChatClientView.ScreenCard card = client.findCard(command.substring(5));
                if (card == null) return;
                if (card.owner.equals(client.ownPlayerId)) {
                    if (client.turnPhase.equals("PLACING_JOKERS") && card.place.equals("UNPLACED")) {
                        client.selectedPlacement = card.id;
                    } else if (client.isMyTurn() && client.turnPhase.equals("CHOOSE_PENALTY") && !card.open) {
                        client.selectedTarget = card.id;
                    }
                } else if (canTarget(card)) client.selectedTarget = card.id;
                refresh();
            } else if (command.equals("DRAW")) {
                if (isInGame() && drawButton.isEnabled()) sendAction("/DRAW " + client.deckDisplay.selectedSlot);
            } else if (command.equals("HINT")) {
                if (hintButton.isEnabled()) sendAction("/HINT " + client.selectedTarget);
            } else if (command.equals("GUESS_OR_REVEAL")) {
                if (!isInGame()) return;
                if (client.turnPhase.equals("CHOOSE_PENALTY")) {
                    sendAction("/REVEAL_PENALTY " + client.selectedTarget);
                } else {
                    sendAction("/GUESS " + client.selectedTarget + " " + client.selectedConsonant);
                }
            } else if (command.equals("READY_OR_END_TURN")) {
                if (isInGame()) sendAction("/TURN_END");
                else sendAction("/READY " + (client.ownReady() ? "0" : "1"));
            } else if (command.equals("LEAVE_ROOM")) {
                if (client.isRoomLeaveBlocked()) return;
                if (client.roomState.equals("PLAYING")) {
                    int answer = JOptionPane.showConfirmDialog(GamePanel.this,
                            "방을 나가면 진행 중인 게임이 중단됩니다. 나갈까요?", "방 나가기", JOptionPane.YES_NO_OPTION);
                    if (answer != JOptionPane.YES_OPTION) return;
                }
                client.sendCommand("/ROOM_LEAVE");
            }
        }
    }

    // 카드 이미지와 글자만 그린다. 공개 표시와 선택 테두리는 버튼에서 덧그린다.
    private void drawCardFace(Graphics2D g, JavaChatClientView.ScreenCard card, String text,
            int w, int h, boolean preview) {
        Color textColor = GuiAssets.IVORY;
        if (card == null) {
            g.setColor(new Color(128, 111, 89));
            g.fillRoundRect(1, 1, w - 2, h - 2, px(8), px(8));
        } else {
            boolean black = card.color.equals("BLACK");
            g.drawImage(black ? GuiAssets.BLACK_CARD : GuiAssets.WHITE_CARD, 0, 0, w, h, null);
            if (!black) textColor = GuiAssets.INK;
        }
        if (text.equals("JOKER")) text = "★";
        g.setFont(GuiAssets.font(Math.max(16, w * 48 / 100), true));
        g.setColor(textColor);
        if (preview) {
            // 확대 카드에는 자음과 별 모양의 실제 글자 영역을 중앙에 맞춘다.
            Rectangle glyph = g.getFont().createGlyphVector(g.getFontRenderContext(), text)
                    .getPixelBounds(null, 0, 0);
            g.drawString(text, (w - glyph.width) / 2 - glyph.x, (h - glyph.height) / 2 - glyph.y);
        } else {
            int tw = g.getFontMetrics().stringWidth(text);
            int ty = (h + g.getFontMetrics().getAscent()) / 2 - px(3);
            g.drawString(text, (w - tw) / 2, ty);
        }
    }

    class CardButton extends JButton {
        private static final long serialVersionUID = 1L;
        private final JavaChatClientView.ScreenCard card;
        CardButton(JavaChatClientView.ScreenCard card) {
            this.card = card;
            setContentAreaFilled(false); setBorderPainted(false); setFocusPainted(false);
            if (card != null) {
                // 버튼이 다시 만들어져도 시작 시각은 유지하고 다시 그릴 대상만 바꾼다.
                CardFlip flip = cardFlips.get(card.id);
                if (flip != null) flip.button = this;
                setActionCommand("CARD " + card.id); addActionListener(listener);
                setToolTipText("카드를 선택합니다.");
            } else setEnabled(false);
        }
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(); int h = getHeight();
            String text = card == null ? "?" : card.consonant;
            boolean showOpen = card != null && card.open;
            CardFlip flip = card == null ? null : cardFlips.get(card.id);
            if (flip != null) {
                double progress = flip.progress(System.nanoTime());
                // 버튼의 위치와 크기는 그대로 두고 카드 전체를 중앙 기준으로 그린다.
                double widthScale = Math.max(1.0 / w, Math.abs(Math.cos(Math.PI * progress)));
                g2.translate(w * (1 - widthScale) / 2, 0);
                g2.scale(widthScale, 1);
                if (progress < 0.5) {
                    text = flip.previousConsonant;
                    showOpen = false;
                }
            }
            drawCardFace(g2, card, text, w, h, false);
            if (showOpen) {
                Color textColor = g2.getColor();
                g2.setColor(new Color(194, 115, 24));
                g2.setStroke(new BasicStroke(px(2)));
                g2.drawRoundRect(1, 1, w - 3, h - 3, px(8), px(8));
                g2.setFont(GuiAssets.font(px(11), true));
                g2.setColor(textColor);
                g2.drawString("공개", px(7), h - px(7));
            }
            if (card != null && (card.id.equals(client.selectedTarget) || card.id.equals(client.selectedPlacement))) {
                g2.setColor(new Color(255, 196, 35)); g2.setStroke(new BasicStroke(px(3)));
                g2.drawRoundRect(1, 1, w - 3, h - 3, px(8), px(8));
            }
            g2.dispose();
        }
    }
}
