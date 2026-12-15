import java.awt.AlphaComposite;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.image.BufferedImage;
import java.util.Vector;
import javax.swing.JComponent;
import javax.swing.Timer;

// 게임 진행 알림을 투명하게 겹쳐 그리고 표시 시간이 끝나면 숨긴다.
public class GameEventOverlay extends JComponent {
    private static final long serialVersionUID = 1L;

    enum Event {
        GAME_START("01_game_start.png", 1600, 540, 1),
        MY_TURN("02_my_turn.png", 1600, 540, 1),
        GUESS_SUCCESS("03_guess_success.png", 1300, 540, 1),
        GUESS_FAILURE("04_guess_failure.png", 1300, 540, 1),
        ELIMINATED("05_eliminated.png", 1600, 540, 2),
        TEN_SECONDS("06_ten_seconds.png", 1200, 540, 0),
        TIME_OUT("07_time_out.png", 1600, 540, 2),
        YOU_WIN("08_you_win.png", 2400, 650, 3),
        YOU_LOSE("09_you_lose.png", 2400, 650, 3),
        GAME_ABORT("10_game_aborted.png", 2000, 540, 3);

        final String file;
        final int duration;
        final int width;
        final int priority;
        private BufferedImage image;

        Event(String file, int duration, int width, int priority) {
            this.file = file;
            this.duration = duration;
            this.width = width;
            this.priority = priority;
        }

        BufferedImage image() {
            if (image == null) image = GuiAssets.load("events/" + file);
            return image;
        }
    }

    private final GameSounds sounds;
    private Event current;
    private long startedAt;
    private final Vector<Event> pending = new Vector<>();
    private final Timer animation = new Timer(16, new ActionListener() {
        public void actionPerformed(ActionEvent e) { updateAnimation(); }
    });

    public GameEventOverlay() { this(null); }

    GameEventOverlay(GameSounds sounds) {
        this.sounds = sounds;
        setOpaque(false);
        setFocusable(false);
        setVisible(false);
    }

    // 로고 위에서도 아래의 카드와 버튼이 마우스 입력을 받는다.
    @Override
    public boolean contains(int x, int y) { return false; }

    void showEvent(Event event) {
        if (current != null && current.priority == 3 && event.priority < 3) return;
        if (current != null && event.priority < 2
                && (current == Event.GAME_START || current.priority > event.priority)) {
            if (!pending.contains(event)) pending.add(event);
            return;
        }
        pending.clear();
        begin(event);
    }

    private void begin(Event event) {
        event.image();
        current = event;
        if (sounds != null) sounds.playEvent(event);
        startedAt = System.nanoTime();
        setVisible(true);
        animation.start();
        repaint();
    }

    boolean isResultVisible() { return current != null && current.priority == 3; }

    void clearTimeWarning() {
        pending.remove(Event.TEN_SECONDS);
        if (current == Event.TEN_SECONDS) {
            if (pending.isEmpty()) clearEvents();
            else begin(pending.remove(0));
        }
    }

    void clearEvents() {
        animation.stop();
        pending.clear();
        current = null;
        setVisible(false);
        repaint();
    }

    private void updateAnimation() {
        if (current == null) { clearEvents(); return; }
        if ((System.nanoTime() - startedAt) / 1_000_000 >= current.duration) {
            if (pending.isEmpty()) { clearEvents(); return; }
            begin(pending.remove(0));
        }
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (current == null) return;
        double elapsed = (System.nanoTime() - startedAt) / 1_000_000.0;
        double appear = Math.min(1.0, elapsed / 160.0);
        double disappear = Math.min(1.0, Math.max(0.0, (current.duration - elapsed) / 220.0));
        float opacity = (float)Math.max(0.0, Math.min(appear, disappear));
        double size = 0.98 + 0.02 * appear;
        double offset = (5 * (1 - appear) - 3 * (1 - disappear)) * getHeight() / 650.0;
        int width = (int)Math.round(getWidth() * current.width / 1300.0);
        int height = width / 3;
        Graphics2D image = (Graphics2D)g.create();
        image.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        image.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, opacity));
        image.translate(getWidth() * 0.38, getHeight() * 0.385 + offset);
        image.scale(size, size);
        image.drawImage(current.image(), -width / 2, -height / 2, width, height, null);
        image.dispose();
    }
}
