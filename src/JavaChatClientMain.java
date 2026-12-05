import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.Graphics;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;

public class JavaChatClientMain extends JFrame {
    private static final long serialVersionUID = 1L;
    private JTextField txtUserName;
    private JTextField txtPortNumber;
    private boolean connecting;
    private JLabel lblStatus;
    private final int gameHeight = GuiAssets.screenHeight();
    private final int loginHeight = gameHeight * 80 / 100;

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
        final int width = loginHeight;
        final int height = loginHeight;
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
        txtUserName.setBounds(width * 44 / 100, height * 630 / 1000,
                width * 24 / 100, height * 36 / 1000);
        contentPane.add(txtUserName);
        txtPortNumber = inputField();
        txtPortNumber.setText("30000");
        txtPortNumber.setBounds(width * 44 / 100, height * 682 / 1000,
                width * 24 / 100, height * 36 / 1000);
        contentPane.add(txtPortNumber);

        lblStatus = new JLabel("닉네임 입력 후 Enter를 누르세요.", SwingConstants.CENTER);
        lblStatus.setForeground(GuiAssets.IVORY);
        lblStatus.setFont(GuiAssets.font(Math.max(10, height / 65), false));
        lblStatus.setBounds(width * 31 / 100, height * 721 / 1000,
                width * 40 / 100, height * 24 / 1000);
        contentPane.add(lblStatus);
        Myaction action = new Myaction();
        txtUserName.addActionListener(action);
        txtPortNumber.addActionListener(action);
        pack();
        setLocationRelativeTo(null);
    }

    private JTextField inputField() {
        JTextField field = new JTextField();
        field.setOpaque(false);
        field.setForeground(GuiAssets.IVORY);
        field.setCaretColor(GuiAssets.GOLD);
        field.setFont(GuiAssets.font(Math.max(12, loginHeight / 42), false));
        field.setHorizontalAlignment(SwingConstants.CENTER);
        field.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, GuiAssets.GOLD));
        return field;
    }

    class Myaction implements ActionListener {
        public void actionPerformed(ActionEvent e) {
            if (connecting) return;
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
            connecting = true;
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
        connecting = false;
        lblStatus.setText(message);
    }

    public void returnToLogin() {
        connecting = false;
        lblStatus.setText("닉네임과 포트 확인 후 Enter를 누르세요.");
        setVisible(true);
    }
}
