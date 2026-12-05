import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.FontMetrics;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import javax.swing.JButton;

// 버튼의 바탕은 이미지로 그리고 글자와 클릭 처리는 JButton을 사용한다.
public class ImageButton extends JButton {
    private static final long serialVersionUID = 1L;
    private final BufferedImage background;
    private final BufferedImage disabledBackground;
    private final boolean plainImage;

    public ImageButton(String text, BufferedImage background, BufferedImage disabledBackground) {
        this(text, background, disabledBackground, false);
    }

    public ImageButton(String text, BufferedImage background, BufferedImage disabledBackground, boolean plainImage) {
        super(text);
        this.background = background;
        this.disabledBackground = disabledBackground;
        this.plainImage = plainImage;
        setOpaque(false);
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setMargin(new Insets(0, 0, 0, 0));
        setForeground(GuiAssets.INK);
    }

    protected void paintComponent(Graphics g) {
        BufferedImage image = background;
        if (!isEnabled() && disabledBackground != null) image = disabledBackground;
        if (plainImage) g.drawImage(image, 0, 0, getWidth(), getHeight(), null);
        else GuiAssets.drawSkin(g, image, getWidth(), getHeight());
        if (isEnabled() && getModel().isPressed()) {
            g.setColor(new Color(55, 32, 10, 45));
            g.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
        }
        Graphics2D text = (Graphics2D)g.create();
        text.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        text.setFont(getFont());
        text.setColor(getForeground());
        if (!isEnabled()) text.setColor(new Color(83, 73, 61));
        FontMetrics metrics = text.getFontMetrics();
        int x = (getWidth() - metrics.stringWidth(getText())) / 2;
        int y = (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent();
        text.drawString(getText(), x, y);
        text.dispose();
    }
}
