package server;

import whatsapp.common.Protocol;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

public class WhatsAppServer {
    private ServerSocket serverSocket;
    private boolean isRunning;
    private static final int PORT = Protocol.SERVER_PORT;
    
    public WhatsAppServer() {
        isRunning = false;
    }
    
    public void start() {
        try {
            serverSocket = new ServerSocket(PORT);
            isRunning = true;
            
            System.out.println("=================================");
            System.out.println("WhatsApp Clone Server Started");
            System.out.println("Listening on port: " + PORT);
            System.out.println("=================================");
            
            // Test database connection
            testDatabaseConnection();
            
            // Main server loop - accept client connections
            while (isRunning) {
                try {
                    Socket clientSocket = serverSocket.accept();
                    
                    // Create new thread for each client (RESTORED)
                    ClientHandler clientHandler = new ClientHandler(clientSocket);
                    clientHandler.start();
                    
                    System.out.println("New client connected. Total online users: " + 
                        UserManager.getInstance().getOnlineUserCount());
                    
                } catch (IOException e) {
                    if (isRunning) {
                        System.err.println("Error accepting client connection: " + e.getMessage());
                    }
                }
            }
            
        } catch (IOException e) {
            System.err.println("Error starting server: " + e.getMessage());
            e.printStackTrace();
        }
    }
    
    private void testDatabaseConnection() {
        try {
            System.out.println("Testing database connection...");
            DatabaseManager.getInstance();
            System.out.println("Database connection test completed!");
        } catch (Exception e) {
            System.err.println("Database connection failed: " + e.getMessage());
        }
    }
    
    public void stop() {
        isRunning = false;
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
            
            // Close database connection
            DatabaseManager.getInstance().close();
            
            System.out.println("Server stopped.");
            
        } catch (IOException e) {
            System.err.println("Error stopping server: " + e.getMessage());
        }
    }
    
    // Main method to run the server
    public static void main(String[] args) {
        WhatsAppServer server = new WhatsAppServer();
        
        // Add shutdown hook to gracefully close the server
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\nShutting down server...");
            server.stop();
        }));
        
        // Start the server
        server.start();
    }
}