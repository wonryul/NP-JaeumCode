import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.Graphics;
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
    public static final BufferedImage BLACK_CARD = loadCard("card_black.png");
    public static final BufferedImage WHITE_CARD = loadCard("card_white.png");

    public static final BufferedImage GAME_PAPER = loadSkin("game/paper_panel.png");
    public static final BufferedImage GAME_NAMEPLATE = loadSkin("game/nameplate.png");
    public static final BufferedImage GAME_DECK_ICON = loadSkin("game/deck_icon.png");
    public static final BufferedImage LOBBY_BACKGROUND = load("lobby/background.png");
    public static final BufferedImage LOBBY_ROW = loadSkin("lobby/room_row.png");
    public static final BufferedImage LOBBY_GOLD = loadSkin("lobby/button_gold.png");
    public static final BufferedImage LOBBY_DISABLED = loadSkin("lobby/button_disabled.png");
    public static final BufferedImage LOBBY_REFRESH = loadSkin("lobby/refresh.png");
    public static final BufferedImage LOBBY_INPUT = loadSkin("lobby/input.png");
    public static final BufferedImage[] LOBBY_AVATARS = {
        loadSkin("lobby/sejong.png"), loadSkin("lobby/young_scholar.png"),
        loadSkin("lobby/middle_scholar.png"), loadSkin("lobby/elder_scholar.png")
    };

    // 손패와 더미 버튼이 같은 카드 본체를 사용하도록 원본 바깥 여백을 제외한다.
    private static BufferedImage loadCard(String name) {
        return load(name).getSubimage(77, 90, 871, 1358);
    }

    // 투명한 여백은 제외하고 실제 이미지 영역을 컴포넌트에 맞춘다.
    private static BufferedImage loadSkin(String name) {
        BufferedImage image = load(name);
        int left = image.getWidth(), top = image.getHeight(), right = -1, bottom = -1;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if ((image.getRGB(x, y) >>> 24) < 64) continue;
                left = Math.min(left, x); top = Math.min(top, y);
                right = Math.max(right, x); bottom = Math.max(bottom, y);
            }
        }
        if (right < left || bottom < top) return image;
        return image.getSubimage(left, top, right - left + 1, bottom - top + 1);
    }

    // 모서리를 남기고 가운데를 늘려 같은 이미지를 여러 크기로 사용한다.
    public static void drawSkin(Graphics g, BufferedImage image, int width, int height) {
        int sourceEdge = Math.max(1, Math.min(image.getWidth(), image.getHeight()) / 5);
        int edge = Math.min(8, Math.min(width, height) / 3);
        int[] sx = {0, sourceEdge, image.getWidth() - sourceEdge, image.getWidth()};
        int[] sy = {0, sourceEdge, image.getHeight() - sourceEdge, image.getHeight()};
        int[] dx = {0, edge, width - edge, width};
        int[] dy = {0, edge, height - edge, height};
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                g.drawImage(image, dx[col], dy[row], dx[col + 1], dy[row + 1],
                        sx[col], sy[row], sx[col + 1], sy[row + 1], null);
            }
        }
    }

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
