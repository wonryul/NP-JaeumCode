import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.Graphics;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;

public class JavaChatClientMain extends JFrame {
    private static final long serialVersionUID = 1L;
    private JTextField txtUserName;
    private JTextField txtPortNumber;
    private JButton btnConnect;
    private JLabel lblStatus;
    private final int gameHeight = GuiAssets.screenHeight();

    public static void main(String[] args) {
        EventQueue.invokeLater(new Runnable() {
            public void run() {
                JavaChatClientMain frame = new JavaChatClientMain();
                frame.setVisible(true);
            }
        });
    }

    public JavaChatClientMain() {
        setTitle("자음코드 · 서버 접속");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setResizable(false);
        final int width = gameHeight * 2 / 3;
        final int height = gameHeight;
        JPanel contentPane = new JPanel() {
            private static final long serialVersionUID = 1L;
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                g.drawImage(GuiAssets.LOGIN, 0, 0, getWidth(), getHeight(), null);
            }
        };
        contentPane.setLayout(null);
        contentPane.setPreferredSize(new Dimension(width, height));
        setContentPane(contentPane);

        // 사진 속 닉네임/포트 라벨 오른쪽에 실제 입력창을 겹친다.
        txtUserName = inputField();
        txtUserName.setBounds(width * 45 / 100, height * 728 / 1000,
                width * 31 / 100, height * 30 / 1000);
        contentPane.add(txtUserName);
        txtPortNumber = inputField();
        txtPortNumber.setText("30000");
        txtPortNumber.setBounds(width * 45 / 100, height * 778 / 1000,
                width * 31 / 100, height * 30 / 1000);
        contentPane.add(txtPortNumber);

        btnConnect = new JButton(GuiAssets.icon(GuiAssets.CONNECT,
                width * 44 / 100, height * 42 / 1000));
        btnConnect.setBounds(width * 28 / 100, height * 841 / 1000,
                width * 44 / 100, height * 42 / 1000);
        btnConnect.setBorderPainted(false);
        btnConnect.setContentAreaFilled(false);
        btnConnect.setFocusPainted(false);
        btnConnect.setToolTipText("닉네임과 포트를 입력한 뒤 접속합니다.");
        contentPane.add(btnConnect);

        lblStatus = new JLabel("닉네임을 입력해 주세요.", SwingConstants.CENTER);
        lblStatus.setForeground(GuiAssets.IVORY);
        lblStatus.setFont(GuiAssets.font(Math.max(10, height / 65), false));
        lblStatus.setBounds(width * 21 / 100, height * 888 / 1000,
                width * 58 / 100, height * 22 / 1000);
        contentPane.add(lblStatus);
        Myaction action = new Myaction();
        btnConnect.addActionListener(action);
        txtUserName.addActionListener(action);
        txtPortNumber.addActionListener(action);
        getRootPane().setDefaultButton(btnConnect);
        pack();
        setLocationRelativeTo(null);
    }

    private JTextField inputField() {
        JTextField field = new JTextField();
        field.setOpaque(false);
        field.setForeground(GuiAssets.IVORY);
        field.setCaretColor(GuiAssets.GOLD);
        field.setFont(GuiAssets.font(Math.max(14, gameHeight / 42), false));
        field.setHorizontalAlignment(SwingConstants.CENTER);
        field.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, GuiAssets.GOLD));
        return field;
    }

    class Myaction implements ActionListener {
        public void actionPerformed(ActionEvent e) {
            if (!btnConnect.isEnabled()) return;
            String name = txtUserName.getText().trim();
            if (name.isEmpty() || name.length() > 12 || name.matches(".*\\s.*")
                    || name.contains("[") || name.contains("]") || name.contains("/")) {
                lblStatus.setText("닉네임은 공백 없이 1~12자로 입력해 주세요.");
                return;
            }
            String port = txtPortNumber.getText().trim();
            try {
                int value = Integer.parseInt(port);
                if (value < 1 || value > 65535) throw new NumberFormatException();
            } catch (NumberFormatException ex) {
                lblStatus.setText("포트는 1~65535 사이의 숫자입니다.");
                return;
            }
            btnConnect.setEnabled(false);
            lblStatus.setText("서버에 접속하는 중입니다…");
            String address = System.getProperty("jaeum.server", "127.0.0.1");
            new JavaChatClientView(name, address, port, JavaChatClientMain.this, gameHeight);
        }
    }

    public void connected(JavaChatClientView view) {
        setVisible(false);
        view.setLocationRelativeTo(null);
        view.setVisible(true);
    }

    public void connectionFailed(String message) {
        btnConnect.setEnabled(true);
        lblStatus.setText(message);
    }

    public void returnToLogin() {
        btnConnect.setEnabled(true);
        lblStatus.setText("닉네임과 포트를 확인한 뒤 접속해 주세요.");
        setVisible(true);
    }
}
