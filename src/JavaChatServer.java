//JavaChatServer.java (Java Chatting Server)

import java.awt.EventQueue;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Vector;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadLocalRandom;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;

public class JavaChatServer extends JFrame {

    private static final long serialVersionUID = 1L;
    private JPanel contentPane;
    JTextArea textArea;
    private JTextField txtPortNumber;

    private ServerSocket socket; // 서버소켓
    private static final int LOGIN_TIMEOUT_MS = 5000;
    private final Vector<UserService> UserVec = new Vector<>(); // 로그인한 사용자 목록
    private static final int BUF_LEN = 128; // Windows 처럼 BUF_LEN 을 정의

    private final Vector<GameRoom> rooms = new Vector<>();
    private final ExecutorService lobbySender = Executors.newSingleThreadExecutor();
    static final int MIN_PLAYERS = 2;
    static final int ROOM_CAPACITY = 4;
    private final GameService gameService = new GameService(this, rooms);

    private int nextRoomNumber = 1;

    boolean hasRoom(GameRoom room) {
        return rooms.contains(room);
    }

    private synchronized String issueRoomID() {
        return "Room" + nextRoomNumber++;
    }

    
    /**
     * Launch the application.
     */
    public static void main(String[] args) {   // 스윙 비주얼 디자이너를 이용해 GUI를 만들면 자동으로 생성되는 main 함수
        EventQueue.invokeLater(new Runnable() {
            public void run() {
                try {
                    JavaChatServer frame = new JavaChatServer();      // JavaChatServer 클래스의 객체 생성
                    frame.setVisible(true);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        });
    }

    public JavaChatServer() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setBounds(100, 100, 338, 386);
        contentPane = new JPanel();
        contentPane.setBorder(new EmptyBorder(5, 5, 5, 5));
        setContentPane(contentPane);
        contentPane.setLayout(null);

        JScrollPane scrollPane = new JScrollPane();
        scrollPane.setBounds(12, 10, 300, 244);
        contentPane.add(scrollPane);

        textArea = new JTextArea();
        textArea.setEditable(false);
        scrollPane.setViewportView(textArea);

        JLabel lblNewLabel = new JLabel("Port Number");
        lblNewLabel.setBounds(12, 264, 87, 26);
        contentPane.add(lblNewLabel);

        txtPortNumber = new JTextField();
        txtPortNumber.setHorizontalAlignment(SwingConstants.CENTER);
        txtPortNumber.setText("30000");
        txtPortNumber.setBounds(111, 264, 199, 26);
        contentPane.add(txtPortNumber);
        txtPortNumber.setColumns(10);

        JButton btnServerStart = new JButton("Server Start");
        btnServerStart.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                try {
                    socket = new ServerSocket(Integer.parseInt(txtPortNumber.getText()));
                } catch (IllegalArgumentException | IOException e1) {
                    e1.printStackTrace();
                    AppendText("서버 시작 실패: 포트 번호와 사용 중인 포트를 확인해 주세요.");
                    return;
                }
                AppendText("Chat Server Running..");
                btnServerStart.setText("Chat Server Running..");
                btnServerStart.setEnabled(false); // 서버를 더이상 실행시키지 못 하게 막는다
                txtPortNumber.setEnabled(false); // 더이상 포트번호 수정못 하게 막는다
                AcceptServer accept_server = new AcceptServer();   // 멀티 스레드 객체 생성
                accept_server.start();
            }
        });
        btnServerStart.setBounds(12, 300, 300, 35);
        contentPane.add(btnServerStart);
    }

    
    // 새로운 참가자 accept() 하고 user thread를 새로 생성한다. 한번 만들어서 계속 사용하는 스레드
    class AcceptServer extends Thread {
        public void run() {
            while (true) { // 사용자 접속을 계속해서 받기 위해 while문
                try {
                    AppendText("Waiting clients ...");
                    Socket client = socket.accept();
                    AppendText("새로운 참가자 from " + client);
                    // 로그인 입력을 기다리는 동안에도 다음 접속을 받는다.
                    new UserService(client).start();
                } catch (IOException e) {
                    AppendText("!!!! accept 에러 발생... !!!!");
                }
            }
        }
    }
    
    
    //JtextArea에 문자열을 출력해 주는 기능을 수행하는 맴버 함수
    public void AppendText(String str) {
        EventQueue.invokeLater(new Runnable() {
            public void run() {
                textArea.append(str + "\n");
                textArea.setCaretPosition(textArea.getText().length());
            }
        }); // 수신 스레드에서 요청한 화면 갱신은 EDT에서 실행
    }

    // 방을 나간 뒤에도 남은 참가자에게 알림을 보낼 수 있도록 방을 매개변수로 받음
    void WriteRoom(GameRoom room, String str) {
        synchronized (room) {
            long gameId = room.gameId;
            Vector<UserService> members;
            synchronized (rooms) {
                members = room.memberSnapshot();
            }
            for (UserService user : members) {
                user.WriteOne(str);
                // 전송 실패로 logout()이 방을 초기화하면 이전 판의 전송을 중단한다.
                if (room.gameId != gameId) return;
            }
        }
    }

    private void WriteLobby(String message) {
        Vector<UserService> users;
        synchronized (UserVec) {
            users = new Vector<>(UserVec);
        }
        for (UserService user : users) {
            boolean inLobby;
            synchronized (rooms) {
                inLobby = user.currentRoom == null && !user.loggedOut;
            }
            if (inLobby) user.WriteOne(message);
        }
    }

    private String RoomListMessage(boolean withGuide) {
        String guide = "**현재 게임방 목록**\n";
        String data;
        synchronized (rooms) {
            data = "/ROOM_LIST_BEGIN " + rooms.size() + "\n";
            if (rooms.isEmpty()) guide += "생성된 방이 없습니다. 방 만들기로 새 방을 만들어 주세요.\n";
            for (GameRoom room : rooms) {
                data += "/ROOM_INFO " + room.roomID + " " + room.roomName + " "
                        + room.roomMembers.size() + " " + ROOM_CAPACITY + " " + room.gameState + "\n";
                String state = "대기 중";
                if (room.gameState.equals("PLAYING")) state = "게임 진행 중";
                if (room.gameState.equals(GameService.GAME_FINISHED)) state = "게임 종료";
                guide += room.roomID + " | 방 이름: " + room.roomName + " | 인원: "
                        + room.roomMembers.size() + "/" + ROOM_CAPACITY + "명 | 상태: " + state + "\n";
            }
        }
        data += "/ROOM_LIST_END\n";
        if (withGuide) return guide + data;
        return data;
    }

    // 방 상태를 바꾸는 작업과 로비 전체에 전송하는 작업을 나눈다.
    private void UpdateLobbyRooms() {
        lobbySender.execute(new Runnable() {
            public void run() { WriteLobby(RoomListMessage(false)); }
        });
    }

    // 방 전체 정보를 한 묶음으로 보내 참가자 목록과 준비 표시를 갱신한다.
    void WriteRoomState(GameRoom room) {
        synchronized (room) {
            String roomData;
            synchronized (rooms) {
                roomData = "/ROOM_STATE " + room.roomID + " " + room.roomName
                        + " " + room.roomMembers.size() + " " + ROOM_CAPACITY
                        + " " + room.gameState + "\n";
                for (int i = 0; i < room.roomMembers.size(); i++) {
                    UserService member = room.roomMembers.get(i);
                    int readyValue = 0;
                    if (member.ready) readyValue = 1;
                    roomData += "/ROOM_MEMBER " + room.roomID + " " + (i + 1)
                            + " " + member.UserName + " " + readyValue + "\n";
                }
                roomData += "/ROOM_STATE_END " + room.roomID + "\n";
            }
            WriteRoom(room, roomData);
        }
        UpdateLobbyRooms();
    }

    // 참가자의 접속 정보와 카드 정보를 함께 보관한다.
    class GamePlayer {
        String playerId;
        UserService user;
        Vector<Card> hand = new Vector<>();
        Vector<Card> unplacedJokers = new Vector<>(); // 아직 위치를 정하지 않은 초기 조커
        Card drawnCard = null; // 새로 가져온 카드는 아직 기존 패에 넣지 않는다.
        int selectedDrawnSlot = -1; // 턴 종료 때 사용할 0부터 시작하는 삽입 위치
        boolean eliminated;
        int hintCount;
        boolean hintUsedThisTurn;

        public GamePlayer(String playerId, UserService user) {
            this.playerId = playerId;
            this.user = user;
        }

        boolean placeInitialJoker(String cardId, int slot) {
            if (0 <= slot && slot <= hand.size()) {
                for (int i = 0; i < unplacedJokers.size(); i++) {
                    if (unplacedJokers.get(i).getCardId().equals(cardId)) {
                        Card joker = unplacedJokers.remove(i);
                        hand.add(slot, joker);
                        return true;
                    }
                }
            }
            return false;
        }

        int findHandSlot(String cardId) {
            for (int i = 0; i < hand.size(); i++) {
                if (hand.get(i).getCardId().equals(cardId)) return i;
            }
            return -1;
        }

        boolean eliminateIfHandOpen() {
            if (eliminated || hand.isEmpty()) return false;
            for (Card card : hand) {
                if (!card.isOpened()) return false;
            }
            eliminated = true;
            return true;
        }

        int randomHiddenHandSlot() {
            Vector<Integer> hiddenSlots = new Vector<>();
            for (int i = 0; i < hand.size(); i++) {
                if (!hand.get(i).isOpened()) hiddenSlots.add(i);
            }
            if (hiddenSlots.isEmpty()) return -1;
            return hiddenSlots.get(ThreadLocalRandom.current().nextInt(hiddenSlots.size()));
        }

        Vector<Integer> validDrawnCardSlots() {
            Vector<Integer> slots = new Vector<>();
            if (drawnCard == null) return slots;

            int firstSlot = 0;
            int lastSlot = hand.size();
            if (!"JOKER".equals(drawnCard.getConsonant())) {
                int drawnKey = CardRules.getSortKey(drawnCard);
                for (int i = 0; i < hand.size(); i++) {
                    Card card = hand.get(i);
                    if ("JOKER".equals(card.getConsonant())) continue;
                    if (CardRules.getSortKey(card) > drawnKey) {
                        lastSlot = i;
                        break;
                    }
                    firstSlot = i + 1;
                }
            }
            // 경계 사이에 조커가 있으면 그 앞뒤 슬롯이 모두 정렬 순서를 유지한다.
            for (int i = firstSlot; i <= lastSlot; i++) slots.add(i);
            return slots;
        }

        boolean selectDrawnCardSlot(int slot) {
            if (!validDrawnCardSlots().contains(slot)) return false;

            selectedDrawnSlot = slot;
            return true;
        }

        void insertDrawnCard() {
            Vector<Integer> slots = validDrawnCardSlots();
            int slot = slots.contains(selectedDrawnSlot)
                    ? selectedDrawnSlot : slots.get(ThreadLocalRandom.current().nextInt(slots.size()));
            hand.add(slot, drawnCard);
            drawnCard = null;
            selectedDrawnSlot = -1;
        }
    }

    class GameRoom {
        private final String roomID;
        private String roomName;
        private Vector<UserService> roomMembers = new Vector<>();
        String gameState = "WAITING"; // WAITING: 대기, PLAYING: 진행 중, FINISHED: 종료
        String winnerPlayerId = "";
        Vector<GamePlayer> gamePlayers = new Vector<>();
        private GameDeck gameDeck = new GameDeck();
        String turnPlayerId = "";
        String turnPhase = "NONE"; // NONE, PLACING_JOKERS, WAIT_DRAW, DRAW_DONE, GUESS_NO_DRAW, CHOOSE_PENALTY, TURN_FINISHED
        boolean guessedCorrectlyThisTurn;
        long gameId;
        long jokerPlacementDeadlineNanos;
        ScheduledFuture<?> jokerPlacementTask;
        long turnNumber;
        long turnDeadlineNanos;
        ScheduledFuture<?> turnTimeoutTask;

        public GameRoom(String roomID, String roomName) {
            this.roomID = roomID;
            this.roomName = roomName;
        }

        String id() {
            return roomID;
        }

        Vector<UserService> memberSnapshot() {
            return new Vector<>(roomMembers);
        }

        GamePlayer findPlayer(UserService user) {
            for (GamePlayer player : gamePlayers) {
                if (player.user == user) return player;
            }
            return null;
        }

        GameDeck deck() {
            return gameDeck;
        }

        void setRemainingDeck(Vector<Card> remainingCards) {
            gameDeck = new GameDeck(remainingCards);
        }

        // 방 잠금 상태에서 호출한다.
        void cancelTurnTimeout() {
            if (turnTimeoutTask != null) {
                turnTimeoutTask.cancel(false);
                turnTimeoutTask = null;
            }
            turnDeadlineNanos = 0;
        }

        // 방 잠금과 rooms 잠금을 잡은 상태에서 호출한다.
        public void ResetGameData() {
            gameId++;
            cancelTurnTimeout();
            turnNumber = 0;
            jokerPlacementDeadlineNanos = 0;
            if (jokerPlacementTask != null) {
                jokerPlacementTask.cancel(false);
                jokerPlacementTask = null;
            }
            gameDeck = new GameDeck();
            for (int i = 0; i < gamePlayers.size(); i++) {
                GamePlayer player = gamePlayers.get(i);
                player.hand.clear();
                player.unplacedJokers.clear();
                player.drawnCard = null;
                player.selectedDrawnSlot = -1;
                player.hintCount = 0;
                player.hintUsedThisTurn = false;
            }
            gamePlayers.clear();
            winnerPlayerId = "";
            guessedCorrectlyThisTurn = false;
            turnPlayerId = "";
            turnPhase = "NONE";
            gameState = "WAITING";
            for (int i = 0; i < roomMembers.size(); i++) {
                roomMembers.get(i).ready = false;
            }
        }
    }

    class UserService extends Thread {
    	
        private DataInputStream dis;
        private DataOutputStream dos;
        private final Socket client_socket;
        private final Vector<UserService> user_vc;
        private String UserName = "";
        
        
        private GameRoom currentRoom = null;
        private boolean ready = false; // 현재 사용자의 준비 상태
        private volatile boolean loggedOut = false; // 송수신 양쪽에서 종료가 감지돼도 한 번만 정리

        public UserService(Socket client_socket) {
            this.client_socket = client_socket;
            this.user_vc = UserVec;
        }

        // 동시에 같은 닉네임으로 접속해도 한 명만 등록한다.
        private boolean RegisterUser(String name) {
            synchronized (UserVec) {
                for (UserService user : UserVec) {
                    if (user.UserName.equals(name)) return false;
                }
                UserName = name;
                UserVec.add(this);
                return true;
            }
        }

        private boolean Login() {
            try {
                dis = new DataInputStream(client_socket.getInputStream());
                dos = new DataOutputStream(client_socket.getOutputStream());
                client_socket.setSoTimeout(LOGIN_TIMEOUT_MS);
                String[] msg = dis.readUTF().trim().split("\\s+");
                client_socket.setSoTimeout(0); // 로그인 이후에는 게임 중 입력을 계속 기다린다.
                if (msg.length != 2 || !msg[0].equals("/login") || msg[1].length() > 12
                        || msg[1].contains("[") || msg[1].contains("]") || msg[1].contains("/")) {
                    WriteOne(GameMessages.LOGIN_BAD_FORMAT);
                    return false;
                }

                // 등록 직후 다른 스레드가 보내는 로비 알림보다 로그인 응답이 먼저 나가야 한다.
                synchronized (dos) {
                    if (!RegisterUser(msg[1])) {
                        dos.writeUTF(GameMessages.LOGIN_DUPLICATE_NAME);
                        return false;
                    }
                    dos.writeUTF(GameMessages.LOGIN_OK);
                    dos.writeUTF(UserName + "님 환영합니다.\n");
                }
                AppendText("새로운 참가자 " + UserName + " 입장. 현재 참가자 수 " + UserVec.size());
                WriteAll("[서버] " + UserName + "님이 접속하셨습니다.\n");
                return true;
            } catch (SocketTimeoutException e) {
                AppendText("로그인 입력 대기 시간이 초과되었습니다.");
            } catch (IOException e) {
                AppendText("로그인 중 연결이 종료되었습니다.");
            }
            return false;
        }

        
        
        String userName() {
            return UserName;
        }

        GameRoom currentRoomSnapshot() {
            synchronized (rooms) {
                return currentRoom;
            }
        }

        // 방 목록 잠금 안에서 입장 및 준비 상태를 확인한다.
        boolean isActiveIn(GameRoom room) {
            return !loggedOut && currentRoom == room;
        }

        boolean isReadyForGame() {
            return ready && !loggedOut;
        }

        boolean isLoggedOut() {
            return loggedOut;
        }

        public void logout() {
            synchronized (this) {
                if (loggedOut) return;
                loggedOut = true;
            }
            LeaveRoom(false); // 접속 종료 시에도 방 구성원에서 제거
            boolean removed = UserVec.removeElement(this);
            try {
                client_socket.close(); // 소켓을 닫으면 연결된 입출력 스트림도 종료
            } catch (IOException e) {
                AppendText("소켓 종료 오류: " + UserName);
            }
            if (removed) {
                WriteAll("[서버] " + UserName + "님이 접속을 종료하셨습니다.\n");
                AppendText("사용자 접속 종료. 현재 참가자 수 " + UserVec.size());
            }
        }
        
        // 클라이언트로 메시지 전송
        public void WriteOne(String msg) {
            if (loggedOut) return;
            try {
                synchronized (dos) {
                    dos.writeUTF(msg); // 여러 사용자 스레드가 같은 소켓에 쓸 때 겹치지 않게 처리
                }
            } catch (IOException e) {
                AppendText("dos.write() error");
                logout();
            }
        }

        // 접속 및 종료 알림은 다른 사용자에게만 보낸다.
        public void WriteAll(String str) {  
            Vector<UserService> users;
            synchronized (user_vc) {
                users = new Vector<>(user_vc); // 전송 중 접속자가 나가도 순회가 흔들리지 않게 복사
            }
            for (int i = 0; i < users.size(); i++) {
                UserService user = users.get(i);
                if (user != this) user.WriteOne(str);
            }
        }
        
        public void WriteRoom(String str) {  
        	
            GameRoom room;
            synchronized (rooms) {
                room = currentRoom;
            }
            if (room == null) {
                WriteOne("[로비] 먼저 방에 입장해 주세요.\n");
                AppendText("/ROOM_LIST로 방 목록을 확인할 수 있습니다.");
                return;
            }
            WriteRoom(room, str);
        }

        public void WriteRoom(GameRoom room, String str) {
            JavaChatServer.this.WriteRoom(room, str);
        }

        public void ShowRoomList() {
            lobbySender.execute(new Runnable() {
                public void run() { WriteOne(RoomListMessage(true)); }
            });
        }

        public void ChangeReady(boolean isReady) {
            GameRoom room;
            int readyCount = 0;
            int memberCount = 0;
            boolean allReady = false;
            boolean gameInProgress = false;
            String errorMessage = "";
            synchronized (rooms) {
                room = currentRoom;
                if (loggedOut) return;
                if (room == null) {
                    errorMessage = "[로비] 방에 입장한 뒤 준비 상태를 변경해 주세요.\n";
                } else if (!room.gameState.equals("WAITING")) {
                    gameInProgress = true;
                    errorMessage = "[" + room.roomID + "] 게임 진행 중에는 준비 상태를 변경할 수 없습니다.\n";
                } else {
                    ready = isReady;
                    memberCount = room.roomMembers.size();
                    for (int i = 0; i < room.roomMembers.size(); i++) {
                        if (room.roomMembers.get(i).ready) {
                            readyCount++;
                        }
                    }
                    allReady = memberCount >= MIN_PLAYERS && memberCount <= ROOM_CAPACITY
                            && readyCount == memberCount;
                }
            }
            if (!errorMessage.isEmpty()) {
                if (gameInProgress) {
                    WriteOne("/ERROR READY GAME_IN_PROGRESS\n");
                } else {
                    WriteOne("/ERROR READY NOT_IN_ROOM\n");
                }
                WriteOne(errorMessage);
                return;
            }
            String message = "[" + room.roomID + "] " + UserName + "님이 ";
            if (isReady) {
                message += "준비하셨습니다.";
            } else {
                message += "준비를 취소하셨습니다.";
            }
            message += " (준비 " + readyCount + "/" + memberCount + ")\n";
            WriteRoom(room, message);
            WriteRoomState(room);
            if (allReady) {
                gameService.StartGame(room, this);
            }
        }

        public void LeaveRoom(boolean notifySelf) {
            GameRoom leftRoom;
            synchronized (rooms) {
                leftRoom = currentRoom;
            }
            if (leftRoom == null) {
                if (notifySelf) {
                    WriteOne("/ERROR ROOM_LEAVE NOT_IN_ROOM\n");
                    WriteOne("[로비] 현재 입장한 방이 없습니다.\n");
                }
                return;
            }
            synchronized (leftRoom) {
                boolean roomRemoved = false;
                boolean gameStopped = false;
                boolean leaveBlocked;
                synchronized (rooms) {
                    if (currentRoom != leftRoom) return;
                    // 탈락자가 생겨도 이 판을 시작한 참가자 수로 퇴장을 제한한다.
                    leaveBlocked = notifySelf && "PLAYING".equals(leftRoom.gameState)
                            && leftRoom.gamePlayers.size() >= 3;
                    if (!leaveBlocked) {
                        gameStopped = "PLAYING".equals(leftRoom.gameState);
                        leftRoom.roomMembers.removeElement(this);
                        ready = false;
                        currentRoom = null;
                        leftRoom.ResetGameData();
                        if (leftRoom.roomMembers.isEmpty()) {
                            rooms.removeElement(leftRoom);
                            roomRemoved = true;
                        }
                    }
                }
                if (leaveBlocked) {
                    WriteOne("/ERROR ROOM_LEAVE LEAVE_NOT_ALLOWED\n");
                    return;
                }
                String message = "[" + leftRoom.roomID + "] " + UserName + "님이 "
                        + leftRoom.roomID + "에서 퇴장하셨습니다.";
                if (notifySelf) {
                    message += "\n";
                } else {
                    message += " (접속 종료)\n";
                }
                String roomMessage = message;
                if (gameStopped) {
                    roomMessage += "[" + leftRoom.roomID
                            + "] 참가자 퇴장으로 진행을 중단하고 대기 상태로 돌아갑니다.\n";
                    AppendText("[" + leftRoom.roomID + "] 방 상태: WAITING (참가자 퇴장)");
                }
                roomMessage += "[" + leftRoom.roomID + "] 참가자 변경으로 준비 상태를 초기화했습니다.\n";
                WriteRoom(leftRoom, roomMessage);
                if (gameStopped) {
                    gameService.WriteTurnTime(leftRoom);
                    WriteRoom(leftRoom, "/GAME_ABORT " + leftRoom.roomID + " PLAYER_LEFT " + UserName + "\n");
                }
                WriteRoomState(leftRoom);
                AppendText(message.trim());
                if (notifySelf) {
                    WriteOne("/ROOM_LEFT " + leftRoom.roomID + "\n");
                    WriteOne("[로비] " + leftRoom.roomID + "에서 퇴장했습니다. 서버 접속은 유지됩니다.\n");
                }
                if (roomRemoved) AppendText("빈 방 " + leftRoom.roomID + "을 삭제했습니다.");
            }
        }

        public void run() {
            if (!Login()) {
                logout();
                return;
            }
            while (!loggedOut) {
                try {
                    String msg = dis.readUTF(); 
                    msg = msg.trim();   //msg를 가져와 trim 메소드를 사용하여 앞뒤의 공백을 제거
                    AppendText(msg); // server 화면에 출력
                    
                    String[] args = msg.split("\\s+"); // 연속 공백도 하나의 구분자로 처리
                    if (args.length < 2) {
                        WriteOne("메시지 또는 명령어를 입력해 주세요.\n");
                        continue; // 빈 입력으로 사용자 스레드가 종료되지 않게 함
                    }
                    
                    // 명령어 처리
                    switch (args[1]) {
                        case "/exit": // 종료 명령
                            logout(); // 사용자 로그아웃 처리
                            return; // 스레드 종료

                        case "/list": // 접속자 목록 보기
                            String userList = "**현재 사용자 목록**\n";
                            synchronized (user_vc) {
                                for (int i = 0; i < user_vc.size(); i++) {
                                    userList += "- " + user_vc.get(i).UserName + "\n";
                                }
                            }
                            WriteOne(userList);
                            break;

                        case "/to": // 귓속말 처리, [홍길동] /to 신데렐라 안녕~ 반갑다. ^^\n
                            if (args.length < 4) {
                                WriteOne("받는 사람과 전달할 내용을 확인해 주세요.\n");
                                AppendText("사용법: /to [username] [message]");
                                break;
                            }
                            String targetUser = args[2];
                            String privateMessage = "";
                            for (int i = 3; i < args.length; i++) {
                                privateMessage += args[i];
                                if (i < args.length - 1) privateMessage += " ";
                            }
                            boolean found = false;
                            Vector<UserService> users;
                            synchronized (user_vc) {
                                users = new Vector<>(user_vc);
                            }
                            for (int i = 0; i < users.size(); i++) {
                                UserService user = users.get(i);
                                if (user.UserName.equals(targetUser)) {
                                    user.WriteOne("[" + UserName + "님의 귓속말] " + privateMessage + "\n");
                                    WriteOne("[" + UserName + "님의 귓속말] " + privateMessage + "\n");
                                    found = true;
                                    break;
                                }
                            }
                            if (!found) {
                                WriteOne("사용자 " + targetUser + "를 찾을 수 없습니다.\n");
                            }
                            break;

                        case "/ROOM_CREATE":    
                            if (args.length < 3) {
                                WriteOne("/ERROR ROOM_CREATE BAD_FORMAT\n");
                                AppendText("사용법: /ROOM_CREATE 방이름");
                            	break;
                            }
                            
                            GameRoom gameRoom = null;
                            synchronized (rooms) {
                                if (currentRoom == null && !loggedOut) {
                                    gameRoom = new GameRoom(issueRoomID(), args[2]);
                                    rooms.add(gameRoom);
                                    currentRoom = gameRoom;
                                    gameRoom.roomMembers.add(this);
                                }
                            }
                            if (gameRoom == null) {
                                WriteOne("/ERROR ROOM_CREATE ALREADY_IN_ROOM\n");
                                WriteOne("이미 방에 입장해 있습니다. 현재 방에서 먼저 나가 주세요.\n");
                                break;
                            }
                            WriteOne("/ROOM_CREATED " + gameRoom.roomID + " " + gameRoom.roomName + "\n");
                            WriteOne("/ROOM_ENTERED " + gameRoom.roomID + " " + gameRoom.roomName + "\n");
                            WriteOne("방 생성 완료. \n 방 이름: " + gameRoom.roomName
                                    + "\n방 ID: " + gameRoom.roomID + "\n");
                            String createMessage = "[" + gameRoom.roomID + "] " + UserName
                                    + "님이 " + gameRoom.roomID + "에 입장하셨습니다.\n";
                            WriteRoom(gameRoom, createMessage);
                            AppendText(createMessage.trim());
                            WriteRoomState(gameRoom);
                            break;
                        
                        case "/ROOM_ENTER":
                            if (args.length < 3) {
                                WriteOne("/ERROR ROOM_ENTER BAD_FORMAT\n");
                                AppendText("사용법: /ROOM_ENTER 방ID");
                                break;
                            }

                            GameRoom enteredRoom = null;
                            boolean alreadyInRoom;
                            boolean roomFull = false;
                            boolean gameInProgress = false;
                            synchronized (rooms) {
                                alreadyInRoom = currentRoom != null;
                                if (!alreadyInRoom && !loggedOut) {
                                    for (int i = 0; i < rooms.size(); i++) {
                                        GameRoom targetRoom = rooms.get(i);
                                        if (args[2].equals(targetRoom.roomID)) {
                                            if (!targetRoom.gameState.equals("WAITING")) {
                                                gameInProgress = true;
                                                break;
                                            }
                                            if (targetRoom.roomMembers.size() >= ROOM_CAPACITY) {
                                                roomFull = true;
                                                break;
                                            }
                                            enteredRoom = targetRoom;
                                            currentRoom = enteredRoom;
                                            enteredRoom.roomMembers.add(this);
                                            for (int j = 0; j < enteredRoom.roomMembers.size(); j++) {
                                                enteredRoom.roomMembers.get(j).ready = false;
                                            }
                                            break;
                                        }
                                    }
                                }
                            }
                            if (alreadyInRoom) {
                                WriteOne("/ERROR ROOM_ENTER ALREADY_IN_ROOM\n");
                                WriteOne("이미 방에 입장해 있습니다. 현재 방에서 먼저 나가 주세요.\n");
                            } else if (gameInProgress) {
                                WriteOne("/ERROR ROOM_ENTER GAME_IN_PROGRESS\n");
                                WriteOne("입장 실패: " + args[2] + " 방은 게임 진행 중입니다.\n");
                            } else if (roomFull) {
                                WriteOne("/ERROR ROOM_ENTER ROOM_FULL\n");
                                WriteOne("입장 실패: " + args[2] + " 방의 정원이 찼습니다. (정원 "
                                        + ROOM_CAPACITY + "명)\n");
                            } else if (enteredRoom == null) {
                                WriteOne("/ERROR ROOM_ENTER ROOM_NOT_FOUND\n");
                                WriteOne("입장 실패: " + args[2] + " 방이 존재하지 않습니다. 방 목록을 확인해 주세요.\n");
                            } else {
                                WriteOne("/ROOM_ENTERED " + enteredRoom.roomID + " " + enteredRoom.roomName + "\n");
                                String enterMessage = "[" + enteredRoom.roomID + "] " + UserName
                                        + "님이 " + enteredRoom.roomID + "에 입장하셨습니다.\n";
                                WriteRoom(enteredRoom, enterMessage);
                                WriteRoom(enteredRoom, "[" + enteredRoom.roomID
                                        + "] 참가자 변경으로 준비 상태를 초기화했습니다.\n");
                                AppendText(enterMessage.trim());
                                WriteRoomState(enteredRoom);
                            }
                            break;

                        case "/ROOM_LIST":
                            ShowRoomList();
                            break;
                            
                        case "/READY":
                            if (args.length != 3
                                    || (!args[2].equals("1") && !args[2].equals("0"))) {
                                WriteOne("/ERROR READY BAD_FORMAT\n");
                                AppendText("사용법: /READY 1 (준비), /READY 0 (준비 취소)");
                                break;
                            }
                            ChangeReady(args[2].equals("1"));
                            break;

                        case "/PLACE_JOKER":
                            if (args.length != 4) {
                                WriteOne("/ERROR PLACE_JOKER BAD_FORMAT\n");
                                break;
                            }
                            int slot;
                            try {
                                slot = Integer.parseInt(args[3]);
                            } catch (NumberFormatException e) {
                                WriteOne("/ERROR PLACE_JOKER BAD_FORMAT\n");
                                break;
                            }
                            gameService.RequestPlaceJoker(this, args[2], slot);
                            break;

                        case "/DRAW":
                            if (args.length != 3) {
                                WriteOne("/ERROR DRAW BAD_FORMAT\n");
                                break;
                            }
                            try {
                                gameService.RequestDraw(this, Integer.parseInt(args[2]));
                            } catch (NumberFormatException e) {
                                WriteOne("/ERROR DRAW BAD_FORMAT\n");
                            }
                            break;

                        case "/HINT":
                            if (args.length != 3) {
                                WriteOne("/ERROR HINT BAD_FORMAT\n");
                                break;
                            }
                            gameService.RequestHint(this, args[2]);
                            break;

                        case "/GUESS":
                            if (args.length != 4) {
                                WriteOne("/ERROR GUESS BAD_FORMAT\n");
                                break;
                            }
                            gameService.RequestGuess(this, args[2], args[3]);
                            break;

                        case "/PLACE_DRAWN":
                            if (args.length != 3) {
                                WriteOne("/ERROR PLACE_DRAWN BAD_FORMAT\n");
                                break;
                            }
                            try {
                                gameService.RequestPlaceDrawnCard(this, Integer.parseInt(args[2]));
                            } catch (NumberFormatException e) {
                                WriteOne("/ERROR PLACE_DRAWN BAD_FORMAT\n");
                            }
                            break;

                        case "/TURN_END":
                            if (args.length != 2) {
                                WriteOne("/ERROR TURN_END BAD_FORMAT\n");
                                break;
                            }
                            gameService.RequestTurnEnd(this);
                            break;

                        case "/REVEAL_PENALTY":
                            if (args.length != 3) {
                                WriteOne("/ERROR REVEAL_PENALTY BAD_FORMAT\n");
                                break;
                            }
                            gameService.RequestRevealPenalty(this, args[2]);
                            break;

                        case "/ROOM_LEAVE":
                            LeaveRoom(true);
                            break;
                            
                            
                        default: // 일반 메시지 처리
                            if (args[1].startsWith("/")) {
                                WriteOne("/ERROR COMMAND UNKNOWN_COMMAND\n");
                                AppendText("알 수 없는 명령어입니다. /ROOM_LIST, /ROOM_CREATE, /ROOM_ENTER, /ROOM_LEAVE, "
                                        + "/READY, /PLACE_JOKER, /DRAW 더미슬롯번호, /HINT 카드ID, /GUESS, /PLACE_DRAWN, /TURN_END, /REVEAL_PENALTY를 확인해 주세요.\n");
                            } else {
                                GameRoom chatRoom;
                                synchronized (rooms) { chatRoom = currentRoom; }
                                if (chatRoom == null) {
                                    String text = msg.substring(msg.indexOf(' ') + 1).trim();
                                    WriteLobby("/LOBBY_CHAT " + UserName + " " + text + "\n");
                                } else WriteRoom(chatRoom, msg + "\n");
                            }
                            break;
                    }
                    
                    
                } catch (IOException e) {
                    AppendText("dis.readUTF() error");
                    logout(); // /exit와 창 닫기 모두 같은 정리 순서를 사용
                    break;
                }
            }
        }
    }
}
