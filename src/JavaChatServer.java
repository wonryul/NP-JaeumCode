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
import java.util.Vector;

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
    private static final int ROOM_CAPACITY = 2; // 우선 2인 게임 기준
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

    // 이번 주에는 카드 정보 없이 참가자와 차례만 관리한다.
    class GamePlayer {
        String playerId;
        UserService user;

        public GamePlayer(String playerId, UserService user) {
            this.playerId = playerId;
            this.user = user;
        }
    }

    class GameRoom {
        private String roomID;
        private String roomName;
        private Vector<UserService> roomMembers = new Vector<>();
        String gameState = "WAITING"; // WAITING: 대기, PLAYING: 진행 흐름 확인
        Vector<GamePlayer> gamePlayers = new Vector<>();
        String turnPlayerId = "";
        String turnPhase = "NONE"; // NONE, WAIT_DRAW, DRAW_REQUESTED

        public GameRoom(String roomID, String roomName) {
            this.roomID = roomID;
            this.roomName = roomName;
        }

        // 방 퇴장 처리의 synchronized (rooms) 안에서 호출한다.
        public void ResetGameData() {
            gamePlayers.clear();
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

        public void ShowRoomList() {
            String roomList = "**현재 게임방 목록**\n";
            synchronized (rooms) {
                if (rooms.isEmpty()) {
                    roomList += "생성된 방이 없습니다. /ROOM_CREATE 방이름으로 만들어 주세요.\n";
                } else {
                    for (int i = 0; i < rooms.size(); i++) {
                        GameRoom room = rooms.get(i);
                        String stateName = "대기 중";
                        if (room.gameState.equals("PLAYING")) {
                            stateName = "게임 진행 중";
                        }
                        roomList += room.roomID + " | 방 이름: " + room.roomName
                                + " | 인원: " + room.roomMembers.size() + "/" + ROOM_CAPACITY + "명"
                                + " | 상태: " + stateName + "\n";
                    }
                }
            }
            WriteOne(roomList); // 목록은 요청한 사용자에게만 전달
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
                if (gameInProgress) WriteOne("/ERROR READY GAME_IN_PROGRESS\n");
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
                GamePlayer firstPlayer;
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
                    int firstIndex = (int) (Math.random() * room.gamePlayers.size());
                    firstPlayer = room.gamePlayers.get(firstIndex);
                    room.turnPlayerId = firstPlayer.playerId;
                    room.turnPhase = "WAIT_DRAW";
                    room.gameState = "PLAYING";
                    players = new Vector<>(room.gamePlayers);
                }
                // 이번 주는 시작과 차례만 확인한다. 카드 배분은 팀원 코드 통합 후 연결한다.
                WriteRoom(room, "[" + room.roomID
                        + "] 모든 참가자가 준비되어 게임 진행 상태로 전환했습니다.\n");
                WriteRoom(room, "[" + room.roomID
                        + "] 현재는 진행 흐름 확인 단계입니다. 카드 배분과 실제 가져오기는 카드 기능 연결 후 진행합니다.\n");
                for (int i = 0; i < players.size(); i++) {
                    GamePlayer player = players.get(i);
                    player.user.WriteOne("[" + room.roomID + "] 이번 판의 참가자 ID는 "
                            + player.playerId + "입니다.\n");
                }
                WriteRoom(room, "/TURN " + room.roomID + " " + room.turnPlayerId + " WAIT_DRAW\n");
                WriteRoom(room, "[" + room.roomID + "] 첫 차례는 " + firstPlayer.user.UserName
                        + "님(" + firstPlayer.playerId + ")입니다. /DRAW로 가져오기 요청을 확인할 수 있습니다.\n");
                AppendText("[" + room.roomID + "] 방 상태: WAITING -> PLAYING (진행 흐름 확인)");
            }
        }

        public void RequestDraw() {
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
                synchronized (rooms) {
                    if (loggedOut || currentRoom != room) return;
                    GamePlayer player = FindPlayer(room, this);
                    if (!room.gameState.equals("PLAYING")) {
                        errorCode = "GAME_NOT_STARTED";
                        errorMessage = "두 명 모두 준비한 뒤 요청해 주세요.";
                    } else if (player == null) {
                        errorCode = "NOT_A_PLAYER";
                        errorMessage = "이번 판의 참가자가 아닙니다.";
                    } else if (!room.turnPlayerId.equals(player.playerId)) {
                        errorCode = "NOT_YOUR_TURN";
                        errorMessage = "본인의 차례에만 요청할 수 있습니다.";
                    } else if (!room.turnPhase.equals("WAIT_DRAW")) {
                        errorCode = "ALREADY_REQUESTED";
                        errorMessage = "이번 차례에 이미 카드 가져오기를 요청했습니다.";
                    } else {
                        room.turnPhase = "DRAW_REQUESTED"; // 요청 접수이며 카드 가져오기 완료가 아니다.
                    }
                }
                if (!errorCode.isEmpty()) {
                    WriteOne("/ERROR DRAW " + errorCode + "\n");
                    WriteOne("[" + room.roomID + "] " + errorMessage + "\n");
                    return;
                }
                // 팀원 기능 통합 시 이 위치에서 실제 카드 가져오기를 연결한다.
                // 현재는 카드 객체나 남은 카드 수를 변경하지 않는다.
                WriteOne("[" + room.roomID
                        + "] 카드 가져오기 요청을 확인했습니다. 카드 기능 연결 전이므로 실제 카드는 가져오지 않습니다.\n");
                WriteRoom(room, "/TURN " + room.roomID + " " + room.turnPlayerId + " DRAW_REQUESTED\n");
                AppendText("[" + room.roomID + "] " + UserName + "의 카드 가져오기 요청 접수 (카드 기능 미연결)");
            }
        }

        public void LeaveRoom(boolean notifySelf) {
            GameRoom leftRoom;
            synchronized (rooms) {
                leftRoom = currentRoom;
            }
            if (leftRoom == null) {
                if (notifySelf) WriteOne("[로비] 현재 입장한 방이 없습니다.\n");
                return;
            }
            synchronized (leftRoom) {
                boolean roomRemoved = false;
                boolean gameStopped;
                synchronized (rooms) {
                    if (currentRoom != leftRoom) return;
                    gameStopped = !leftRoom.gameState.equals("WAITING");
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
                AppendText(message.trim());
                if (notifySelf) {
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
                                WriteOne("이미 방에 입장해 있습니다. /ROOM_LEAVE로 먼저 나가 주세요.\n");
                                break;
                            }
                            WriteOne("방 생성 완료. \n 방 이름: " + gameRoom.roomName
                                    + "\n방 ID: " + gameRoom.roomID + "\n");
                            String createMessage = "[" + gameRoom.roomID + "] " + UserName
                                    + "님이 " + gameRoom.roomID + "에 입장하셨습니다.\n";
                            WriteRoom(gameRoom, createMessage);
                            AppendText(createMessage.trim());
                            break;
                        
                        case "/ROOM_ENTER":
                            if (args.length < 3) {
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
                                WriteOne("이미 방에 입장해 있습니다. /ROOM_LEAVE로 먼저 나가 주세요.\n");
                            } else if (gameInProgress) {
                                WriteOne("/ERROR ROOM_ENTER GAME_IN_PROGRESS\n");
                                WriteOne("입장 실패: " + args[2] + " 방은 게임 진행 중입니다.\n");
                            } else if (roomFull) {
                                WriteOne("입장 실패: " + args[2] + " 방의 정원이 찼습니다. (정원 "
                                        + ROOM_CAPACITY + "명)\n");
                            } else if (enteredRoom == null) {
                                WriteOne("입장 실패: " + args[2] + " 방이 존재하지 않습니다. /ROOM_LIST로 확인해 주세요.\n");
                            } else {
                                String enterMessage = "[" + enteredRoom.roomID + "] " + UserName
                                        + "님이 " + enteredRoom.roomID + "에 입장하셨습니다.\n";
                                WriteRoom(enteredRoom, enterMessage);
                                WriteRoom(enteredRoom, "[" + enteredRoom.roomID
                                        + "] 참가자 변경으로 준비 상태를 초기화했습니다.\n");
                                AppendText(enterMessage.trim());
                            }
                            break;

                        case "/ROOM_LIST":
                            ShowRoomList();
                            break;
                            
                        case "/READY":
                            if (args.length != 3
                                    || (!args[2].equals("1") && !args[2].equals("0"))) {
                                WriteOne("사용법: /READY 1 (준비), /READY 0 (준비 취소)\n");
                                break;
                            }
                            ChangeReady(args[2].equals("1"));
                            break;

                        case "/DRAW":
                            if (args.length != 2) {
                                WriteOne("/ERROR DRAW BAD_FORMAT\n");
                                break;
                            }
                            RequestDraw();
                            break;

                        case "/ROOM_LEAVE":
                            LeaveRoom(true);
                            break;
                            
                            
                        default: // 일반 메시지 처리
                            if (args[1].startsWith("/")) {
                                WriteOne("알 수 없는 명령어입니다. /ROOM_LIST, /ROOM_CREATE, /ROOM_ENTER, /ROOM_LEAVE, /READY, /DRAW를 확인해 주세요.\n");
                            } else {
                                WriteRoom(msg + "\n"); // 현재 방의 참가자에게만 전송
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
