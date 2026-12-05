//JavaChatServer.java (Java Chatting Server)

import java.awt.EventQueue;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Collections;
import java.util.StringJoiner;
import java.util.Vector;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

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
    private Socket client_socket; // accept() 에서 생성된 client 소켓, AcceptServer에서 지역변수로 선언해도 됩니다. 
    private Vector<UserService> UserVec = new Vector<>(); // 연결된 사용자를 저장할 벡터, ArrayList와 같이 동적 배열을 만들어주는 컬렉션 객체
    private static final int BUF_LEN = 128; // Windows 처럼 BUF_LEN 을 정의

    private Vector<GameRoom> rooms = new Vector<>();
    private final ExecutorService lobbySender = Executors.newSingleThreadExecutor();
    private static final int ROOM_CAPACITY = 2; // 우선 2인 게임 기준
    private static final int INITIAL_CARD_COUNT = 6; // 팀원 카드 테스트와 동일한 초기 배분 수
    private static final int INITIAL_JOKER_PLACEMENT_SECONDS = 10;
    private static final long TURN_LIMIT_NANOS = TimeUnit.SECONDS.toNanos(60);
    private static final long CORRECT_GUESS_EXTENSION_NANOS = TimeUnit.SECONDS.toNanos(20);
    private static final String PLACING_JOKERS = "PLACING_JOKERS";
    private static final String GUESS_NO_DRAW = "GUESS_NO_DRAW";
    private static final String CHOOSE_PENALTY = "CHOOSE_PENALTY";
    private static final String TURN_FINISHED = "TURN_FINISHED";
    private static final String GAME_FINISHED = "FINISHED";
    private final ScheduledExecutorService jokerPlacementScheduler = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "initial-joker-placement");
        thread.setDaemon(true);
        return thread;
    });
    private final ScheduledExecutorService turnScheduler = createTurnScheduler();

    private static ScheduledExecutorService createTurnScheduler() {
        ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(2, task -> {
            Thread thread = new Thread(task, "turn-timeout");
            thread.setDaemon(true);
            return thread;
        });
        scheduler.setRemoveOnCancelPolicy(true);
        return scheduler;
    }

    private int nextRoomNumber = 1;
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
                    client_socket = socket.accept(); // accept가 일어나기 전까지는 무한 대기중
                    AppendText("새로운 참가자 from " + client_socket);
                    // User 당 하나씩 Thread 생성
                    UserService new_user = new UserService(client_socket);
                    if (!new_user.loggedOut) {
                        UserVec.add(new_user); // 정상 접속한 사용자만 배열에 추가
                        AppendText("사용자 입장. 현재 참가자 수 " + UserVec.size());
                        new_user.start(); // 만든 객체의 스레드 실행
                    }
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

    // 참가자의 접속 정보와 카드 정보를 함께 보관한다.
    class GamePlayer {
        String playerId;
        UserService user;
        Vector<Card> hand = new Vector<>();
        Vector<Card> unplacedJokers = new Vector<>(); // 아직 위치를 정하지 않은 초기 조커
        Card drawnCard = null; // 새로 가져온 카드는 아직 기존 패에 넣지 않는다.
        int selectedDrawnSlot = -1; // 턴 종료 때 사용할 0부터 시작하는 삽입 위치
        boolean eliminated;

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
                int drawnKey = CardTest.getSortKey(drawnCard);
                for (int i = 0; i < hand.size(); i++) {
                    Card card = hand.get(i);
                    if ("JOKER".equals(card.getConsonant())) continue;
                    if (CardTest.getSortKey(card) > drawnKey) {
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
        private String roomID;
        private String roomName;
        private Vector<UserService> roomMembers = new Vector<>();
        String gameState = "WAITING"; // WAITING: 대기, PLAYING: 진행 중, FINISHED: 종료
        String winnerPlayerId = "";
        Vector<GamePlayer> gamePlayers = new Vector<>();
        Vector<Card> deck = new Vector<>();
        Card[] deckSlots = new Card[0]; // 더미의 1번 칸은 인덱스 0, 뽑힌 칸은 null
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

    	public static Vector<Card> createDeck() {
    	    // 배열과 목록 선언부터 Collections.shuffle(deck)까지 옮기기
    	    // 생성 중에 넣었던 출력문은 제외
    		Vector<Card> deck = new Vector<>();

    		String[] consonants = { "ㄱ", "ㄴ", "ㄷ", "ㄹ", "ㅁ", "ㅂ", "ㅅ", "ㅇ", "ㅈ", "ㅊ", "ㅋ", "ㅌ", "ㅍ", "ㅎ" };
    		String[] colors = { "BLACK", "WHITE" };
    		
    		Vector<String> cardIds = new Vector<>();
    		
    		for(int i = 1; i < 31; i++) {
    			
    			cardIds.add("C" + i);
    		}
    		Collections.shuffle(cardIds);
    		
    		for (int i = 0; i < consonants.length * colors.length; i++) {
    		    int consonantIndex = i / colors.length;
    		    int colorIndex = i % colors.length;
    		    
    		    Card card = new Card(cardIds.get(i), consonants[consonantIndex], colors[colorIndex]);
    		    deck.add(card);
    		}
    		
    		Card blackJoker = new Card(cardIds.get(28), "JOKER", "BLACK");
    		Card whiteJoker = new Card(cardIds.get(29), "JOKER", "WHITE");
    		
    	    deck.add(blackJoker);
    	    deck.add(whiteJoker);
    		
    	    Collections.shuffle(deck);
    		
    	    return deck;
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
            deck.clear();
            deckSlots = new Card[0];
            for (int i = 0; i < gamePlayers.size(); i++) {
                GamePlayer player = gamePlayers.get(i);
                player.hand.clear();
                player.unplacedJokers.clear();
                player.drawnCard = null;
                player.selectedDrawnSlot = -1;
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
    	
        private InputStream is;
        private OutputStream os;
        private DataInputStream dis;
        private DataOutputStream dos;
        private Socket client_socket;
        private Vector<UserService> user_vc;
        private String UserName = "";
        
        
        private GameRoom currentRoom = null;
        private boolean ready = false; // 현재 사용자의 준비 상태
        private volatile boolean loggedOut = false; // 송수신 양쪽에서 종료가 감지돼도 한 번만 정리

         public UserService(Socket client_socket) {

            this.client_socket = client_socket;
            this.user_vc = UserVec;
            try {
                is = client_socket.getInputStream();
                dis = new DataInputStream(is);
                os = client_socket.getOutputStream();
                dos = new DataOutputStream(os);
                String line1 = dis.readUTF();
                String[] msg = line1.trim().split("\\s+");
                if (msg.length != 2 || !msg[0].equals("/login")) {
                    throw new IOException("잘못된 로그인 형식");
                }
                UserName = msg[1].trim();
                AppendText("새로운 참가자 " + UserName + " 입장.");
                WriteOne("Welcome to Java chat server\n");
                WriteOne(UserName + "님 환영합니다.\n");
                String br_msg = "[서버] " + UserName + "님이 접속하셨습니다.\n";
                WriteAll(br_msg);
            } catch (IOException e) {
                AppendText("userService error");
                logout();
            }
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

        //모든 다중 클라이언트에게 순차적으로 채팅 메시지 전달
        public void WriteAll(String str) {  
            Vector<UserService> users;
            synchronized (user_vc) {
                users = new Vector<>(user_vc); // 전송 중 접속자가 나가도 순회가 흔들리지 않게 복사
            }
            for (int i = 0; i < users.size(); i++) {
                UserService user = users.get(i);
                user.WriteOne(str);
            }
        }
        
        public void WriteRoom(String str) {  
        	
            GameRoom room;
            synchronized (rooms) {
                room = currentRoom;
            }
            if (room == null) {
                WriteOne("[로비] 먼저 방에 입장해 주세요. /ROOM_LIST로 방을 확인할 수 있습니다.\n");
                return;
            }
            WriteRoom(room, str);
        }

        // 방을 나간 뒤에도 남은 참가자에게 알림을 보낼 수 있도록 방을 매개변수로 받음
        public void WriteRoom(GameRoom room, String str) {
            Vector<UserService> members;
            synchronized (rooms) {
                members = new Vector<>(room.roomMembers);
            }
            for (int i = 0; i < members.size(); i++) {
                UserService user = members.get(i);
                user.WriteOne(str);
            }
        }

        private void WriteLobby(String message) {
            Vector<UserService> users;
            synchronized (user_vc) {
                users = new Vector<>(user_vc);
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
                if (rooms.isEmpty()) guide += "생성된 방이 없습니다. /ROOM_CREATE 방이름으로 만들어 주세요.\n";
                for (GameRoom room : rooms) {
                    data += "/ROOM_INFO " + room.roomID + " " + room.roomName + " "
                            + room.roomMembers.size() + " " + ROOM_CAPACITY + " " + room.gameState + "\n";
                    String state = "대기 중";
                    if (room.gameState.equals("PLAYING")) state = "게임 진행 중";
                    if (room.gameState.equals(GAME_FINISHED)) state = "게임 종료";
                    guide += room.roomID + " | 방 이름: " + room.roomName + " | 인원: "
                            + room.roomMembers.size() + "/" + ROOM_CAPACITY + "명 | 상태: " + state + "\n";
                }
            }
            data += "/ROOM_LIST_END\n";
            if (withGuide) return guide + data;
            return data;
        }

        public void ShowRoomList() {
            lobbySender.execute(new Runnable() {
                public void run() { WriteOne(RoomListMessage(true)); }
            });
        }

        // 방 상태를 바꾸는 작업과 로비 전체에 전송하는 작업을 나눈다.
        private void UpdateLobbyRooms() {
            lobbySender.execute(new Runnable() {
                public void run() { WriteLobby(RoomListMessage(false)); }
            });
        }

        // 방 전체 정보를 한 묶음으로 보내 참가자 목록과 준비 표시를 갱신한다.
        public void WriteRoomState(GameRoom room) {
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
            UpdateLobbyRooms();
        }

        public void ChangeReady(boolean isReady) {
            GameRoom room;
            int readyCount = 0;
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
                    for (int i = 0; i < room.roomMembers.size(); i++) {
                        if (room.roomMembers.get(i).ready) {
                            readyCount++;
                        }
                    }
                    allReady = room.roomMembers.size() == ROOM_CAPACITY
                            && readyCount == ROOM_CAPACITY;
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
            message += " (준비 " + readyCount + "/" + ROOM_CAPACITY + ")\n";
            WriteRoom(room, message);
            WriteRoomState(room);
            if (allReady) {
                StartGame(room);
            }
        }

        public GamePlayer FindPlayer(GameRoom room, UserService user) {
            for (int i = 0; i < room.gamePlayers.size(); i++) {
                GamePlayer player = room.gamePlayers.get(i);
                if (player.user == user) return player;
            }
            return null;
        }

        // 전원 준비 확인과 상태 변경을 묶어 같은 방이 두 번 시작하지 않게 한다.
        public void StartGame(GameRoom room) {
            if (room == null) return;
            synchronized (room) {
                Vector<GamePlayer> players;
                long gameId;
                synchronized (rooms) {
                    if (currentRoom != room || loggedOut) return;
                    if (!room.gameState.equals("WAITING")) return;
                    if (room.roomMembers.size() != ROOM_CAPACITY) return;
                    for (int i = 0; i < room.roomMembers.size(); i++) {
                        UserService user = room.roomMembers.get(i);
                        if (!user.ready || user.loggedOut) return;
                    }
                    room.gamePlayers.clear();
                    for (int i = 0; i < room.roomMembers.size(); i++) {
                        room.gamePlayers.add(new GamePlayer("P" + (i + 1), room.roomMembers.get(i)));
                    }
                    room.deck = GameRoom.createDeck();
                    CardTest.dealInitialCards(room.deck, room.gamePlayers.get(0).hand,
                            room.gamePlayers.get(1).hand, INITIAL_CARD_COUNT);
                    room.deckSlots = room.deck.toArray(new Card[0]);
                    for (int i = 0; i < room.gamePlayers.size(); i++) {
                        GamePlayer player = room.gamePlayers.get(i);
                        Vector<Card> normalCards = new Vector<>();
                        CardTest.prepareInitialHand(player.hand, normalCards, player.unplacedJokers);
                        player.hand = normalCards;
                    }
                    gameId = ++room.gameId;
                    room.turnPhase = PLACING_JOKERS;
                    room.gameState = "PLAYING";
                    players = new Vector<>(room.gamePlayers);
                }
                WriteRoomState(room);
                WriteRoom(room, "[" + room.roomID
                        + "] 모든 참가자가 준비되어 카드를 배분했습니다.\n");
                for (int i = 0; i < players.size(); i++) {
                    GamePlayer player = players.get(i);
                    player.user.WriteOne("/GAME_START " + room.roomID + " " + player.playerId
                            + " " + players.size() + " " + INITIAL_CARD_COUNT + "\n");
                    player.user.WriteOne("[" + room.roomID + "] 이번 판의 참가자 ID는 "
                            + player.playerId + "입니다.\n");
                }
                for (int i = 0; i < players.size(); i++) {
                    GamePlayer player = players.get(i);
                    WriteRoom(room, "/PLAYER " + room.roomID + " " + player.playerId
                            + " " + player.user.UserName + "\n");
                    WriteHand(room, player, player);
                    for (int j = 0; j < player.unplacedJokers.size(); j++) {
                        WriteOwnCard(room, player, player.unplacedJokers.get(j), "UNPLACED", 0);
                    }
                    player.user.WriteOne("[" + room.roomID + "] 초기 카드 " + INITIAL_CARD_COUNT
                            + "장: 일반 " + player.hand.size() + "장, 배치 전 조커 "
                            + player.unplacedJokers.size() + "장.\n");
                }
                WriteDeckState(room);
                // 카드 전송 중 접속이 끊겨 방이 초기화되면 예약하지 않는다.
                if (room.gameId != gameId) return;
                room.jokerPlacementDeadlineNanos = System.nanoTime()
                        + TimeUnit.SECONDS.toNanos(INITIAL_JOKER_PLACEMENT_SECONDS);
                room.jokerPlacementTask = jokerPlacementScheduler.schedule(
                        () -> FinishInitialJokerPlacement(room, gameId),
                        INITIAL_JOKER_PLACEMENT_SECONDS, TimeUnit.SECONDS);
                WriteRoom(room, "/JOKER_PLACEMENT " + room.roomID + " " + INITIAL_JOKER_PLACEMENT_SECONDS + "\n");
                WriteRoom(room, "[" + room.roomID + "] " + INITIAL_JOKER_PLACEMENT_SECONDS
                        + "초 동안 /PLACE_JOKER 카드ID 슬롯으로 조커를 배치할 수 있습니다. 슬롯은 0부터 시작합니다.\n");
                AppendText("[" + room.roomID + "] 방 상태: WAITING -> PLAYING (초기 배분 완료)");
            }
        }

        private void FinishInitialJokerPlacement(GameRoom room, long gameId) {
            synchronized (room) {
                Vector<GamePlayer> players;
                synchronized (rooms) {
                    if (room.gameId != gameId || !rooms.contains(room)
                            || !"PLAYING".equals(room.gameState) || !PLACING_JOKERS.equals(room.turnPhase)) return;
                    for (GamePlayer player : room.gamePlayers) {
                        if (player.user.loggedOut) return;
                    }
                    players = new Vector<>(room.gamePlayers);
                    room.jokerPlacementTask = null;
                }

                for (GamePlayer player : players) {
                    if (player.unplacedJokers.isEmpty()) continue;
                    while (!player.unplacedJokers.isEmpty()) {
                        String cardId = player.unplacedJokers.firstElement().getCardId();
                        int slot = ThreadLocalRandom.current().nextInt(player.hand.size() + 1);
                        player.placeInitialJoker(cardId, slot);
                    }
                    WriteHand(room, player, player);
                    if (room.gameId != gameId) return;
                }

                for (GamePlayer owner : players) {
                    for (GamePlayer recipient : players) {
                        if (recipient != owner) WriteHand(room, owner, recipient);
                        if (room.gameId != gameId) return;
                    }
                }
                OnInitialPlacementComplete(room);
            }
        }

        // 초기 손패 전송 직후 첫 차례를 시작한다.
        private void OnInitialPlacementComplete(GameRoom room) {
            int firstIndex = ThreadLocalRandom.current().nextInt(room.gamePlayers.size());
            GamePlayer firstPlayer = room.gamePlayers.get(firstIndex);
            BeginTurn(room, firstPlayer);
            long gameId = room.gameId;
            WriteDeckState(room);
            if (room.gameId != gameId) return;
            WriteRoom(room, TurnMessage(room));
            if (room.gameId != gameId) return;
            WriteTurnTime(room);
            if (room.gameId != gameId) return;
            WriteRoom(room, "[" + room.roomID + "] 첫 차례는 " + firstPlayer.user.UserName
                    + "님(" + firstPlayer.playerId + ")입니다. "
                    + (GUESS_NO_DRAW.equals(room.turnPhase)
                        ? "남은 카드가 없어 /GUESS 카드ID 자음으로 바로 추리합니다.\n"
                        : "/DRAW 더미슬롯번호로 카드 한 장을 가져올 수 있습니다. 번호는 1부터 시작합니다.\n"));
        }

        private void WriteDeckState(GameRoom room) {
            int black = 0;
            int white = 0;
            int total;
            long gameId;
            StringJoiner slots = new StringJoiner(",");
            synchronized (rooms) {
                total = room.deck.size();
                gameId = room.gameId;
                if (room.turnPhase.equals(PLACING_JOKERS)) {
                    black = -1;
                    white = -1;
                } else {
                    for (Card card : room.deckSlots) {
                        if (card == null) {
                            slots.add("EMPTY");
                        } else {
                            slots.add(card.getColor());
                            if (card.getColor().equals("BLACK")) black++;
                            else white++;
                        }
                    }
                }
            }
            // 초기 조커 배치 중에는 슬롯 색상 목록 자체를 보내지 않는다.
            WriteRoom(room, "/DECK_COUNT " + room.roomID + " " + total + "\n"
                    + "/DECK_STATE " + room.roomID + " " + gameId + " " + total
                    + " " + black + " " + white + (slots.length() == 0 ? "" : " " + slots) + "\n");
        }

        private String TurnMessage(GameRoom room) {
            return "/TURN " + room.roomID + " " + room.turnPlayerId + " " + room.turnPhase + "\n";
        }

        // 차례 시작과 시간 변경 때 전송한다. 초 단위 표시는 클라이언트에서 줄여 나간다.
        private void WriteTurnTime(GameRoom room) {
            long remainingSeconds = 0;
            if ("PLAYING".equals(room.gameState) && !TURN_FINISHED.equals(room.turnPhase)
                    && room.turnTimeoutTask != null) {
                long remainingNanos = room.turnDeadlineNanos - System.nanoTime();
                if (remainingNanos > 0) {
                    long oneSecond = TimeUnit.SECONDS.toNanos(1);
                    remainingSeconds = (remainingNanos + oneSecond - 1) / oneSecond;
                }
            }
            String playerId = room.turnPlayerId;
            if (playerId.isEmpty()) playerId = "NONE";
            WriteRoom(room, "/TURN_TIME " + room.roomID + " " + playerId
                    + " " + remainingSeconds + "\n");
        }

        private void WriteHand(GameRoom room, GamePlayer owner, GamePlayer recipient) {
            for (int i = 0; i < owner.hand.size(); i++) {
                WriteCard(room, owner, recipient, owner.hand.get(i), "HAND", i + 1);
            }
        }

        public void WriteOwnCard(GameRoom room, GamePlayer player, Card card, String place, int slot) {
            WriteCard(room, player, player, card, place, slot);
        }

        private void WriteCard(GameRoom room, GamePlayer owner, GamePlayer recipient, Card card, String place, int slot) {
            int opened = card.isOpened() ? 1 : 0;
            String consonant = recipient == owner || card.isOpened() ? card.getConsonant() : "?";
            recipient.user.WriteOne("/CARD " + room.roomID + " " + owner.playerId + " "
                    + card.getCardId() + " " + card.getColor() + " " + consonant
                    + " " + opened + " " + place + " " + slot + "\n");
        }

        public void RequestPlaceJoker(String cardId, int slot) {
            GameRoom room;
            synchronized (rooms) {
                room = currentRoom;
            }

            if (room == null) {
                WriteOne("/ERROR PLACE_JOKER NOT_IN_ROOM\n");
                return;
            }

            synchronized (room) {
                String errorCode = null;
                GamePlayer player;

                synchronized (rooms) {
                    if (currentRoom != room || loggedOut) {
                        return;
                    }

                    player = FindPlayer(room, this);

                    if (GAME_FINISHED.equals(room.gameState)) {
                        errorCode = "GAME_FINISHED";
                    } else if (player == null) {
                        errorCode = "NOT_A_PLAYER";
                    } else if (player.eliminated) {
                        errorCode = "PLAYER_ELIMINATED";
                    } else if (!PLACING_JOKERS.equals(room.turnPhase)) {
                        errorCode = "NOT_PLACING_JOKERS";
                    } else if (System.nanoTime() - room.jokerPlacementDeadlineNanos >= 0) {
                        errorCode = "PLACEMENT_EXPIRED";
                    } else if (!player.placeInitialJoker(cardId, slot)) {
                        errorCode = "INVALID_PLACEMENT";
                    }
                }

                if (errorCode != null) {
                    WriteOne("/ERROR PLACE_JOKER " + errorCode + "\n");
                    return;
                }

                // 조커를 삽입하면 뒤쪽 카드의 위치도 바뀌므로 손패를 다시 보낸다.
                WriteHand(room, player, player);
                WriteOne("조커를 배치했습니다.\n");
            }
        }

        public void RequestDraw(int deckSlot) {
            GameRoom room;
            synchronized (rooms) {
                room = currentRoom;
            }
            if (room == null) {
                WriteOne("/ERROR DRAW NOT_IN_ROOM\n");
                WriteOne("[로비] 방에 입장한 뒤 요청해 주세요.\n");
                return;
            }
            synchronized (room) {
                String errorCode = "";
                String errorMessage = "";
                GamePlayer player;
                synchronized (rooms) {
                    if (loggedOut || currentRoom != room) return;
                    player = FindPlayer(room, this);
                    if (GAME_FINISHED.equals(room.gameState)) {
                        errorCode = "GAME_FINISHED";
                        errorMessage = "이미 종료된 판입니다.";
                    } else if (!room.gameState.equals("PLAYING")) {
                        errorCode = "GAME_NOT_STARTED";
                        errorMessage = "두 명 모두 준비한 뒤 요청해 주세요.";
                    } else if (player == null) {
                        errorCode = "NOT_A_PLAYER";
                        errorMessage = "이번 판의 참가자가 아닙니다.";
                    } else if (player.eliminated) {
                        errorCode = "PLAYER_ELIMINATED";
                        errorMessage = "이번 판에서 탈락했습니다.";
                    } else if (PLACING_JOKERS.equals(room.turnPhase)) {
                        errorCode = "PLACING_JOKERS";
                        errorMessage = "초기 조커 배치가 끝난 뒤 카드를 가져올 수 있습니다.";
                    } else if (!room.turnPlayerId.equals(player.playerId)) {
                        errorCode = "NOT_YOUR_TURN";
                        errorMessage = "본인의 차례에만 요청할 수 있습니다.";
                    } else if (TURN_FINISHED.equals(room.turnPhase)) {
                        errorCode = TURN_FINISHED;
                        errorMessage = "이미 종료한 차례입니다.";
                    } else if (IsTurnExpired(room, System.nanoTime())) {
                        errorCode = "TURN_EXPIRED";
                        errorMessage = "차례의 제한 시간이 끝났습니다.";
                    } else if (GUESS_NO_DRAW.equals(room.turnPhase)) {
                        errorCode = "DECK_EMPTY";
                        errorMessage = "남은 카드가 없어 바로 추리할 수 있습니다.";
                    } else if (CHOOSE_PENALTY.equals(room.turnPhase)) {
                        errorCode = "PENALTY_REQUIRED";
                        errorMessage = "/REVEAL_PENALTY 카드ID로 공개할 자기 카드를 선택해 주세요.";
                    } else if (!room.turnPhase.equals("WAIT_DRAW")) {
                        errorCode = "ALREADY_DRAWN";
                        errorMessage = "이번 차례에 이미 카드를 가져왔습니다.";
                    } else if (deckSlot < 1 || deckSlot > room.deckSlots.length) {
                        errorCode = "INVALID_SLOT";
                        errorMessage = "더미 슬롯 번호가 범위를 벗어났습니다.";
                    } else if (room.deckSlots[deckSlot - 1] == null) {
                        errorCode = "EMPTY_SLOT";
                        errorMessage = "이미 카드를 뽑은 더미 슬롯입니다.";
                    } else {
                        Card card = room.deckSlots[deckSlot - 1];
                        room.deck.remove(card);
                        room.deckSlots[deckSlot - 1] = null;
                        player.drawnCard = card;
                        player.selectedDrawnSlot = -1;
                        room.guessedCorrectlyThisTurn = false;
                        room.turnPhase = "DRAW_DONE";
                    }
                }
                if (!errorCode.isEmpty()) {
                    WriteOne("/ERROR DRAW " + errorCode + "\n");
                    WriteOne("[" + room.roomID + "] " + errorMessage + "\n");
                    return;
                }
                long gameId = room.gameId;
                WriteCardToPlayers(room, player, player.drawnCard, "DRAWN", 0);
                if (room.gameId != gameId) return;
                WriteDrawnCardSlots(room, player);
                WriteOne("[" + room.roomID
                        + "] /GUESS 카드ID 자음으로 추리하고 /PLACE_DRAWN 슬롯으로 턴 종료 시 넣을 위치를 선택할 수 있습니다.\n");
                WriteDeckState(room);
                WriteRoom(room, TurnMessage(room));
                AppendText("[" + room.roomID + "] " + UserName + "의 카드 한 장 가져오기 완료");
            }
        }

        private void WriteDrawnCardSlots(GameRoom room, GamePlayer player) {
            if (player.drawnCard == null) return;

            StringJoiner slots = new StringJoiner(" ");
            for (int slot : player.validDrawnCardSlots()) slots.add(Integer.toString(slot));
            player.user.WriteOne("/DRAWN_SLOTS " + room.roomID + " " + player.drawnCard.getCardId() + " " + slots + "\n");
        }

        // 방 잠금 상태에서 추리, 위치 선택, 턴 종료에 공통으로 적용한다.
        private String GetTurnActionError(GameRoom room, GamePlayer player) {
            if (GAME_FINISHED.equals(room.gameState)) return "GAME_FINISHED";
            if (!"PLAYING".equals(room.gameState)) return "GAME_NOT_STARTED";
            if (player == null) return "NOT_A_PLAYER";
            if (player.eliminated) return "PLAYER_ELIMINATED";
            if (PLACING_JOKERS.equals(room.turnPhase)) return "PLACING_JOKERS";
            if (!player.playerId.equals(room.turnPlayerId)) return "NOT_YOUR_TURN";
            if (TURN_FINISHED.equals(room.turnPhase)) return TURN_FINISHED;
            if (IsTurnExpired(room, System.nanoTime())) return "TURN_EXPIRED";
            return null;
        }

        public void RequestGuess(String cardId, String guessedConsonant) {
            GameRoom room;
            synchronized (rooms) {
                room = currentRoom;
            }
            if (room == null) {
                WriteOne("/ERROR GUESS NOT_IN_ROOM\n");
                return;
            }
            synchronized (room) {
                synchronized (rooms) {
                    if (loggedOut || currentRoom != room) return;
                }
                GamePlayer player = FindPlayer(room, this);
                String error = GetTurnActionError(room, player);
                boolean noDrawTurn = GUESS_NO_DRAW.equals(room.turnPhase);
                if (error == null && !noDrawTurn && !"DRAW_DONE".equals(room.turnPhase)) {
                    error = CHOOSE_PENALTY.equals(room.turnPhase) ? "PENALTY_REQUIRED" : "DRAW_REQUIRED";
                }
                if (error == null && !"JOKER".equals(guessedConsonant)
                        && (guessedConsonant.length() != 1 || !CardTest.CONSONANT_ORDER.contains(guessedConsonant))) {
                    error = "INVALID_CONSONANT";
                }
                if (error != null) {
                    WriteOne("/ERROR GUESS " + error + "\n");
                    return;
                }

                for (GamePlayer opponent : room.gamePlayers) {
                    if (opponent == player || opponent.eliminated) continue;
                    int slot = opponent.findHandSlot(cardId);
                    if (slot < 0) continue;

                    Card target = opponent.hand.get(slot);
                    if (target.isOpened()) {
                        WriteOne("/ERROR GUESS ALREADY_OPEN\n");
                        return;
                    }

                    long now = System.nanoTime();
                    if (IsTurnExpired(room, now)) {
                        WriteOne("/ERROR GUESS TURN_EXPIRED\n");
                        return;
                    }
                    boolean correct = target.getConsonant().equals(guessedConsonant);
                    long gameId = room.gameId;
                    if (!correct && noDrawTurn) {
                        room.turnPhase = CHOOSE_PENALTY;
                        room.guessedCorrectlyThisTurn = false;
                        OnGuessResolved(room, player, target, false);
                        if (room.gameId != gameId) return;
                        WriteRoom(room, TurnMessage(room));
                        if (room.gameId == gameId) {
                            WriteOne("/REVEAL_PENALTY 카드ID로 공개할 자기 카드를 선택해 주세요.\n");
                        }
                        return;
                    }
                    if (correct) {
                        ExtendTurnDeadline(room, now);
                        room.guessedCorrectlyThisTurn = true;
                        RevealCard(room, opponent, target, "HAND", slot + 1);
                    } else {
                        FinishTurnWithDrawnCard(room, player, true);
                    }
                    if (room.gameId != gameId) return;

                    // 오답으로 공개된 카드는 손패에 삽입한 뒤 같은 탈락 기준을 적용한다.
                    GamePlayer affectedPlayer = correct ? opponent : player;
                    boolean newlyEliminated = affectedPlayer.eliminateIfHandOpen();
                    OnGuessResolved(room, player, target, correct);
                    if (room.gameId != gameId) return;
                    if (correct) WriteTurnTime(room);
                    if (room.gameId != gameId) return;
                    if (newlyEliminated) AnnounceElimination(room, affectedPlayer, gameId);
                    if (!correct) StartNextTurn(room, player, gameId);
                    return;
                }
                WriteOne("/ERROR GUESS INVALID_TARGET\n");
            }
        }

        private void RevealCard(GameRoom room, GamePlayer owner, Card card, String place, int slot) {
            card.open();
            WriteCardToPlayers(room, owner, card, place, slot);
        }

        private void WriteCardToPlayers(GameRoom room, GamePlayer owner, Card card, String place, int slot) {
            long gameId = room.gameId;
            Vector<GamePlayer> recipients = new Vector<>(room.gamePlayers);
            for (GamePlayer recipient : recipients) {
                WriteCard(room, owner, recipient, card, place, slot);
                if (room.gameId != gameId) return;
            }
        }

        // 정답 카드 공개 또는 오답에 따른 단계 변경을 처리한 뒤 결과를 통지한다.
        private void OnGuessResolved(GameRoom room, GamePlayer player, Card target, boolean correct) {
            WriteRoom(room, "/GUESS_RESULT " + room.roomID + " " + player.playerId + " "
                    + target.getCardId() + " " + (correct ? "CORRECT" : "INCORRECT") + "\n");
        }

        private void AnnounceElimination(GameRoom room, GamePlayer player, long gameId) {
            WriteRoom(room, "/PLAYER_ELIMINATED " + room.roomID + " " + player.playerId + "\n");
            FinishGameIfOneSurvivor(room, gameId);
        }

        // 방 잠금 상태에서, 마지막 카드와 해당 결과를 보낸 뒤 승자를 확정한다.
        private void FinishGameIfOneSurvivor(GameRoom room, long gameId) {
            String winnerId;
            synchronized (rooms) {
                if (room.gameId != gameId || !rooms.contains(room) || !"PLAYING".equals(room.gameState)) return;
                GamePlayer survivor = null;
                for (GamePlayer player : room.gamePlayers) {
                    if (player.eliminated) continue;
                    if (survivor != null) return;
                    survivor = player;
                }
                if (survivor == null) return;

                room.cancelTurnTimeout();
                room.winnerPlayerId = survivor.playerId;
                winnerId = room.winnerPlayerId;
                room.gameState = GAME_FINISHED;
                room.turnPhase = TURN_FINISHED;
                room.turnPlayerId = "";
                room.guessedCorrectlyThisTurn = false;
            }
            WriteTurnTime(room);
            if (room.gameId != gameId) return;
            WriteRoom(room, "/GAME_OVER " + room.roomID + " " + winnerId + "\n");
            WriteRoomState(room);
        }

        public void RequestPlaceDrawnCard(int slot) {
            GameRoom room;
            synchronized (rooms) {
                room = currentRoom;
            }
            if (room == null) {
                WriteOne("/ERROR PLACE_DRAWN NOT_IN_ROOM\n");
                return;
            }
            synchronized (room) {
                synchronized (rooms) {
                    if (loggedOut || currentRoom != room) return;
                }
                GamePlayer player = FindPlayer(room, this);
                String error = GetTurnActionError(room, player);
                if (error == null && !"DRAW_DONE".equals(room.turnPhase)) {
                    error = "DRAW_REQUIRED";
                }
                if (error == null && player.drawnCard == null) error = "NO_DRAWN_CARD";
                if (error == null && !player.selectDrawnCardSlot(slot)) error = "INVALID_SLOT";
                if (error != null) {
                    WriteOne("/ERROR PLACE_DRAWN " + error + "\n");
                    return;
                }

                WriteOne("/DRAWN_SLOT_SELECTED " + room.roomID + " " + player.drawnCard.getCardId()
                        + " " + player.selectedDrawnSlot + "\n");
            }
        }

        public void RequestTurnEnd() {
            GameRoom room;
            synchronized (rooms) {
                room = currentRoom;
            }
            if (room == null) {
                WriteOne("/ERROR TURN_END NOT_IN_ROOM\n");
                return;
            }
            synchronized (room) {
                synchronized (rooms) {
                    if (loggedOut || currentRoom != room) return;
                }
                GamePlayer player = FindPlayer(room, this);
                String error = GetTurnActionError(room, player);
                if (error == null) {
                    if (CHOOSE_PENALTY.equals(room.turnPhase)) {
                        error = "PENALTY_REQUIRED";
                    } else if (!GUESS_NO_DRAW.equals(room.turnPhase)
                            && (!"DRAW_DONE".equals(room.turnPhase) || player.drawnCard == null)) {
                        error = "DRAW_REQUIRED";
                    }
                }
                if (error == null && !room.guessedCorrectlyThisTurn) error = "CORRECT_GUESS_REQUIRED";
                if (error != null) {
                    WriteOne("/ERROR TURN_END " + error + "\n");
                    return;
                }

                long gameId = room.gameId;
                FinishTurnWithDrawnCard(room, player, false);
                StartNextTurn(room, player, gameId);
            }
        }

        public void RequestRevealPenalty(String cardId) {
            GameRoom room;
            synchronized (rooms) {
                room = currentRoom;
            }
            if (room == null) {
                WriteOne("/ERROR REVEAL_PENALTY NOT_IN_ROOM\n");
                return;
            }
            synchronized (room) {
                synchronized (rooms) {
                    if (loggedOut || currentRoom != room) return;
                }
                GamePlayer player = FindPlayer(room, this);
                String error = GetTurnActionError(room, player);
                int slot = -1;
                if (error == null) {
                    if (!CHOOSE_PENALTY.equals(room.turnPhase)) {
                        error = "PENALTY_NOT_REQUIRED";
                    } else {
                        slot = player.findHandSlot(cardId);
                        if (slot < 0) error = "INVALID_CARD";
                        else if (player.hand.get(slot).isOpened()) error = "ALREADY_OPEN";
                        else if (IsTurnExpired(room, System.nanoTime())) error = "TURN_EXPIRED";
                    }
                }
                if (error != null) {
                    WriteOne("/ERROR REVEAL_PENALTY " + error + "\n");
                    return;
                }

                FinishNoDrawTurnWithPenalty(room, player, slot, false);
            }
        }

        // 선택과 타임아웃은 같은 방 잠금에서 한 번만 턴을 끝낸다.
        private void FinishNoDrawTurnWithPenalty(GameRoom room, GamePlayer player, int slot, boolean timedOut) {
            long gameId = room.gameId;
            FinishTurnWithDrawnCard(room, player, false);
            if (gameId != room.gameId) return;
            if (slot >= 0) {
                RevealCard(room, player, player.hand.get(slot), "HAND", slot + 1);
                if (gameId != room.gameId) return;
            }
            boolean eliminated = player.eliminateIfHandOpen();
            if (timedOut) WriteTurnTimeout(room, player);
            if (gameId != room.gameId) return;
            if (eliminated) AnnounceElimination(room, player, gameId);
            StartNextTurn(room, player, gameId);
        }

        // 방 잠금 상태에서 호출한다. 손패 갱신을 끝낸 뒤 호출자가 다음 차례를 시작한다.
        private void FinishTurnWithDrawnCard(GameRoom room, GamePlayer player, boolean revealDrawnCard) {
            long gameId = room.gameId;
            room.turnPhase = TURN_FINISHED;
            room.guessedCorrectlyThisTurn = false;
            WriteTurnTime(room);
            if (room.gameId != gameId || player.drawnCard == null) return;

            if (revealDrawnCard) {
                RevealCard(room, player, player.drawnCard, "DRAWN", 0);
                if (room.gameId != gameId) return;
            }

            player.insertDrawnCard();
            Vector<GamePlayer> recipients = new Vector<>(room.gamePlayers);
            for (GamePlayer recipient : recipients) {
                WriteHand(room, player, recipient);
                if (room.gameId != gameId) return;
            }
        }

        // 양쪽 손패와 필요한 추리 결과를 보낸 뒤, 같은 방 잠금 안에서 호출한다.
        private void StartNextTurn(GameRoom room, GamePlayer previousPlayer, long gameId) {
            GamePlayer nextPlayer = null;
            synchronized (rooms) {
                int previousIndex = room.gamePlayers.indexOf(previousPlayer);
                if (room.gameId != gameId || !rooms.contains(room) || !"PLAYING".equals(room.gameState)
                        || !TURN_FINISHED.equals(room.turnPhase) || !previousPlayer.playerId.equals(room.turnPlayerId)
                        || previousIndex < 0) {
                    return;
                }
                room.cancelTurnTimeout();
                for (GamePlayer player : room.gamePlayers) {
                    if (player.user.loggedOut || player.user.currentRoom != room) return;
                }
                int playerCount = room.gamePlayers.size();
                for (int offset = 1; offset < playerCount; offset++) {
                    GamePlayer candidate = room.gamePlayers.get((previousIndex + offset) % playerCount);
                    if (!candidate.eliminated) {
                        nextPlayer = candidate;
                        break;
                    }
                }
                if (nextPlayer == null) return;

                BeginTurn(room, nextPlayer);
            }

            String turn = TurnMessage(room);
            Vector<GamePlayer> recipients = new Vector<>(room.gamePlayers);
            for (GamePlayer player : recipients) {
                player.user.WriteOne(turn);
                if (room.gameId != gameId) return;
            }
            WriteTurnTime(room);
        }

        // 덱 소진 여부는 차례를 시작할 때 한 번 결정하며, 두 단계 모두 같은 시간을 받는다.
        private void BeginTurn(GameRoom room, GamePlayer player) {
            room.turnNumber++;
            room.turnPlayerId = player.playerId;
            room.turnPhase = room.deck.isEmpty() ? GUESS_NO_DRAW : "WAIT_DRAW";
            ScheduleTurnTimeout(room, System.nanoTime() + TURN_LIMIT_NANOS);
        }

        private boolean IsTurnExpired(GameRoom room, long now) {
            return room.turnTimeoutTask != null && now - room.turnDeadlineNanos >= 0;
        }

        private void ExtendTurnDeadline(GameRoom room, long now) {
            long remaining = room.turnDeadlineNanos - now;
            long extended = Math.min(remaining + CORRECT_GUESS_EXTENSION_NANOS, TURN_LIMIT_NANOS);
            long deadline = now + extended;
            if (deadline != room.turnDeadlineNanos) ScheduleTurnTimeout(room, deadline);
        }

        // 호출자는 방 잠금을 유지한다. 예약은 이 판, 이 차례, 이 마감에만 유효하다.
        private void ScheduleTurnTimeout(GameRoom room, long deadline) {
            room.cancelTurnTimeout();
            room.turnDeadlineNanos = deadline;
            long gameId = room.gameId;
            long turnNumber = room.turnNumber;
            long delay = Math.max(0, deadline - System.nanoTime());
            room.turnTimeoutTask = turnScheduler.schedule(
                    () -> HandleTurnTimeout(room, gameId, turnNumber, deadline), delay, TimeUnit.NANOSECONDS);
        }

        private void HandleTurnTimeout(GameRoom room, long gameId, long turnNumber, long deadline) {
            synchronized (room) {
                boolean noDrawTurn = GUESS_NO_DRAW.equals(room.turnPhase) || CHOOSE_PENALTY.equals(room.turnPhase);
                if (room.gameId != gameId || room.turnNumber != turnNumber || room.turnDeadlineNanos != deadline
                        || !IsTurnExpired(room, System.nanoTime())
                        || (!noDrawTurn && !"WAIT_DRAW".equals(room.turnPhase) && !"DRAW_DONE".equals(room.turnPhase))) {
                    return;
                }

                GamePlayer currentPlayer = null;
                synchronized (rooms) {
                    if (!rooms.contains(room) || !"PLAYING".equals(room.gameState)) return;
                    for (GamePlayer player : room.gamePlayers) {
                        if (player.user.loggedOut || player.user.currentRoom != room) return;
                        if (!player.eliminated && player.playerId.equals(room.turnPlayerId)) currentPlayer = player;
                    }
                }
                if (currentPlayer == null) return;

                if (noDrawTurn) {
                    FinishNoDrawTurnWithPenalty(room, currentPlayer, currentPlayer.randomHiddenHandSlot(), true);
                    return;
                }

                // 시간 초과 시 뽑은 카드는 기존 공개 상태를 유지한 채 손패에 넣는다.
                FinishTurnWithDrawnCard(room, currentPlayer, false);
                if (room.gameId != gameId) return;
                WriteTurnTimeout(room, currentPlayer);
                StartNextTurn(room, currentPlayer, gameId);
            }
        }

        private void WriteTurnTimeout(GameRoom room, GamePlayer player) {
            WriteRoom(room, "/TURN_TIMEOUT " + room.roomID + " " + player.playerId + "\n");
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
                boolean gameStopped;
                synchronized (rooms) {
                    if (currentRoom != leftRoom) return;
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
                    WriteTurnTime(leftRoom);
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
                                WriteOne("사용법: /to [username] [message]\n");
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
                            	WriteOne("방 이름을 포함하여 입력해주세요.\n ex) /ROOM_CREATE 방이름");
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
                                WriteOne("이미 방에 입장해 있습니다. /ROOM_LEAVE로 먼저 나가 주세요.\n");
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
                                WriteOne("방의 ID를 포함하여 입력해주세요.\n ex) /ROOM_ENTER 방ID\n");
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
                                WriteOne("이미 방에 입장해 있습니다. /ROOM_LEAVE로 먼저 나가 주세요.\n");
                            } else if (gameInProgress) {
                                WriteOne("/ERROR ROOM_ENTER GAME_IN_PROGRESS\n");
                                WriteOne("입장 실패: " + args[2] + " 방은 게임 진행 중입니다.\n");
                            } else if (roomFull) {
                                WriteOne("/ERROR ROOM_ENTER ROOM_FULL\n");
                                WriteOne("입장 실패: " + args[2] + " 방의 정원이 찼습니다. (정원 "
                                        + ROOM_CAPACITY + "명)\n");
                            } else if (enteredRoom == null) {
                                WriteOne("/ERROR ROOM_ENTER ROOM_NOT_FOUND\n");
                                WriteOne("입장 실패: " + args[2] + " 방이 존재하지 않습니다. /ROOM_LIST로 확인해 주세요.\n");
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
                                WriteOne("사용법: /READY 1 (준비), /READY 0 (준비 취소)\n");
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
                            RequestPlaceJoker(args[2], slot);
                            break;

                        case "/DRAW":
                            if (args.length != 3) {
                                WriteOne("/ERROR DRAW BAD_FORMAT\n");
                                break;
                            }
                            try {
                                RequestDraw(Integer.parseInt(args[2]));
                            } catch (NumberFormatException e) {
                                WriteOne("/ERROR DRAW BAD_FORMAT\n");
                            }
                            break;

                        case "/GUESS":
                            if (args.length != 4) {
                                WriteOne("/ERROR GUESS BAD_FORMAT\n");
                                break;
                            }
                            RequestGuess(args[2], args[3]);
                            break;

                        case "/PLACE_DRAWN":
                            if (args.length != 3) {
                                WriteOne("/ERROR PLACE_DRAWN BAD_FORMAT\n");
                                break;
                            }
                            try {
                                RequestPlaceDrawnCard(Integer.parseInt(args[2]));
                            } catch (NumberFormatException e) {
                                WriteOne("/ERROR PLACE_DRAWN BAD_FORMAT\n");
                            }
                            break;

                        case "/TURN_END":
                            if (args.length != 2) {
                                WriteOne("/ERROR TURN_END BAD_FORMAT\n");
                                break;
                            }
                            RequestTurnEnd();
                            break;

                        case "/REVEAL_PENALTY":
                            if (args.length != 3) {
                                WriteOne("/ERROR REVEAL_PENALTY BAD_FORMAT\n");
                                break;
                            }
                            RequestRevealPenalty(args[2]);
                            break;

                        case "/ROOM_LEAVE":
                            LeaveRoom(true);
                            break;
                            
                            
                        default: // 일반 메시지 처리
                            if (args[1].startsWith("/")) {
                                WriteOne("알 수 없는 명령어입니다. /ROOM_LIST, /ROOM_CREATE, /ROOM_ENTER, /ROOM_LEAVE, "
                                        + "/READY, /PLACE_JOKER, /DRAW 더미슬롯번호, /GUESS, /PLACE_DRAWN, /TURN_END, /REVEAL_PENALTY를 확인해 주세요.\n");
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
