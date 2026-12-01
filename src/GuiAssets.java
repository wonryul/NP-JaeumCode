import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import javax.imageio.ImageIO;
import javax.swing.ImageIcon;


public class GuiAssets {
    public static final Color IVORY = new Color(249, 226, 176);
    public static final Color GOLD = new Color(244, 197, 87);
    public static final Color INK = new Color(49, 30, 17);
    public static final BufferedImage LOGIN = load("login_background.png");
    public static final BufferedImage CONNECT = load("connect_button.png");
    public static final BufferedImage BOARD = load("game_background.png");
    public static final BufferedImage BLACK_CARD = load("card_black.png");
    public static final BufferedImage WHITE_CARD = load("card_white.png");

    private static BufferedImage load(String name) {
        try {
            URL resource = GuiAssets.class.getResource("/images/" + name);
            if (resource != null) return ImageIO.read(resource);
            File file = new File("src/images", name);
            if (!file.isFile()) file = new File("images", name);
            BufferedImage image = ImageIO.read(file);
            if (image != null) return image;
        } catch (IOException e) {
            throw new IllegalStateException("이미지를 읽을 수 없습니다: " + name, e);
        }
        throw new IllegalStateException("이미지 파일을 확인해 주세요: " + name);
    }

    public static Font font(int size, boolean bold) {
        int style = Font.PLAIN;
        if (bold) style = Font.BOLD;
        return new Font("맑은 고딕", style, Math.max(10, size));
    }

    // 로그인 높이와 게임 화면 높이를 맞추고 게임 화면은 2:1로 연다.
    public static int screenHeight() {
        Rectangle area = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        int height = Math.min(740, area.height - 65);
        height = Math.min(height, (area.width - 40) / 2);
        return Math.max(360, height);
    }

    public static ImageIcon icon(BufferedImage image, int width, int height) {
        Image scaled = image.getScaledInstance(width, height, Image.SCALE_SMOOTH);
        return new ImageIcon(scaled);
    }
}
