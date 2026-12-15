import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.JButton;

class SoundButton extends JButton {
    private static final long serialVersionUID = 1L;
    private final GameSounds sounds;

    SoundButton(GameSounds sounds) {
        this.sounds = sounds;
        setOpaque(false);
        setBorderPainted(false);
        setContentAreaFilled(false);
        setFocusPainted(false);
        setRolloverEnabled(true);
        addActionListener(e -> {
            sounds.toggleMute();
            updateLabel();
            repaint();
        });
        updateLabel();
    }

    public void addNotify() {
        super.addNotify();
        updateLabel();
    }

    private void updateLabel() {
        String label = sounds.isMuted() ? "소리 켜기" : "음소거";
        setToolTipText(label);
        getAccessibleContext().setAccessibleName(label);
    }

    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D)graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(getWidth() / 64.0, getHeight() / 64.0);
        g.setColor(getModel().isPressed() ? Color.BLACK : GuiAssets.INK);
        g.fillRoundRect(1, 1, 62, 62, 10, 10);
        g.setColor(getModel().isRollover() || hasFocus() ? GuiAssets.GOLD : new Color(169, 118, 53));
        g.drawRoundRect(1, 1, 62, 62, 10, 10);
        g.setColor(GuiAssets.IVORY);
        g.fillPolygon(new int[]{12,20,31,31,20,12}, new int[]{25,25,16,48,39,39}, 6);
        g.setStroke(new BasicStroke(3.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        if (sounds.isMuted()) {
            g.drawLine(39, 26, 51, 38);
            g.drawLine(39, 38, 51, 26);
        } else {
            g.drawArc(20, 21, 22, 22, -47, 94);
            g.drawArc(11, 12, 40, 40, -47, 94);
        }
        g.dispose();
    }
}
