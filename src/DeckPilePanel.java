import java.awt.Color;
import java.awt.Graphics;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.image.BufferedImage;
import java.util.function.IntConsumer;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.border.Border;

// 슬롯 버튼으로 더미에서 카드를 선택하고, 뽑기는 GamePanel의 버튼에서 확정한다.
public class DeckPilePanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private static final Color MASKED_COLOR = new Color(144, 125, 99);
    private static final Border MASKED_BORDER = BorderFactory.createLineBorder(new Color(111, 75, 37));
    private final ImageIcon blackBack;
    private final ImageIcon whiteBack;
    private final Border selectedBorder;
    private final DeckDisplayState display;
    private final IntConsumer onSelect;

    public DeckPilePanel(DeckDisplayState display, double scale, IntConsumer onSelect) {
        this.display = display;
        this.onSelect = onSelect;
        int columnGap = (int)Math.round(64 * scale);
        int rowGap = (int)Math.round(8 * scale);
        int cardHeight = Math.max(1, (int)Math.round(40 * scale));
        blackBack = cardBackIcon(GuiAssets.BLACK_CARD, cardHeight);
        whiteBack = cardBackIcon(GuiAssets.WHITE_CARD, cardHeight);
        setLayout(new GridLayout(0, 6, columnGap, rowGap));
        setBorder(BorderFactory.createEmptyBorder(rowGap / 2, columnGap / 2, rowGap / 2, columnGap / 2));
        selectedBorder = BorderFactory.createLineBorder(GuiAssets.GOLD, Math.max(2, (int)Math.round(3 * scale)));
        setOpaque(false);
    }

    private static ImageIcon cardBackIcon(BufferedImage card, int height) {
        int width = Math.max(1, Math.round(height * card.getWidth() / (float)card.getHeight()));
        return GuiAssets.icon(card, width, height);
    }

    private JButton createSlotButton(int slot) {
        JButton button = new JButton();
        button.setContentAreaFilled(false);
        button.setMargin(new Insets(0, 0, 0, 0));
        button.setBackground(MASKED_COLOR);
        String label = "더미 " + slot + "번";
        button.setToolTipText(label);
        button.getAccessibleContext().setAccessibleName(label);
        button.addActionListener(event -> onSelect.accept(slot));
        return button;
    }

    void refreshSlots(boolean canDraw) {
        if (getComponentCount() != display.slots.length) {
            removeAll();
            for (int slot = 1; slot <= display.slots.length; slot++) add(createSlotButton(slot));
            revalidate();
        }
        for (int i = 0; i < display.slots.length; i++) {
            JButton button = (JButton)getComponent(i);
            String state = display.slots[i];
            ImageIcon back = null;
            if ("BLACK".equals(state)) back = blackBack;
            else if ("WHITE".equals(state)) back = whiteBack;
            button.setIcon(back);
            button.setDisabledIcon(back);
            button.setOpaque(back == null);
            Border border = back == null ? MASKED_BORDER : null;
            button.setBorder(display.selectedSlot == i + 1 ? selectedBorder : border);
            button.setEnabled(canDraw && display.isAvailable(i + 1));
            // GridLayout은 숨긴 버튼의 칸도 유지한다.
            button.setVisible(!"EMPTY".equals(state));
        }
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (display.remaining > 0) return;
        String text = display.remaining == 0 ? "카드 더미가 비었습니다." : "게임 시작 후 카드가 표시됩니다.";
        g.setColor(new Color(111, 75, 37));
        g.setFont(GuiAssets.font(Math.max(11, getHeight() / 12), false));
        g.drawString(text, Math.max(8, (getWidth() - g.getFontMetrics().stringWidth(text)) / 2), getHeight() / 2);
    }
}
