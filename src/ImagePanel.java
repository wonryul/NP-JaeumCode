import java.awt.Graphics;
import java.awt.image.BufferedImage;
import javax.swing.JPanel;

// 같은 바탕 이미지를 서로 다른 크기의 패널에서 사용한다.
public class ImagePanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private final BufferedImage background;

    public ImagePanel(BufferedImage background) {
        this.background = background;
        setOpaque(false);
        setLayout(null);
    }

    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        GuiAssets.drawSkin(g, background, getWidth(), getHeight());
    }
}
