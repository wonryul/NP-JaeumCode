import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import javax.swing.JPanel;

// 더미는 표시만 한다. 카드 가져오기 요청은 GamePanel의 버튼에서 보낸다.
public class DeckPilePanel extends JPanel {
    private static final long serialVersionUID = 1L;
    final DeckDisplayState display = new DeckDisplayState();
    private static final int[] ANGLES = {-15, 12, -9, 13, -12, 10, 14, -13, 8, -11, 13, -8, -10, 14, -12, 11, -14, 9};
    private static final int[] JITTER = {0, 9, -8, 6, -5, 2, 15, -6, 12, -9, 7, -3, -4, 11, -10, 9, -7, 4};

    public DeckPilePanel() { setOpaque(false); }

    public void update(long seed, int total, int black, int white) {
        display.update(seed, total, black, white);
        repaint();
    }

    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (display.remaining() <= 0) {
            String text = "게임 시작 후 카드가 표시됩니다.";
            if (display.remaining() == 0) text = "카드 더미가 비었습니다.";
            g.setColor(new Color(111, 75, 37));
            g.setFont(GuiAssets.font(Math.max(11, getHeight() / 12), false));
            g.drawString(text, Math.max(8, (getWidth() - g.getFontMetrics().stringWidth(text)) / 2), getHeight() / 2);
            return;
        }
        int rows = Math.max(3, (display.slots.size() + 5) / 6);
        double cellWidth = getWidth() / 6.0;
        double cellHeight = getHeight() / (double)rows;
        int cardHeight = (int)(cellHeight * 0.78);
        int cardWidth = cardHeight * 2 / 3;
        for (int i = 0; i < display.slots.size(); i++) {
            String color = display.slots.get(i);
            if (color == null) continue;
            double centerX = (i % 6 + 0.5) * cellWidth + JITTER[i % JITTER.length] * getWidth() / 580.0;
            double centerY = (i / 6 + 0.5) * cellHeight + (i % 3 - 1) * cellHeight * 0.08;
            Graphics2D card = (Graphics2D)g.create();
            card.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            card.translate(centerX, centerY);
            card.rotate(Math.toRadians(ANGLES[i % ANGLES.length]));
            if (color.equals("UNKNOWN")) {
                card.setColor(new Color(144, 125, 99));
                card.fillRoundRect(-cardWidth / 2, -cardHeight / 2, cardWidth, cardHeight, 5, 5);
            } else {
                BufferedImage image = GuiAssets.WHITE_CARD;
                if (color.equals("BLACK")) image = GuiAssets.BLACK_CARD;
                card.drawImage(image, -cardWidth / 2, -cardHeight / 2, cardWidth / 2, cardHeight / 2,
                        77, 90, 948, 1448, null);
            }
            card.dispose();
        }
    }
}
