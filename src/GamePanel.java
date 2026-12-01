import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.image.BufferedImage;
import java.util.Vector;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.Timer;


// 서버에서 받은 정보를 보여 주며 카드 정렬이나 승패를 다시 판정하지 않는다.
public class GamePanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private final JavaChatClientView client;
    private final double scale;
    private final JLabel[] names = new JLabel[4];
    private final JLabel[] playerStates = new JLabel[4];
    private final JLabel[] extraLabels = new JLabel[4];
    private final JPanel[] cardRows = new JPanel[4];
    private final JPanel[] extras = new JPanel[4];
    private static final int CARDS_PER_ROW = 8;
    private static final int CARD_AREA_WIDTH = 677;
    private static final int CARD_AREA_HEIGHT = 184;
    private final JButton[] actions = new JButton[4];
    private final JButton[] consonantButtons = new JButton[15];
    private final JLabel roomLabel;
    private final JLabel countLabel;
    private final JLabel deckLabel;
    private final JLabel turnLabel;
    private final JLabel timeLabel;
    private final JLabel statusLabel;
    private final JLabel selectionLabel;
    private final JTextArea chatArea;
    private final JTextField chatInput;
    private final Timer timer;
    private final Myaction listener = new Myaction();
    private final String[] consonants = {"ㄱ", "ㄴ", "ㄷ", "ㄹ", "ㅁ", "ㅂ", "ㅅ", "ㅇ", "ㅈ", "ㅊ", "ㅋ", "ㅌ", "ㅍ", "ㅎ", "JOKER"};

    public GamePanel(JavaChatClientView client, int height) {
        this.client = client;
        scale = height / 887.0;
        setPreferredSize(new Dimension(height * 2, height));
        setLayout(null);
        setBackground(GuiAssets.INK);

        roomLabel = label("접속 대기", 1348, 18, 145, 42, 19, GuiAssets.IVORY);
        countLabel = label("0 / 2", 1563, 18, 107, 42, 20, GuiAssets.IVORY);
        deckLabel = label("—", 1635, 142, 107, 38, 24, GuiAssets.GOLD);
        turnLabel = label("대기 중", 1610, 211, 127, 36, 20, GuiAssets.GOLD);
        timeLabel = label("—", 1630, 269, 105, 37, 25, GuiAssets.IVORY);
        JButton close = clearButton("", "CLOSE", 1707, 16, 44, 43);
        close.setToolTipText("접속 종료");

        for (int i = 0; i < 4; i++) {
            int x = 0;
            int y = 0;
            if (i % 2 == 1) x = 691;
            if (i >= 2) y = 269;
            int nameX = 54;
            int nameY = 118;
            if (i % 2 == 1) nameX = 737;
            if (i >= 2) nameY = 392;
            if (i == 3) nameX = 743;
            names[i] = label("대기중…", nameX, nameY, 139, 34, 18, GuiAssets.IVORY);
            playerStates[i] = label("", 275 + x, 140 + y, 240, 31, 17, GuiAssets.INK);
            extraLabels[i] = label("", 528 + x, 107 + y, 160, 20, 12, GuiAssets.INK);
            extras[i] = new JPanel(null);
            extras[i].setOpaque(false);
            put(extras[i], 528 + x, 129 + y, 160, 95);
            cardRows[i] = new JPanel(null);
            cardRows[i].setOpaque(false);
            int cardX = 30;
            if (i % 2 == 1) cardX = 735;
            put(cardRows[i], cardX, 169 + y, CARD_AREA_WIDTH, CARD_AREA_HEIGHT);
        }

        chatArea = new JTextArea();
        chatArea.setEditable(false);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        chatArea.setOpaque(false);
        chatArea.setForeground(GuiAssets.IVORY);
        chatArea.setFont(GuiAssets.font(px(16), false));
        JScrollPane chatScroll = new JScrollPane(chatArea);
        chatScroll.setOpaque(false);
        chatScroll.getViewport().setOpaque(false);
        chatScroll.setBorder(BorderFactory.createEmptyBorder());
        put(chatScroll, 1466, 392, 275, 145);
        chatInput = new JTextField();
        chatInput.setOpaque(false);
        chatInput.setBorder(BorderFactory.createEmptyBorder());
        chatInput.setForeground(GuiAssets.IVORY);
        chatInput.setCaretColor(GuiAssets.GOLD);
        chatInput.setFont(GuiAssets.font(px(17), false));
        chatInput.setActionCommand("CHAT");
        chatInput.addActionListener(listener);
        put(chatInput, 1470, 563, 230, 36);
        JButton send = clearButton("", "CHAT", 1705, 558, 40, 44);
        send.setToolTipText("채팅 보내기");

        statusLabel = label("서버에 접속하는 중입니다…", 36, 658, 1700, 30, 19, GuiAssets.INK);
        statusLabel.setHorizontalAlignment(SwingConstants.LEFT);
        selectionLabel = label("상대 카드 선택 → 자음 선택", 35, 706, 270, 32, 17, GuiAssets.INK);
        for (int i = 0; i < consonants.length; i++) {
            String text = consonants[i];
            if (text.equals("JOKER")) text = "조커";
            JButton key = new JButton(text);
            key.setActionCommand("LETTER " + consonants[i]);
            key.setFont(GuiAssets.font(px(22), true));
            key.setForeground(GuiAssets.INK);
            key.setBackground(new Color(242, 214, 160));
            key.setFocusPainted(false);
            key.setMargin(new java.awt.Insets(0, 0, 0, 0));
            key.addActionListener(listener);
            put(key, 330 + i * 76, 699, 66, 43);
            consonantButtons[i] = key;
        }
        int[] actionX = {173, 510, 846, 1172};
        int[] actionW = {296, 296, 286, 284};
        for (int i = 0; i < actions.length; i++) {
            actions[i] = clearButton("", "ACTION " + i, actionX[i], 786, actionW[i], 63);
        }
        timer = new Timer(200, new ActionListener() {
            public void actionPerformed(ActionEvent e) { updateTime(); }
        });
        timer.start();
        refresh();
    }

    private int px(double value) { return Math.max(1, (int) Math.round(value * scale)); }

    private void put(java.awt.Component component, int x, int y, int w, int h) {
        component.setBounds(px(x), px(y), px(w), px(h));
        add(component);
    }

    private JLabel label(String text, int x, int y, int w, int h, int size, Color color) {
        JLabel label = new JLabel(text, SwingConstants.CENTER);
        label.setFont(GuiAssets.font(px(size), true));
        label.setForeground(color);
        put(label, x, y, w, h);
        return label;
    }

    private JButton clearButton(String text, String command, int x, int y, int w, int h) {
        JButton button = new JButton(text);
        button.setActionCommand(command);
        button.setFont(GuiAssets.font(px(24), true));
        button.setForeground(GuiAssets.IVORY);
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.addActionListener(listener);
        put(button, x, y, w, h);
        return button;
    }

    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        g.drawImage(GuiAssets.BOARD, 0, 0, getWidth(), getHeight(), null);
        // 고정 이미지 위에서 현재 차례에 해당하는 칸만 강조한다.
        String highlightId = client.turnPlayerId;
        if (!client.winnerId.isEmpty()) highlightId = client.winnerId;
        int seat = seatFor(highlightId);
        if (seat >= 0 && !highlightId.isEmpty()) {
            int x = 25;
            int y = 103;
            if (seat % 2 == 1) x += 710;
            if (seat >= 2) y += 269;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(255, 208, 66, 150));
            g2.setStroke(new BasicStroke(px(3)));
            g2.drawRoundRect(px(x), px(y), px(674), px(251), px(12), px(12));
            g2.dispose();
        }
    }

    // 서버 P1/P2를 왼쪽 위/오른쪽 아래에 배치한다. 빈 두 칸은 그대로 둔다.
    private int seatFor(String id) {
        if (id.equals("P1")) return 0;
        if (id.equals("P2")) return 3;
        if (id.equals("P3")) return 1;
        if (id.equals("P4")) return 2;
        return -1;
    }

    private String idForSeat(int seat) {
        if (seat == 0) return "P1";
        if (seat == 3) return "P2";
        if (seat == 1) return "P3";
        return "P4";
    }

    public void setStatus(String message) {
        statusLabel.setText(message);
        statusLabel.setToolTipText(message);
    }

    public void appendLog(String message) {
        chatArea.append(message + "\n");
        chatArea.setCaretPosition(chatArea.getDocument().getLength());
    }

    public void stopTimer() { timer.stop(); }

    private void updateTime() {
        if (client.displayDeadline == 0) { timeLabel.setText("—"); return; }
        long nanos = Math.max(0, client.displayDeadline - System.nanoTime());
        long seconds = (nanos + 999_999_999L) / 1_000_000_000L;
        timeLabel.setText(seconds + "초");
        timeLabel.setForeground(GuiAssets.IVORY);
        if (seconds <= 10) timeLabel.setForeground(new Color(255, 148, 106));
        // 표시만 줄인다. 시간 종료와 다음 차례 결정은 서버 응답을 기다린다.
    }

    public void refresh() {
        roomLabel.setText("방 선택");
        if (!client.roomId.isEmpty()) roomLabel.setText(client.roomId);
        roomLabel.setToolTipText(client.roomName);
        countLabel.setText(client.members.size() + " / " + client.capacity);
        deckLabel.setText("—");
        if (client.deckCount >= 0) deckLabel.setText(client.deckCount + "장");
        turnLabel.setText("대기 중");
        if (client.turnPhase.equals("PLACING_JOKERS")) turnLabel.setText("초기 배치");
        else if (client.roomState.equals("FINISHED")) turnLabel.setText("게임 종료");
        else if (!client.turnPlayerId.isEmpty()) turnLabel.setText(client.playerName(client.turnPlayerId));
        updateTime();

        if (client.turnPhase.equals("PLACING_JOKERS") && client.selectedPlacement.isEmpty()) {
            for (JavaChatClientView.ScreenCard card : client.cards) {
                if (card.owner.equals(client.ownPlayerId) && card.place.equals("UNPLACED")) {
                    client.selectedPlacement = card.id;
                    break;
                }
            }
        }
        for (int i = 0; i < 4; i++) refreshSeat(i);
        refreshActions();
        repaint();
    }

    private void refreshSeat(int seat) {
        String id = idForSeat(seat);
        String name = "";
        boolean ready = false;
        for (JavaChatClientView.RoomMember member : client.members) {
            if (("P" + member.number).equals(id)) { name = member.name; ready = member.ready; }
        }
        for (JavaChatClientView.ScreenPlayer player : client.players) {
            if (player.id.equals(id)) name = player.name;
        }
        names[seat].setText("대기중…");
        names[seat].setForeground(GuiAssets.IVORY);
        playerStates[seat].setText("");
        if (!name.isEmpty()) {
            String shown = name;
            if (name.equals(client.UserName)) { shown += " (나)"; names[seat].setForeground(GuiAssets.GOLD); }
            names[seat].setText(shown);
            names[seat].setToolTipText(shown);
            String state = "준비 전";
            if (ready) state = "준비 완료";
            if (client.roomState.equals("PLAYING")) state = id;
            if (client.turnPhase.equals("PLACING_JOKERS")) state = "초기 배치 중";
            if (client.roomState.equals("FINISHED")) state = "게임 종료";
            for (JavaChatClientView.ScreenPlayer player : client.players) {
                if (player.id.equals(id) && player.eliminated) state = "카드 모두 공개";
            }
            if (id.equals(client.winnerId)) state = "승리!";
            playerStates[seat].setText(state);
        }

        JPanel row = cardRows[seat]; row.removeAll();
        extras[seat].removeAll(); extraLabels[seat].setText("");
        Vector<JavaChatClientView.ScreenCard> hand = handFor(id);
        boolean own = id.equals(client.ownPlayerId);
        boolean placement = own && !client.selectedPlacement.isEmpty()
                && (client.turnPhase.equals("PLACING_JOKERS") || client.turnPhase.equals("DRAW_DONE"));
        int count = hand.size();
        boolean placeholders = count == 0 && !name.isEmpty() && client.turnPhase.equals("PLACING_JOKERS") && !own;
        if (placeholders) count = client.initialCardCount;
        
        int rowCount = Math.max(1, (count + CARDS_PER_ROW - 1) / CARDS_PER_ROW);
        int cardWidth = 60;
        int cardHeight = 94;
        int gap = 20;
        int rowGap = 8;
        int top = 66; // 8장까지는 원래의 아래쪽 한 줄 위치를 유지한다.
        if (rowCount > 1) {
            cardHeight = Math.min(84, (CARD_AREA_HEIGHT - (rowCount - 1) * rowGap) / rowCount);
            cardWidth = cardHeight * 2 / 3;
            top = (CARD_AREA_HEIGHT - rowCount * cardHeight - (rowCount - 1) * rowGap) / 2;
        }
        for (int line = 0; line < rowCount; line++) {
            int first = line * CARDS_PER_ROW;
            int columns = Math.min(CARDS_PER_ROW, count - first);
            int lineWidth = columns * cardWidth + (columns + 1) * gap;
            int left = (CARD_AREA_WIDTH - lineWidth) / 2;
            int y = top + line * (cardHeight + rowGap);
            for (int column = 0; column < columns; column++) {
                int index = first + column;
                int x = left + gap + column * (cardWidth + gap);
                if (placement && slotAllowed(index) && (line == 0 || column > 0)) {
                    addSlot(row, index, x - gap / 2, y + cardHeight / 2);
                }
                JavaChatClientView.ScreenCard card = null;
                if (!placeholders) card = hand.get(index);
                CardButton button = new CardButton(card);
                button.setBounds(px(x), px(y), px(cardWidth), px(cardHeight));
                row.add(button);
            }
            // 줄 끝과 다음 줄 시작이 같은 슬롯이므로 줄 끝에 한 번만 표시한다.
            int endSlot = first + columns;
            if (placement && slotAllowed(endSlot)) {
                int x = left + gap + columns * (cardWidth + gap) - gap / 2;
                addSlot(row, endSlot, x, y + cardHeight / 2);
            }
        }
        if (count == 0 && !name.isEmpty() && client.roomState.equals("WAITING")) {
            JLabel waiting = new JLabel("두 명 모두 준비하면 시작합니다.", SwingConstants.CENTER);
            waiting.setForeground(new Color(112, 74, 36));
            waiting.setFont(GuiAssets.font(px(18), false));
            waiting.setBounds(0, px(85), px(CARD_AREA_WIDTH), px(40));
            row.add(waiting);
        }
        int extraIndex = 0;
        int columnX = 0;
        int columnY = 0;
        if (seat % 2 == 1) columnX = 691;
        if (seat >= 2) columnY = 269;
        // 두 줄일 때만 뽑은 카드를 위쪽에 작게 두어 첫 줄과 겹치지 않게 한다.
        extraLabels[seat].setBounds(px(528 + columnX), px(107 + columnY), px(160), px(20));
        extras[seat].setBounds(px(528 + columnX), px(129 + columnY), px(160), px(95));
        if (rowCount > 1) {
            extraLabels[seat].setBounds(px(438 + columnX), px(105 + columnY), px(88), px(20));
            extras[seat].setBounds(px(530 + columnX), px(103 + columnY), px(150), px(64));
        }
        for (JavaChatClientView.ScreenCard card : client.cards) {
            if (!card.owner.equals(id) || card.place.equals("HAND")) continue;
            if (!card.place.equals("DRAWN") && !card.place.equals("UNPLACED")) continue;
            CardButton button = new CardButton(card);
            button.setBounds(px(20 + extraIndex * 64), 0, px(54), px(84));
            if (rowCount > 1) button.setBounds(px(8 + extraIndex * 54), 0, px(42), px(64));
            extras[seat].add(button);
            extraIndex++;
            extraLabels[seat].setText("뽑은 카드");
            if (card.place.equals("UNPLACED")) extraLabels[seat].setText("배치할 조커");
        }
        row.revalidate(); row.repaint();
        extras[seat].revalidate(); extras[seat].repaint();
    }

    private void addSlot(JPanel row, int slot, int centerX, int centerY) {
        JButton button = new JButton("+");
        button.setMargin(new java.awt.Insets(0, 0, 0, 0));
        button.setFont(GuiAssets.font(px(18), true));
        button.setBackground(new Color(250, 228, 177));
        button.setForeground(GuiAssets.INK);
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createLineBorder(new Color(155, 111, 45), 1));
        if (slot == client.selectedSlot) button.setBackground(GuiAssets.GOLD);
        button.setActionCommand("SLOT " + slot);
        button.setToolTipText("이 위치에 배치");
        button.addActionListener(listener);
        button.setBounds(px(centerX - 9), px(centerY - 14), px(18), px(28));
        row.add(button);
    }

    private Vector<JavaChatClientView.ScreenCard> handFor(String id) {
        Vector<JavaChatClientView.ScreenCard> hand = new Vector<>();
        for (JavaChatClientView.ScreenCard card : client.cards) {
            if (!card.owner.equals(id) || !card.place.equals("HAND")) continue;
            int index = 0;
            while (index < hand.size() && hand.get(index).slot <= card.slot) index++;
            hand.add(index, card);
        }
        return hand;
    }

    private boolean slotAllowed(int slot) {
        if (client.turnPhase.equals("PLACING_JOKERS")) return true;
        return client.isMyTurn() && client.validSlots.contains(slot);
    }

    private boolean canGuess() {
        return client.connected && client.roomState.equals("PLAYING") && client.isMyTurn()
                && (client.turnPhase.equals("DRAW_DONE") || client.turnPhase.equals("GUESS_NO_DRAW"));
    }

    private void refreshActions() {
        boolean online = client.connected;
        boolean lobby = client.roomId.isEmpty();
        boolean playing = !client.ownPlayerId.isEmpty() && !client.roomState.equals("WAITING");
        for (JButton action : actions) { action.setEnabled(false); action.setForeground(GuiAssets.IVORY); }
        if (!playing) {
            actions[0].setText("방 만들기"); actions[1].setText("방 참가");
            actions[2].setText("준비하기"); actions[3].setText("방 나가기");
            if (client.ownReady()) actions[2].setText("준비 취소");
            actions[0].setEnabled(online && lobby);
            actions[1].setEnabled(online && lobby && !client.roomListRequested);
            actions[2].setEnabled(online && !lobby && client.roomState.equals("WAITING") && !client.actionPending);
        } else {
            actions[0].setText("카드 뽑기"); actions[1].setText("추리 실행");
            actions[2].setText("턴 종료"); actions[3].setText("방 나가기");
            actions[0].setEnabled(online && client.isMyTurn() && client.turnPhase.equals("WAIT_DRAW") && !client.actionPending);
            actions[1].setEnabled(canGuess() && !client.selectedTarget.isEmpty()
                    && !client.selectedConsonant.isEmpty() && !client.actionPending);
            if (client.isMyTurn() && client.turnPhase.equals("CHOOSE_PENALTY")) {
                actions[1].setText("선택 카드 공개");
                actions[1].setEnabled(online && !client.selectedTarget.isEmpty() && !client.actionPending);
            }
            actions[2].setEnabled(canGuess() && client.guessedCorrectly && !client.actionPending);
        }
        actions[3].setEnabled(online && !lobby);
        for (JButton action : actions) if (action.isEnabled()) action.setForeground(GuiAssets.GOLD);
        for (int i = 0; i < consonantButtons.length; i++) {
            consonantButtons[i].setEnabled(canGuess() && !client.actionPending);
            consonantButtons[i].setBorder(BorderFactory.createLineBorder(new Color(120, 85, 44), 1));
            if (consonants[i].equals(client.selectedConsonant)) {
                consonantButtons[i].setBorder(BorderFactory.createLineBorder(new Color(175, 104, 18), px(3)));
            }
        }
        selectionLabel.setText("상대 카드 → 자음 선택");
        if (!client.selectedTarget.isEmpty()) {
            String letter = client.selectedConsonant;
            if (letter.equals("JOKER")) letter = "조커";
            selectionLabel.setText("카드 선택됨 · " + letter);
        }
        chatInput.setEnabled(online);
    }

    public void chooseRoom(Vector<JavaChatClientView.RoomChoice> choices) {
        if (!client.connected || !client.roomId.isEmpty()) return;
        if (choices.isEmpty()) {
            JOptionPane.showMessageDialog(this, "생성된 방이 없습니다. 방 만들기로 먼저 만들어 주세요.");
            return;
        }
        Object result = JOptionPane.showInputDialog(this, "참가할 방을 선택해 주세요.", "방 참가",
                JOptionPane.PLAIN_MESSAGE, null, choices.toArray(), choices.firstElement());
        if (result instanceof JavaChatClientView.RoomChoice) {
            JavaChatClientView.RoomChoice room = (JavaChatClientView.RoomChoice) result;
            client.sendCommand("/ROOM_ENTER " + room.id);
        }
    }

    private void sendAction(String command) {
        client.actionPending = true;
        client.sendCommand(command);
        refreshActions();
    }

    class Myaction implements ActionListener {
        public void actionPerformed(ActionEvent e) {
            String command = e.getActionCommand();
            if (command.equals("CLOSE")) { client.requestClose(); return; }
            if (!client.connected) return;
            if (command.equals("CHAT")) {
                String text = chatInput.getText().trim();
                if (!text.isEmpty()) { client.sendCommand(text); chatInput.setText(""); }
                chatInput.requestFocusInWindow();
            } else if (command.startsWith("LETTER ")) {
                client.selectedConsonant = command.substring(7); refreshActions();
            } else if (command.startsWith("SLOT ")) {
                int slot = Integer.parseInt(command.substring(5));
                if (client.turnPhase.equals("PLACING_JOKERS")) {
                    client.sendCommand("/PLACE_JOKER " + client.selectedPlacement + " " + slot);
                } else client.sendCommand("/PLACE_DRAWN " + slot);
            } else if (command.startsWith("CARD ")) {
                JavaChatClientView.ScreenCard card = client.findCard(command.substring(5));
                if (card == null) return;
                if (card.owner.equals(client.ownPlayerId)) {
                    if (client.turnPhase.equals("PLACING_JOKERS") && card.place.equals("UNPLACED")) {
                        client.selectedPlacement = card.id;
                    } else if (client.isMyTurn() && client.turnPhase.equals("CHOOSE_PENALTY") && !card.open) {
                        client.selectedTarget = card.id;
                    }
                } else if (canGuess() && card.place.equals("HAND") && !card.open) client.selectedTarget = card.id;
                refresh();
            } else if (command.startsWith("ACTION ")) {
                int index = Integer.parseInt(command.substring(7));
                boolean playing = !client.ownPlayerId.isEmpty() && !client.roomState.equals("WAITING");
                if (index == 3) {
                    if (client.roomState.equals("PLAYING")) {
                        int answer = JOptionPane.showConfirmDialog(GamePanel.this,
                                "방을 나가면 진행 중인 게임이 중단됩니다. 나갈까요?", "방 나가기", JOptionPane.YES_NO_OPTION);
                        if (answer != JOptionPane.YES_OPTION) return;
                    }
                    client.sendCommand("/ROOM_LEAVE");
                } else if (!playing) {
                    if (index == 0) {
                        String name = JOptionPane.showInputDialog(GamePanel.this, "방 이름을 입력해 주세요.", "방 만들기", JOptionPane.PLAIN_MESSAGE);
                        if (name == null) return;
                        name = name.trim();
                        if (name.isEmpty() || name.length() > 20 || name.matches(".*\\s.*")) {
                            setStatus("방 이름은 공백 없이 1~20자로 입력해 주세요."); return;
                        }
                        client.sendCommand("/ROOM_CREATE " + name);
                    } else if (index == 1) {
                        client.roomListRequested = true;
                        client.sendCommand("/ROOM_LIST"); refreshActions();
                    } else if (index == 2) {
                        String value = "1";
                        if (client.ownReady()) value = "0";
                        sendAction("/READY " + value);
                    }
                } else {
                    if (index == 0) sendAction("/DRAW");
                    else if (index == 1) {
                        if (client.turnPhase.equals("CHOOSE_PENALTY")) sendAction("/REVEAL_PENALTY " + client.selectedTarget);
                        else sendAction("/GUESS " + client.selectedTarget + " " + client.selectedConsonant);
                    } else if (index == 2) sendAction("/TURN_END");
                }
            }
        }
    }

    class CardButton extends JButton {
        private static final long serialVersionUID = 1L;
        private final JavaChatClientView.ScreenCard card;
        CardButton(JavaChatClientView.ScreenCard card) {
            this.card = card;
            setContentAreaFilled(false); setBorderPainted(false); setFocusPainted(false);
            if (card != null) {
                setActionCommand("CARD " + card.id); addActionListener(listener);
                setToolTipText("카드를 선택합니다.");
            } else setEnabled(false);
        }
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(); int h = getHeight();
            Color textColor = GuiAssets.INK;
            if (card == null) {
                g2.setColor(new Color(128, 111, 89));
                g2.fillRoundRect(1, 1, w - 2, h - 2, px(8), px(8));
                textColor = GuiAssets.IVORY;
            } else {
                BufferedImage image = GuiAssets.WHITE_CARD;
                if (card.color.equals("BLACK")) { image = GuiAssets.BLACK_CARD; textColor = GuiAssets.IVORY; }
                // 원본 바깥 여백은 제외하고 카드 본체를 버튼 크기에 맞춰 그린다.
                g2.drawImage(image, 0, 0, w, h, 77, 90, 948, 1448, null);
            }
            String text = "?";
            if (card != null) text = card.consonant;
            if (text.equals("JOKER")) text = "★";
            g2.setFont(GuiAssets.font(Math.max(16, w * 48 / 100), true));
            g2.setColor(textColor);
            int tw = g2.getFontMetrics().stringWidth(text);
            int ty = (h + g2.getFontMetrics().getAscent()) / 2 - px(3);
            g2.drawString(text, (w - tw) / 2, ty);
            if (card != null && card.open) {
                g2.setColor(new Color(194, 115, 24));
                g2.setStroke(new BasicStroke(px(2)));
                g2.drawRoundRect(1, 1, w - 3, h - 3, px(8), px(8));
                g2.setFont(GuiAssets.font(px(11), true));
                g2.setColor(textColor);
                g2.drawString("공개", px(7), h - px(7));
            }
            if (card != null && (card.id.equals(client.selectedTarget) || card.id.equals(client.selectedPlacement))) {
                g2.setColor(new Color(255, 196, 35)); g2.setStroke(new BasicStroke(px(3)));
                g2.drawRoundRect(1, 1, w - 3, h - 3, px(8), px(8));
            }
            g2.dispose();
        }
    }
}
