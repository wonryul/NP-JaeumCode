import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.Random;
import java.util.Vector;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.plaf.basic.BasicArrowButton;
import javax.swing.plaf.basic.BasicScrollBarUI;

public class LobbyPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private final JavaChatClientView client;
    private final double scale;
    private final JPanel roomRows;
    private final JScrollPane roomScroll;
    private final JLabel roomCount;
    private final JLabel statusLabel;
    private final JLabel profileStatus;
    private final JButton createButton;
    private final JButton refreshButton;
    private final JButton sendButton;
    private final JTextArea chatArea;
    private final JTextField chatInput;
    private final Vector<RoomRow> rows = new Vector<>();
    private final Myaction listener = new Myaction();
    private String roomSignature = "";
    final int avatarIndex = new Random().nextInt(GuiAssets.LOBBY_AVATARS.length);

    public LobbyPanel(JavaChatClientView client, int height) {
        this.client = client;
        scale = height / 887.0;
        setPreferredSize(new Dimension(height * 2, height));
        setLayout(null);
        setBackground(GuiAssets.INK);

        JButton close = new JButton();
        close.setContentAreaFilled(false);
        close.setBorderPainted(false);
        close.setFocusPainted(false);
        close.setActionCommand("CLOSE");
        close.setToolTipText("접속 종료");
        close.addActionListener(listener);
        put(close, 1690, 18, 50, 50);

        refreshButton = new ImageButton("", GuiAssets.LOBBY_REFRESH, GuiAssets.LOBBY_DISABLED, true);
        refreshButton.setActionCommand("REFRESH");
        refreshButton.setToolTipText("방 목록 새로고침");
        refreshButton.addActionListener(listener);
        put(refreshButton, 49, 130, 64, 64);
        createButton = goldButton("+ 방 만들기", "CREATE", 25);
        put(createButton, 140, 132, 230, 60);
        roomCount = label("전체 0개", 23, GuiAssets.INK, SwingConstants.RIGHT);
        put(roomCount, 1030, 141, 185, 40);
        statusLabel = label("", 14, new Color(121, 56, 20), SwingConstants.LEFT);
        put(statusLabel, 46, 195, 1160, 21);

        JPanel columns = new JPanel(null) {
            private static final long serialVersionUID = 1L;
            protected void paintComponent(Graphics g) {
                g.setColor(new Color(174, 121, 53, 35));
                g.fillRoundRect(0, 0, getWidth(), getHeight(), px(6), px(6));
                g.setColor(new Color(145, 99, 44, 70));
                g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, px(6), px(6));
            }
        };
        columns.setOpaque(false);
        put(columns, 44, 219, 1168, 49);
        addColumn(columns, "방 제목", 30, 340, SwingConstants.LEFT);
        addColumn(columns, "방 번호", 393, 180, SwingConstants.CENTER);
        addColumn(columns, "상태", 590, 180, SwingConstants.CENTER);
        addColumn(columns, "인원", 787, 180, SwingConstants.CENTER);

        roomRows = new JPanel();
        roomRows.setOpaque(false);
        roomRows.setLayout(new BoxLayout(roomRows, BoxLayout.Y_AXIS));
        roomScroll = new JScrollPane(roomRows, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        styleScroll(roomScroll);
        roomScroll.getVerticalScrollBar().setUnitIncrement(px(40));
        put(roomScroll, 44, 288, 1200, 543);

        JLabel avatar = new JLabel(GuiAssets.icon(GuiAssets.LOBBY_AVATARS[avatarIndex], px(100), px(100)));
        put(avatar, 1300, 141, 100, 100);
        JLabel name = label(client.UserName, 33, GuiAssets.INK, SwingConstants.LEFT);
        name.setToolTipText(client.UserName);
        put(name, 1420, 145, 310, 44);
        profileStatus = label("서버 접속 중", 23, GuiAssets.INK, SwingConstants.LEFT);
        put(profileStatus, 1420, 202, 310, 32);

        ImagePanel chatFrame = new ImagePanel(GuiAssets.LOBBY_ROW);
        put(chatFrame, 1286, 317, 462, 525);
        JLabel chatTitle = label("로비 채팅", 25, GuiAssets.IVORY, SwingConstants.LEFT);
        chatTitle.setBounds(px(20), px(12), px(400), px(40));
        chatFrame.add(chatTitle);
        JPanel separator = new JPanel();
        separator.setBackground(new Color(134, 95, 48));
        separator.setBounds(px(7), px(55), px(448), 1);
        chatFrame.add(separator);
        chatArea = new JTextArea();
        chatArea.setEditable(false);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        chatArea.setOpaque(false);
        chatArea.setForeground(GuiAssets.IVORY);
        chatArea.setFont(GuiAssets.font(px(20), false));
        chatArea.setBorder(BorderFactory.createEmptyBorder(px(6), px(3), px(6), px(5)));
        JScrollPane chatScroll = new JScrollPane(chatArea, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        styleScroll(chatScroll);
        chatScroll.setBounds(px(20), px(67), px(432), px(367));
        chatFrame.add(chatScroll);

        ImagePanel inputFrame = new ImagePanel(GuiAssets.LOBBY_INPUT);
        inputFrame.setBounds(px(12), px(458), px(346), px(50));
        chatFrame.add(inputFrame);
        chatInput = new JTextField() {
            private static final long serialVersionUID = 1L;
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                if (getText().isEmpty() && !isFocusOwner()) {
                    g.setColor(new Color(120, 97, 68));
                    g.setFont(getFont());
                    int baseline = (getHeight() - g.getFontMetrics().getHeight()) / 2
                            + g.getFontMetrics().getAscent();
                    g.drawString("메시지 입력…", 0, baseline);
                }
            }
        };
        chatInput.setOpaque(false);
        chatInput.setBorder(BorderFactory.createEmptyBorder());
        chatInput.setForeground(GuiAssets.INK);
        chatInput.setCaretColor(GuiAssets.INK);
        chatInput.setFont(GuiAssets.font(px(20), false));
        chatInput.setToolTipText("메시지 입력 후 Enter로 보냅니다.");
        chatInput.setActionCommand("CHAT");
        chatInput.addActionListener(listener);
        chatInput.setBounds(px(14), px(6), px(316), px(37));
        inputFrame.add(chatInput);
        sendButton = goldButton("전송", "CHAT", 20);
        sendButton.setBounds(px(370), px(458), px(80), px(50));
        chatFrame.add(sendButton);
        setRooms(new Vector<JavaChatClientView.RoomChoice>());
        refreshControls();
    }

    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        g.drawImage(GuiAssets.LOBBY_BACKGROUND, 0, 0, getWidth(), getHeight(), null);
    }

    private int px(double value) { return Math.max(1, (int)Math.round(value * scale)); }

    private void put(Component component, int x, int y, int width, int height) {
        component.setBounds(px(x), px(y), px(width), px(height));
        add(component);
    }

    private JLabel label(String text, int size, Color color, int alignment) {
        JLabel label = new JLabel(text, alignment);
        label.setFont(GuiAssets.font(px(size), true));
        label.setForeground(color);
        return label;
    }

    private JButton goldButton(String text, String command, int size) {
        JButton button = new ImageButton(text, GuiAssets.LOBBY_GOLD, GuiAssets.LOBBY_DISABLED);
        button.setActionCommand(command);
        button.setFont(GuiAssets.font(px(size), true));
        button.addActionListener(listener);
        return button;
    }

    private void addColumn(JPanel parent, String text, int x, int width, int alignment) {
        JLabel label = label(text, 21, GuiAssets.INK, alignment);
        label.setBounds(px(x), 0, px(width), px(49));
        parent.add(label);
    }

    private void styleScroll(JScrollPane scroll) {
        scroll.setOpaque(false);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setOpaque(false);
        final Color track = new Color(224, 195, 148);
        final Color thumb = new Color(167, 132, 85);
        JScrollBar bar = scroll.getVerticalScrollBar();
        bar.setPreferredSize(new Dimension(px(17), px(30)));
        bar.setUI(new BasicScrollBarUI() {
            protected void configureScrollBarColors() { trackColor = track; thumbColor = thumb; }
            protected JButton createDecreaseButton(int orientation) {
                return new BasicArrowButton(orientation, track, track.darker(), GuiAssets.INK, track);
            }
            protected JButton createIncreaseButton(int orientation) {
                return new BasicArrowButton(orientation, track, track.darker(), GuiAssets.INK, track);
            }
        });
    }

    public void setStatus(String message) {
        statusLabel.setText(message);
        statusLabel.setToolTipText(message);
    }

    public void appendLog(String message) {
        chatArea.append(message + "\n");
        chatArea.setCaretPosition(chatArea.getDocument().getLength());
    }

    public void setRooms(Vector<JavaChatClientView.RoomChoice> rooms) {
        String signature = "";
        for (JavaChatClientView.RoomChoice room : rooms) {
            signature += room.id + ":" + room.name + ":" + room.count + ":" + room.capacity + ":" + room.state + "\n";
        }
        roomCount.setText("전체 " + rooms.size() + "개");
        if (roomSignature.equals(signature) && roomRows.getComponentCount() > 0) return;
        roomSignature = signature;
        int scrollPosition = roomScroll.getVerticalScrollBar().getValue();
        roomRows.removeAll();
        rows.clear();
        if (rooms.isEmpty()) {
            JLabel empty = label("생성된 방이 없습니다. 방을 만들어 주세요.", 23, GuiAssets.INK, SwingConstants.CENTER);
            empty.setAlignmentX(Component.CENTER_ALIGNMENT);
            empty.setPreferredSize(new Dimension(px(1140), px(180)));
            empty.setMaximumSize(new Dimension(Integer.MAX_VALUE, px(180)));
            roomRows.add(empty);
        } else {
            for (JavaChatClientView.RoomChoice room : rooms) {
                RoomRow row = new RoomRow(room);
                rows.add(row);
                roomRows.add(row);
                roomRows.add(Box.createVerticalStrut(px(14)));
            }
        }
        roomRows.revalidate();
        roomRows.repaint();
        roomScroll.validate();
        roomScroll.getVerticalScrollBar().setValue(scrollPosition);
        refreshControls();
    }

    public void refreshControls() {
        boolean available = client.connected && client.roomId.isEmpty();
        createButton.setEnabled(available && !client.actionPending);
        refreshButton.setEnabled(available);
        chatInput.setEnabled(available);
        sendButton.setEnabled(available);
        profileStatus.setText("서버 접속 중");
        if (client.connected) profileStatus.setText("로비 대기 중");
        for (RoomRow row : rows) row.updateButton();
    }

    public void connectionLost() {
        refreshControls();
        profileStatus.setText("접속 종료");
        setStatus("서버 연결이 종료되었습니다. 창을 닫고 다시 접속해 주세요.");
    }

    class RoomRow extends ImagePanel {
        private static final long serialVersionUID = 1L;
        final JavaChatClientView.RoomChoice room;
        private final JLabel title;
        private final JLabel number;
        private final JLabel state;
        private final JLabel count;
        final JButton enterButton;

        RoomRow(JavaChatClientView.RoomChoice room) {
            super(GuiAssets.LOBBY_ROW);
            this.room = room;
            setAlignmentX(Component.LEFT_ALIGNMENT);
            setPreferredSize(new Dimension(px(1168), px(82)));
            setMinimumSize(new Dimension(0, px(82)));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, px(82)));
            title = label(room.name, 29, GuiAssets.IVORY, SwingConstants.LEFT);
            title.setToolTipText(room.name);
            number = label(room.id, 20, GuiAssets.IVORY, SwingConstants.CENTER);
            String text = "대기 중";
            if (room.state.equals("PLAYING")) text = "게임 중";
            if (room.state.equals("FINISHED")) text = "게임 종료";
            state = label(text, 20, GuiAssets.IVORY, SwingConstants.CENTER);
            count = label(room.count + "/" + room.capacity + "명", 20, GuiAssets.IVORY, SwingConstants.CENTER);
            number.setFont(GuiAssets.font(px(20), false));
            state.setFont(GuiAssets.font(px(20), false));
            count.setFont(GuiAssets.font(px(20), false));
            enterButton = goldButton("입장하기", "ENTER " + room.id, 22);
            add(title); add(number); add(state); add(count); add(enterButton);
            updateButton();
        }

        void updateButton() {
            enterButton.setEnabled(client.connected && client.roomId.isEmpty() && !client.actionPending
                    && room.state.equals("WAITING") && room.count < room.capacity);
        }

        public void doLayout() {
            int width = getWidth();
            int height = getHeight();
            title.setBounds(width * 3 / 100, 0, width * 30 / 100, height);
            number.setBounds(width * 34 / 100, 0, width * 16 / 100, height);
            state.setBounds(width * 51 / 100, 0, width * 16 / 100, height);
            count.setBounds(width * 68 / 100, 0, width * 14 / 100, height);
            enterButton.setBounds(width * 85 / 100, px(17), width * 13 / 100, height - px(34));
        }

        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            g.setColor(new Color(222, 181, 115, 150));
            for (int percent : new int[] {34, 51, 68, 82}) {
                int x = getWidth() * percent / 100;
                g.drawLine(x, px(23), x, getHeight() - px(23));
            }
        }
    }

    class Myaction implements ActionListener {
        public void actionPerformed(ActionEvent e) {
            String command = e.getActionCommand();
            if (command.equals("CLOSE")) { client.requestClose(); return; }
            if (!client.connected || !client.roomId.isEmpty()) return;
            if (command.equals("REFRESH")) {
                setStatus("");
                client.requestRoomList();
            } else if (command.equals("CREATE")) {
                String name = JOptionPane.showInputDialog(LobbyPanel.this, "방 이름을 입력해 주세요.",
                        "방 만들기", JOptionPane.PLAIN_MESSAGE);
                if (name == null) return;
                name = name.trim();
                if (name.isEmpty() || name.length() > 20 || name.matches(".*\\s.*")) {
                    setStatus("방 이름은 공백 없이 1~20자로 입력해 주세요."); return;
                }
                client.actionPending = true;
                setStatus("방을 만드는 중입니다…");
                client.sendCommand("/ROOM_CREATE " + name);
                refreshControls();
            } else if (command.startsWith("ENTER ")) {
                client.actionPending = true;
                setStatus("방에 입장하는 중입니다…");
                client.sendCommand("/ROOM_ENTER " + command.substring(6));
                refreshControls();
            } else if (command.equals("CHAT")) {
                String text = chatInput.getText().trim();
                if (text.isEmpty()) return;
                if (text.length() > 500) { setStatus("채팅은 500자 이내로 입력해 주세요."); return; }
                if (text.startsWith("/")) { setStatus("로비 채팅에는 대화 내용을 입력해 주세요."); return; }
                client.sendCommand(text);
                chatInput.setText("");
                chatInput.requestFocusInWindow();
            }
        }
    }
}
