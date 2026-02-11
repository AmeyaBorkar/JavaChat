package frontend;

import java.io.*;
import java.net.Socket;

public class TestConnection {
    public static void main(String[] args) {
        try {
            System.out.println("Testing connection to localhost:8080...");
            Socket socket = new Socket("localhost", 8080);
            System.out.println("✅ Connection successful!");
            socket.close();
        } catch (Exception e) {
            System.err.println("❌ Connection failed: " + e.getMessage());
            e.printStackTrace();
        }
    }
}