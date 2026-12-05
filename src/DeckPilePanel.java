import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.function.IntConsumer;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;

// 그림을 누르면 더미 슬롯을 선택하고, 뽑기 요청은 GamePanel의 버튼에서 보낸다.
public class DeckPilePanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private final DeckDisplayState display;
    private static final int[] ANGLES = {-15, 12, -9, 13, -12, 10, 14, -13, 8, -11, 13, -8, -10, 14, -12, 11, -14, 9};
    private static final int[] JITTER = {0, 9, -8, 6, -5, 2, 15, -6, 12, -9, 7, -3, -4, 11, -10, 9, -7, 4};

    public DeckPilePanel(DeckDisplayState display, IntConsumer onSelect) {
        this.display = display;
        setOpaque(false);
        ToolTipManager.sharedInstance().registerComponent(this);
        addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent event) {
                if (!isEnabled() || !SwingUtilities.isLeftMouseButton(event)) return;
                int slot = slotAt(event.getPoint());
                if (slot != 0) onSelect.accept(slot);
            }
        });
    }

    public String getToolTipText(MouseEvent event) {
        int slot = slotAt(event.getPoint());
        return slot == 0 ? null : "더미 " + slot + "번";
    }

    private double cellHeight() {
        return getHeight() / (double)Math.max(3, (display.slots.length + 5) / 6);
    }

    private Rectangle cardBounds() {
        int height = (int)(cellHeight() * 0.78);
        int width = height * 2 / 3;
        return new Rectangle(-width / 2, -height / 2, width, height);
    }

    private AffineTransform cardTransform(int index) {
        double x = (index % 6 + 0.5) * getWidth() / 6.0 + JITTER[index % JITTER.length] * getWidth() / 580.0;
        double y = (index / 6 + 0.5 + (index % 3 - 1) * 0.08) * cellHeight();
        AffineTransform transform = AffineTransform.getTranslateInstance(x, y);
        transform.rotate(Math.toRadians(ANGLES[index % ANGLES.length]));
        return transform;
    }

    private int slotAt(Point point) {
        Rectangle bounds = cardBounds();
        for (int i = display.slots.length - 1; i >= 0; i--) {
            if (display.isAvailable(i + 1) && cardTransform(i).createTransformedShape(bounds).contains(point)) {
                return i + 1;
            }
        }
        return 0;
    }

    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (display.remaining <= 0) {
            String text = "게임 시작 후 카드가 표시됩니다.";
            if (display.remaining == 0) text = "카드 더미가 비었습니다.";
            g.setColor(new Color(111, 75, 37));
            g.setFont(GuiAssets.font(Math.max(11, getHeight() / 12), false));
            g.drawString(text, Math.max(8, (getWidth() - g.getFontMetrics().stringWidth(text)) / 2), getHeight() / 2);
            return;
        }
        Rectangle bounds = cardBounds();
        for (int i = 0; i < display.slots.length; i++) {
            String color = display.slots[i];
            if (color.equals("EMPTY")) continue;
            Graphics2D card = (Graphics2D)g.create();
            card.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            card.transform(cardTransform(i));
            if (color.equals("UNKNOWN")) {
                card.setColor(new Color(144, 125, 99));
                card.fillRoundRect(bounds.x, bounds.y, bounds.width, bounds.height, 5, 5);
            } else {
                BufferedImage image = GuiAssets.WHITE_CARD;
                if (color.equals("BLACK")) image = GuiAssets.BLACK_CARD;
                card.drawImage(image, bounds.x, bounds.y, bounds.x + bounds.width, bounds.y + bounds.height,
                        77, 90, 948, 1448, null);
                if (display.selectedSlot == i + 1) {
                    card.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    card.setColor(GuiAssets.GOLD);
                    card.setStroke(new BasicStroke(Math.max(2, bounds.width / 8)));
                    card.drawRoundRect(bounds.x, bounds.y, bounds.width, bounds.height, 5, 5);
                }
            }
            card.dispose();
        }
    }
}
