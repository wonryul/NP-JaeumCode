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
                } catch (NumberFormatException | IOException e1) {
                    e1.printStackTrace();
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
                    UserVec.add(new_user); // 새로운 참가자 배열에 추가
                    AppendText("사용자 입장. 현재 참가자 수 " + UserVec.size());
                    new_user.start(); // 만든 객체의 스레드 실행
                } catch (IOException e) {
                    AppendText("!!!! accept 에러 발생... !!!!");
                }
            }
        }
    }
    
    
    //JtextArea에 문자열을 출력해 주는 기능을 수행하는 맴버 함수
    public void AppendText(String str) {
        textArea.append(str + "\n");   //전달된 문자열 str을 textArea에 추가
        textArea.setCaretPosition(textArea.getText().length());  // textArea의 커서(캐럿) 위치를 텍스트 영역의 마지막으로 이동
    }

    class GameRoom {
    	
    	private String roomID;
    	private String roomName;
    	private Vector<UserService> roomMembers = new Vector<>();
    	
    	public GameRoom(String roomID, String roomName) {		
    		this.roomID = roomID;
    		this.roomName = roomName;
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

         public UserService(Socket client_socket) {

            this.client_socket = client_socket;
            this.user_vc = UserVec;
            try {
                is = client_socket.getInputStream();
                dis = new DataInputStream(is);
                os = client_socket.getOutputStream();
                dos = new DataOutputStream(os);
                String line1 = dis.readUTF();
                String[] msg = line1.split(" ");
                UserName = msg[1].trim();
                AppendText("새로운 참가자 " + UserName + " 입장.");
                WriteOne("Welcome to Java chat server\n");
                WriteOne(UserName + "님 환영합니다.\n");
                String br_msg ="["+UserName+"]님이 입장 하였습니다.\n";
                WriteAll(br_msg);
            } catch (Exception e) {
                AppendText("userService error");
            }
        }

        
        
        public void logout() {
            UserVec.removeElement(this); // 에러가난 현재 객체를 벡터에서 지운다
        	String br_msg ="["+UserName+"]님이 퇴장 하였습니다.\n";   // 다른 User들에게 전송할 메시지 생성  [추가]
        	WriteAll(br_msg); // 다른 User들에게 전송  [추가]
            AppendText("사용자 퇴장. 현재 참가자 수 " + UserVec.size());
        }
        
        // 클라이언트로 메시지 전송
        public void WriteOne(String msg) {
            try {
                dos.writeUTF(msg);
            } catch (IOException e) {
                AppendText("dos.write() error");
                try {
                    dos.close();
                    dis.close();
                    client_socket.close();
                } catch (IOException e1) {
                    e1.printStackTrace();
                }
                logout();
            }
        }

        //모든 다중 클라이언트에게 순차적으로 채팅 메시지 전달
        public void WriteAll(String str) {  
            for (int i = 0; i < user_vc.size(); i++) {
            	UserService user = user_vc.get(i);     // get(i) 메소드는 user_vc 컬렉션의 i번째 요소를 반환
                user.WriteOne(str);
            }
        }
        
        public void WriteRoom(String str) {  
        	
        	if (currentRoom == null) {
        		WriteOne("먼저 방에 입장해 주세요.\n");
        		return;
        	}
        	
            for (int i = 0; i < currentRoom.roomMembers.size(); i++) {
            	UserService user = currentRoom.roomMembers.get(i);     // get(i) 메소드는 user_vc 컬렉션의 i번째 요소를 반환
                user.WriteOne(str);
            }
        }
        
        public void run() {

            while (true) {
                try {
                    String msg = dis.readUTF(); 
                    msg = msg.trim();   //msg를 가져와 trim 메소드를 사용하여 앞뒤의 공백을 제거
                    AppendText(msg); // server 화면에 출력
                    
                    String[] args = msg.split(" "); // 명령어와 매개변수 분리
                    
                    // 명령어 처리
                    switch (args[1]) {
                        case "/exit": // 종료 명령
                            logout(); // 사용자 로그아웃 처리
                            return; // 스레드 종료

                        case "/list": // 접속자 목록 보기
                            WriteOne("**현재 사용자 목록**\n");
                            for (int i = 0; i < user_vc.size(); i++) {
                                UserService user = user_vc.get(i); // 명시적인 인덱스 접근
                                WriteOne("- " + user.UserName + "\n");
                            }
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
                            for (int i = 0; i < user_vc.size(); i++) {
                                UserService user = user_vc.get(i); // 명시적인 인덱스 접근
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
                        	
                        	if (currentRoom != null) {
                        	    WriteOne("이미 방에 입장해 있습니다.\n");
                        	    break;
                        	}
                        	
                            if (args.length < 3) {
                            	WriteOne("방 이름을 포함하여 입력해주세요.\n ex) /ROOM_CREATE 방이름");
                            	break;
                            }
                            
                            String roomID = issueRoomID();
                            String roomName = args[2];
                            
                            GameRoom gameRoom = new GameRoom(roomID, roomName);
                            rooms.add(gameRoom);
                            
                            currentRoom = gameRoom;
                            gameRoom.roomMembers.add(this);
                            
                            WriteOne("방 생성 완료. \n 방 이름: " + roomName + "\n방 ID: " + roomID);
                            
                            break;
                        
                        case "/ROOM_ENTER":
                        	
                        	if (currentRoom != null) {
                        	    WriteOne("이미 방에 입장해 있습니다.\n");
                        	    break;
                        	}
                        	
                        	if (args.length < 3) {
                        		WriteOne("방의 ID를 포함하여 입력해주세요.\n ex) /ROOM_ENTER 방ID");
                        		break;
                        	}
                        	
                        	for (int i = 0; i < rooms.size(); i++) {
                        		if (args[2].equals(rooms.get(i).roomID)) {
                            		currentRoom = rooms.get(i);
                            		currentRoom.roomMembers.add(this);
                            	}
                        	}

                        	break;
                            
                            
                        default: // 일반 메시지 처리
                            WriteRoom(msg + "\n"); // 모든 사용자에게 전송
                            break;
                    }
                    
                    
                } catch (IOException e) {
                    AppendText("dis.readUTF() error");
                    try {
                        dos.close();
                        dis.close();
                        client_socket.close();
                        logout();
                        break;  
                    } catch (Exception ee) {
                        break;
                    } 
                }
            }
        }
    }
}