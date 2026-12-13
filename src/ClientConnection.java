import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

final class ClientConnection {
    interface Listener {
        void onLoginResponse(String response);
        void onConnectionFailed();
        void onMessage(String message);
        void onDisconnected();
    }

    private final Listener listener;
    private final Socket socket = new Socket();
    private volatile DataOutputStream output;
    private volatile boolean closing;

    ClientConnection(Listener listener) {
        this.listener = listener;
    }

    void connect(String address, int port, String loginMessage) {
        new Thread(() -> connectAndListen(address, port, loginMessage), "client-connection").start();
    }

    private void connectAndListen(String address, int port, String loginMessage) {
        try {
            socket.connect(new InetSocketAddress(address, port), 4000);
            DataInputStream input = new DataInputStream(socket.getInputStream());
            DataOutputStream stream = new DataOutputStream(socket.getOutputStream());
            stream.writeUTF(loginMessage);
            stream.flush();
            socket.setSoTimeout(5000);
            String response = input.readUTF();
            socket.setSoTimeout(0);
            output = stream;
            listener.onLoginResponse(response);

            while (!closing) {
                listener.onMessage(input.readUTF());
            }
        } catch (IOException e) {
            closeSocket();
            if (!closing) {
                if (output == null) listener.onConnectionFailed();
                else listener.onDisconnected();
            }
        }
    }

    void send(String message) {
        DataOutputStream stream = output;
        if (stream == null || closing) return;
        try {
            synchronized (stream) {
                stream.writeUTF(message);
                stream.flush();
            }
        } catch (IOException e) {
            // 수신 스레드가 연결 종료를 한 번만 알리도록 읽기도 중단한다.
            closeSocket();
        }
    }

    void close() {
        closing = true;
        closeSocket();
    }

    private void closeSocket() {
        try { socket.close(); }
        catch (IOException e) { /* 이미 닫힌 연결 */ }
    }
}
