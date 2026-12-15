import java.awt.EventQueue;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Vector;
import javax.swing.JFrame;
import javax.swing.JOptionPane;


// 서버 응답을 보관하고 로비와 게임 화면을 전환한다.
public class JavaChatClientView extends JFrame {
    private static final long serialVersionUID = 1L;
    final String UserName;
    private final JavaChatClientMain login;
    private final ClientConnection connection = new ClientConnection(new ConnectionListener());
    private volatile boolean closing;
    boolean connected;
    boolean actionPending;
    boolean roomListRequested;
    final GamePanel gamePanel;
    final LobbyPanel lobbyPanel;
    String roomId = "";
    String roomName = "";
    String roomState = "WAITING";
    String ownPlayerId = "";
    String turnPlayerId = "";
    String turnPhase = "NONE";
    String winnerId = "";
    int capacity = 4;
    int gamePlayerCount;
    int initialCardCount = 6;
    final DeckDisplayState deckDisplay = new DeckDisplayState();
    boolean guessedCorrectly;
    int hintCount;
    boolean hintUsedThisTurn;
    long displayDeadline;
    String timerPlayer = "";
    String selectedTarget = "";
    String selectedPlacement = "";
    String selectedConsonant = "";
    int selectedSlot = -1;
    final Vector<RoomMember> members = new Vector<>();
    private final Vector<RoomMember> incomingMembers = new Vector<>();
    final Vector<ScreenPlayer> players = new Vector<>();
    final Vector<ScreenCard> cards = new Vector<>();
    final Vector<Integer> validSlots = new Vector<>();
    final Vector<RoomChoice> roomChoices = new Vector<>();
    private final Vector<RoomChoice> incomingRooms = new Vector<>();

    
    public JavaChatClientView(String username, String ip, String portText) {
        this(username, ip, portText, null, GuiAssets.screenHeight());
    }

    public JavaChatClientView(String username, String ip, String portText,
            JavaChatClientMain loginFrame, int height) {
        UserName = username;
        int port = Integer.parseInt(portText);
        login = loginFrame;
        setTitle("자음코드 · " + username);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setResizable(false);
        gamePanel = new GamePanel(this, height);
        lobbyPanel = new LobbyPanel(this, height);
        setContentPane(lobbyPanel);
        pack();
        addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) { requestClose(); }
        });
        connection.connect(ip, port, "/login " + UserName);
    }

    private class ConnectionListener implements ClientConnection.Listener {
        @Override
        public void onLoginResponse(String response) {
            updateIfOpen(() -> {
                if (GameMessages.LOGIN_DUPLICATE_NAME.equals(response)) {
                    loginFailed("이미 사용 중인 닉네임입니다.");
                    return;
                }
                if (!GameMessages.LOGIN_OK.equals(response)) {
                    loginFailed("로그인 실패: 닉네임을 확인해 주세요.");
                    return;
                }
                connected = true;
                if (login != null) login.connected(JavaChatClientView.this);
                else {
                    setLocationRelativeTo(null);
                    setVisible(true);
                }
                refreshScreen();
                requestRoomList();
            });
        }

        @Override
        public void onConnectionFailed() {
            updateIfOpen(() -> loginFailed("접속 실패: 서버와 포트를 확인해 주세요."));
        }

        private void loginFailed(String message) {
            shutdown();
            if (login != null) login.connectionFailed(message);
            else JOptionPane.showMessageDialog(null, message);
        }

        @Override
        public void onMessage(String message) {
            updateIfOpen(() -> {
                for (String line : message.split("\\R")) receiveLine(line.trim());
                refreshScreen();
            });
        }

        @Override
        public void onDisconnected() {
            updateIfOpen(() -> {
                boolean interrupted = roomState.equals("PLAYING") && !roomId.isEmpty();
                connected = false;
                gamePanel.gameSounds.setMusic(null);
                actionPending = false;
                displayDeadline = 0;
                gamePanel.clearCardFlips();
                gamePanel.clearDrawPreview();
                gamePanel.closeHint();
                gamePanel.resetEvents(false);
                if (interrupted) gamePanel.showEvent(GameEventOverlay.Event.GAME_ABORT);
                gamePanel.setStatus("서버 연결이 종료되었습니다. 창을 닫고 다시 접속해 주세요.");
                gamePanel.appendLog("서버 연결이 종료되었습니다.");
                gamePanel.refresh();
                lobbyPanel.connectionLost();
            });
        }
    }

    private void updateIfOpen(Runnable update) {
        EventQueue.invokeLater(() -> {
            if (!closing) update.run();
        });
    }

    public void SendMessage(String message) {
        if (!closing) connection.send(message);
    }

    public void sendCommand(String command) {
        if (!connected) return;
        SendMessage("[" + UserName + "] " + command + "\n");
    }

    public void requestRoomList() {
        if (!connected || !roomId.isEmpty()) return;
        roomListRequested = true;
        sendCommand("/ROOM_LIST");
    }

    private void refreshScreen() {
        if (connected) gamePanel.gameSounds.setMusic(roomId.isEmpty() ? GameSounds.Sound.LOBBY : GameSounds.Sound.ROOM);
        if (roomId.isEmpty()) {
            if (getContentPane() != lobbyPanel) {
                setContentPane(lobbyPanel);
                revalidate();
                repaint();
            }
            lobbyPanel.refreshControls();
        } else {
            if (getContentPane() != gamePanel) {
                setContentPane(gamePanel);
                revalidate();
                repaint();
            }
            gamePanel.refresh();
        }
    }

    public void AppendText(final String message) {
        EventQueue.invokeLater(new Runnable() {
            public void run() {
                if (roomId.isEmpty()) lobbyPanel.appendLog(message);
                else gamePanel.appendLog(message);
            }
        });
    }

    public void requestClose() {
        if (connected && !roomId.isEmpty()) {
            String message = "방을 나가고 접속을 종료할까요?";
            if (isRoomLeaveBlocked()) {
                message = "접속을 종료하면 모든 참가자의 현재 판이 중단됩니다.\n접속을 종료할까요?";
            }
            int result = JOptionPane.showConfirmDialog(this, message,
                    "접속 종료", JOptionPane.YES_NO_OPTION);
            if (result != JOptionPane.YES_OPTION) return;
        }
        shutdown();
        if (login != null) login.returnToLogin();
    }

    public void shutdown() {
        if (closing) return;
        if (connected) sendCommand("/exit");
        closing = true;
        connected = false;
        connection.close();
        gamePanel.stopTimer();
        dispose();
    }

    private boolean sameRoom(String id) { return !roomId.isEmpty() && roomId.equals(id); }

    private void receiveLine(String line) {
        if (line.isEmpty()) return;
        if (!line.startsWith("/")) {
            if (roomId.isEmpty()) {
                if (line.startsWith("[서버]") || line.contains("환영합니다")) lobbyPanel.appendLog(line);
                else if (!roomListRequested && line.startsWith("[로비]")) lobbyPanel.setStatus(line);
            } else gamePanel.appendLog(line);
            return;
        }
        String[] p = line.split("\\s+");
        try {
            switch (p[0]) {
            case "/ROOM_CREATED":
            case "/ROOM_ENTERED":
                if (p.length < 3) return;
                if (!roomId.equals(p[1])) { resetGame(); gamePanel.clearChat(); }
                roomId = p[1]; roomName = p[2]; roomState = "WAITING";
                actionPending = false;
                gamePanel.setStatus("입장했습니다. 2명 이상 참가하고 전원 준비하면 자동으로 시작합니다.");
                break;
            case "/ROOM_STATE":
                if (p.length < 6 || !sameRoom(p[1])) return;
                roomName = p[2]; capacity = Integer.parseInt(p[4]);
                if (p[5].equals("WAITING") && !roomState.equals("WAITING")) {
                    resetGame(roomState.equals("FINISHED"));
                }
                roomState = p[5]; incomingMembers.clear();
                break;
            case "/ROOM_MEMBER":
                if (p.length < 5 || !sameRoom(p[1])) return;
                incomingMembers.add(new RoomMember(Integer.parseInt(p[2]), p[3], p[4].equals("1")));
                break;
            case "/ROOM_STATE_END":
                if (p.length < 2 || !sameRoom(p[1])) return;
                members.clear(); members.addAll(incomingMembers); actionPending = false;
                break;
            case "/ROOM_LEFT":
                if (p.length < 2 || !sameRoom(p[1])) return;
                resetGame(); members.clear(); roomId = ""; roomName = ""; roomState = "WAITING";
                lobbyPanel.setStatus("");
                requestRoomList();
                break;
            case "/ROOM_LIST_BEGIN": incomingRooms.clear(); break;
            case "/ROOM_INFO":
                if (p.length >= 6) incomingRooms.add(new RoomChoice(p[1], p[2],
                        Integer.parseInt(p[3]), Integer.parseInt(p[4]), p[5]));
                break;
            case "/ROOM_LIST_END":
                roomChoices.clear();
                roomChoices.addAll(incomingRooms);
                roomListRequested = false;
                lobbyPanel.setRooms(new Vector<RoomChoice>(roomChoices));
                break;
            case "/LOBBY_CHAT":
                String[] chat = line.split(" ", 3);
                if (chat.length == 3 && roomId.isEmpty()) lobbyPanel.appendLog("[" + chat[1] + "] " + chat[2]);
                break;
            case "/GAME_START":
                if (p.length < 5 || !sameRoom(p[1])) return;
                resetGame(); ownPlayerId = p[2]; initialCardCount = Integer.parseInt(p[4]);
                gamePlayerCount = Integer.parseInt(p[3]);
                roomState = "PLAYING"; turnPhase = "PLACING_JOKERS";
                gamePanel.setStatus("초기 카드 배치 중입니다. 조커를 선택한 뒤 넣을 위치를 눌러 주세요.");
                gamePanel.showEvent(GameEventOverlay.Event.GAME_START);
                break;
            case "/PLAYER":
                if (p.length < 4 || !sameRoom(p[1])) return;
                boolean found = false;
                for (ScreenPlayer player : players) {
                    if (player.id.equals(p[2])) { player.name = p[3]; found = true; }
                }
                if (!found) players.add(new ScreenPlayer(p[2], p[3]));
                break;
            case "/CARD":
                if (p.length < 9 || !sameRoom(p[1])) return;
                int slot = Integer.parseInt(p[8]);
                boolean open = p[6].equals("1");
                ScreenCard card = findCard(p[3]);
                boolean newCard = card == null;
                if (newCard) { card = new ScreenCard(); card.id = p[3]; cards.add(card); }
                else if (!card.open && open) gamePanel.startCardFlip(card.id, card.consonant);
                card.owner = p[2]; card.color = p[4]; card.consonant = p[5];
                card.open = open; card.place = p[7]; card.slot = slot;
                // 같은 ID를 갱신하므로 DRAWN/UNPLACED에서 HAND로 옮겨도 중복 카드가 생기지 않는다.
                if (card.owner.equals(ownPlayerId) && card.place.equals("DRAWN")) {
                    selectedPlacement = card.id;
                    if (newCard && !open) gamePanel.showDrawPreview(card);
                }
                if (card.id.equals(selectedPlacement) && card.place.equals("HAND")) {
                    selectedPlacement = ""; validSlots.clear(); selectedSlot = -1;
                }
                if (card.id.equals(selectedTarget) && card.open) selectedTarget = "";
                break;
            case "/DECK_COUNT":
                if (p.length >= 3 && sameRoom(p[1]) && !ownPlayerId.isEmpty()) deckDisplay.remaining = Integer.parseInt(p[2]);
                break;
            case "/DECK_STATE":
                if ((p.length != 6 && p.length != 7) || !sameRoom(p[1]) || ownPlayerId.isEmpty()) return;
                deckDisplay.update(Long.parseLong(p[2]), Integer.parseInt(p[3]), Integer.parseInt(p[4]),
                        Integer.parseInt(p[5]), p.length == 7 ? p[6] : null);
                break;
            case "/JOKER_PLACEMENT":
                if (p.length < 3 || !sameRoom(p[1])) return;
                turnPhase = "PLACING_JOKERS"; timerPlayer = "PLACEMENT";
                displayDeadline = System.nanoTime() + Integer.parseInt(p[2]) * 1_000_000_000L;
                break;
            case "/TURN":
                if (p.length < 4 || !sameRoom(p[1])) return;
                boolean newTurn = !turnPlayerId.equals(p[2]);
                if (newTurn) gamePanel.beginTurn();
                if (!turnPlayerId.equals(p[2]) || !p[3].equals("WAIT_DRAW")) deckDisplay.selectedSlot = 0;
                if (!turnPlayerId.equals(p[2]) || p[3].equals("WAIT_DRAW") || p[3].equals("GUESS_NO_DRAW")) {
                    guessedCorrectly = false; selectedTarget = "";
                    hintUsedThisTurn = false;
                }
                turnPlayerId = p[2]; turnPhase = p[3]; actionPending = false;
                if (newTurn && isMyTurn()) gamePanel.showEvent(GameEventOverlay.Event.MY_TURN);
                if (isMyTurn()) {
                    if (turnPhase.equals("WAIT_DRAW")) gamePanel.setStatus("내 차례입니다. 더미에서 카드 한 장을 선택한 뒤 카드 뽑기를 눌러 주세요.");
                    else if (turnPhase.equals("CHOOSE_PENALTY")) gamePanel.setStatus("추리에 실패했습니다. 공개할 내 카드 한 장을 선택해 주세요.");
                    else gamePanel.setStatus("상대 카드와 자음을 선택해 추리하세요. 뽑은 카드의 위치도 선택할 수 있습니다.");
                } else gamePanel.setStatus(playerName(turnPlayerId) + "님의 차례입니다.");
                break;
            case "/TURN_TIME":
                if (p.length < 4 || !sameRoom(p[1])) return;
                timerPlayer = p[2];
                int seconds = Integer.parseInt(p[3]);
                displayDeadline = 0;
                if (seconds > 0) displayDeadline = System.nanoTime() + seconds * 1_000_000_000L;
                break;
            case "/DRAWN_SLOTS":
                if (p.length < 3 || !sameRoom(p[1])) return;
                selectedPlacement = p[2]; validSlots.clear(); selectedSlot = -1;
                for (int i = 3; i < p.length; i++) validSlots.add(Integer.parseInt(p[i]));
                break;
            case "/DRAWN_SLOT_SELECTED":
                if (p.length >= 4 && sameRoom(p[1])) {
                    selectedSlot = Integer.parseInt(p[3]);
                    gamePanel.setStatus("삽입 예정 위치를 선택했습니다. 추리하는 동안 다시 바꿀 수 있습니다.");
                }
                break;
            case "/HINT_STATE":
                if (p.length != 4 || !sameRoom(p[1]) || ownPlayerId.isEmpty()) return;
                hintCount = Integer.parseInt(p[2]);
                boolean used = p[3].equals("1");
                // 정답 적립 알림은 추리 결과를 기다리는 중에도 도착한다.
                if (used && !hintUsedThisTurn) actionPending = false;
                hintUsedThisTurn = used;
                break;
            case "/HINT_RESULT":
                String[] hint = line.split(" ", 3);
                if (hint.length != 3 || !sameRoom(hint[1]) || ownPlayerId.isEmpty()) return;
                gamePanel.appendLog("[힌트] " + hint[2]);
                gamePanel.showHint(hint[2]);
                break;
            case "/GUESS_RESULT":
                if (p.length < 5 || !sameRoom(p[1])) return;
                boolean finalGuess = p.length >= 6 && p[5].equals("FINAL");
                if (finalGuess) gamePanel.waitForGameResult();
                else if (p[4].equals("CORRECT")) {
                    ScreenCard revealed = findCard(p[3]);
                    if (revealed != null && revealed.open) gamePanel.playGuessReveal(revealed.id);
                }
                actionPending = false; selectedTarget = "";
                if (p[2].equals(ownPlayerId)) {
                    guessedCorrectly = p[4].equals("CORRECT");
                    if (guessedCorrectly) gamePanel.showEvent(GameEventOverlay.Event.GUESS_SUCCESS);
                    else gamePanel.showEvent(GameEventOverlay.Event.GUESS_FAILURE);
                }
                String result = "추리에 실패했습니다.";
                if (p[4].equals("CORRECT")) result = "추리에 성공했습니다. 계속 추리하거나 턴을 종료할 수 있습니다.";
                gamePanel.appendLog(playerName(p[2]) + "님이 " + result);
                gamePanel.setStatus(playerName(p[2]) + "님이 " + result);
                break;
            case "/PLAYER_ELIMINATED":
                if (p.length < 3 || !sameRoom(p[1])) return;
                if (p.length >= 4 && p[3].equals("FINAL")) gamePanel.waitForGameResult();
                for (ScreenPlayer player : players) {
                    if (player.id.equals(p[2])) {
                        if (!player.eliminated && player.id.equals(ownPlayerId)) {
                            gamePanel.showEvent(GameEventOverlay.Event.ELIMINATED);
                        }
                        player.eliminated = true;
                    }
                }
                break;
            case "/GAME_OVER":
                if (p.length < 3 || !sameRoom(p[1])) return;
                winnerId = p[2]; roomState = "FINISHED"; turnPhase = "TURN_FINISHED";
                if (!ownPlayerId.isEmpty()) {
                    if (ownPlayerId.equals(winnerId)) gamePanel.showEvent(GameEventOverlay.Event.YOU_WIN);
                    else gamePanel.showEvent(GameEventOverlay.Event.YOU_LOSE);
                }
                displayDeadline = 0; actionPending = false;
                gamePanel.clearDrawPreview();
                gamePanel.setStatus("게임 종료 · " + playerName(winnerId) + "님 승리! 준비하기를 누르면 같은 방에서 다시 시작할 수 있습니다.");
                gamePanel.appendLog("게임 종료: " + playerName(winnerId) + "님이 승리했습니다.");
                break;
            case "/GAME_ABORT":
                if (p.length < 2 || !sameRoom(p[1])) return;
                resetGame(); roomState = "WAITING";
                gamePanel.showEvent(GameEventOverlay.Event.GAME_ABORT);
                gamePanel.setStatus("참가자가 나가 게임이 중단되었습니다. 다시 준비할 수 있습니다.");
                break;
            case "/TURN_TIMEOUT":
                if (p.length >= 3 && sameRoom(p[1])) {
                    gamePanel.appendLog(playerName(p[2]) + "님의 제한 시간이 끝났습니다.");
                    if (p[2].equals(ownPlayerId)) gamePanel.showEvent(GameEventOverlay.Event.TIME_OUT);
                }
                break;
            case "/ERROR":
                actionPending = false;
                if (p.length >= 3) {
                    String error = p[1].equals("HINT") ? "[힌트] " + hintErrorText(p[2]) : errorText(p[2]);
                    if (roomId.isEmpty()) lobbyPanel.setStatus(error);
                    else { gamePanel.setStatus(error); gamePanel.appendLog(error); }
                }
                break;
            default: break; // 처리하지 않는 프로토콜은 채팅에 표시하지 않는다.
            }
        } catch (NumberFormatException e) {
            gamePanel.appendLog("응답의 숫자 형식을 확인할 수 없습니다: " + p[0]);
        }
    }

    private String hintErrorText(String code) {
        switch (code) {
        case "BAD_FORMAT": return "힌트를 확인할 상대 카드를 선택해 주세요.";
        case "NOT_IN_ROOM": return "방에 입장한 뒤 사용할 수 있습니다.";
        case "GAME_NOT_STARTED": return "게임 시작 후 사용할 수 있습니다.";
        case "GAME_FINISHED": return "이미 종료된 판입니다.";
        case "NOT_A_PLAYER": return "이번 판의 참가자가 아닙니다.";
        case "PLAYER_ELIMINATED": return "탈락 후에는 사용할 수 없습니다.";
        case "PLACING_JOKERS": return "초기 조커 배치 중에는 사용할 수 없습니다.";
        case "TURN_FINISHED": return "이미 종료된 차례입니다.";
        case "HINT_ALREADY_USED": return "이번 차례에 이미 힌트를 사용했습니다.";
        case "NO_HINTS": return "보유한 힌트가 없습니다. 추리에 성공하면 1개를 얻습니다.";
        case "NO_REFERENCE": return "참고할 수 있는 카드가 없습니다.";
        default: return errorText(code);
        }
    }

    private String errorText(String code) {
        switch (code) {
        case "ALREADY_IN_ROOM": return "이미 방에 입장해 있습니다.";
        case "BAD_FORMAT": return "입력한 내용을 확인해 주세요.";
        case "UNKNOWN_COMMAND": return "사용할 수 없는 요청입니다. 입력 내용을 확인해 주세요.";
        case "ROOM_FULL": return "방의 정원이 찼습니다. 다른 방을 선택해 주세요.";
        case "ROOM_NOT_FOUND": return "해당 방이 없습니다. 방 목록을 다시 확인해 주세요.";
        case "GAME_IN_PROGRESS": return "게임 진행 중에는 사용할 수 없는 요청입니다.";
        case "LEAVE_NOT_ALLOWED": return "3~4인으로 시작한 게임은 종료 후 방을 나갈 수 있습니다.";
        case "NOT_YOUR_TURN": return "본인의 차례에 사용할 수 있습니다.";
        case "PLAYER_ELIMINATED": return "이번 판에서 탈락하여 게임 조작을 할 수 없습니다.";
        case "ALREADY_DRAWN": return "이번 차례에는 이미 카드를 뽑았습니다.";
        case "CORRECT_GUESS_REQUIRED": return "한 번 이상 추리에 성공한 뒤 턴을 종료할 수 있습니다.";
        case "TURN_EXPIRED": return "제한 시간이 끝났습니다. 서버의 다음 차례 안내를 기다려 주세요.";
        case "INVALID_SLOT": return "선택할 수 없는 위치입니다.";
        case "EMPTY_SLOT": return "이미 카드를 뽑은 더미 슬롯입니다.";
        case "PENALTY_REQUIRED": return "공개할 내 카드 한 장을 선택해 주세요.";
        case "ALREADY_OPEN": return "이미 공개된 카드입니다.";
        case "INVALID_TARGET": return "추리할 상대 카드를 다시 선택해 주세요.";
        case "DRAW_REQUIRED": return "먼저 카드를 뽑아 주세요.";
        default: return "요청을 처리하지 못했습니다: " + code;
        }
    }

    void resetGame() {
        resetGame(false);
    }

    private void resetGame(boolean finishLastFlip) {
        gamePanel.resetEvents(finishLastFlip);
        gamePanel.clearDrawPreview();
        if (finishLastFlip) gamePanel.finishCardFlips();
        else gamePanel.clearCardFlips();
        gamePanel.closeHint();
        players.clear(); cards.clear(); validSlots.clear();
        ownPlayerId = ""; turnPlayerId = ""; turnPhase = "NONE"; winnerId = "";
        deckDisplay.reset();
        displayDeadline = 0; timerPlayer = "";
        selectedTarget = ""; selectedPlacement = ""; selectedConsonant = ""; selectedSlot = -1;
        guessedCorrectly = false; actionPending = false;
        hintCount = 0; hintUsedThisTurn = false;
        gamePlayerCount = 0;
    }

    boolean isRoomLeaveBlocked() {
        return roomState.equals("PLAYING") && gamePlayerCount >= 3;
    }

    boolean isMyTurn() { return !ownPlayerId.isEmpty() && ownPlayerId.equals(turnPlayerId); }
    ScreenCard findCard(String id) {
        for (ScreenCard card : cards) if (card.id.equals(id)) return card;
        return null;
    }
    String playerName(String id) {
        for (ScreenPlayer player : players) if (player.id.equals(id)) return player.name;
        return id;
    }
    boolean ownReady() {
        for (RoomMember member : members) if (member.name.equals(UserName)) return member.ready;
        return false;
    }

    static class RoomMember {
        int number; String name; boolean ready;
        RoomMember(int number, String name, boolean ready) { this.number = number; this.name = name; this.ready = ready; }
    }
    static class ScreenPlayer {
        String id; String name; boolean eliminated;
        ScreenPlayer(String id, String name) { this.id = id; this.name = name; }
    }
    static class ScreenCard {
        String id = ""; String owner = ""; String color = ""; String consonant = "?";
        String place = ""; int slot; boolean open;
    }
    static class RoomChoice {
        String id; String name; int count; int capacity; String state;
        RoomChoice(String id, String name, int count, int capacity, String state) {
            this.id = id; this.name = name; this.count = count; this.capacity = capacity; this.state = state;
        }
        public String toString() {
            String label = "대기 중";
            if (state.equals("PLAYING")) label = "진행 중";
            if (state.equals("FINISHED")) label = "게임 종료";
            return id + " · " + name + "  (" + count + "/" + capacity + ") · " + label;
        }
    }
}
