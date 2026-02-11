package frontend;

import model.Protocol;

import javax.swing.SwingUtilities;
import java.io.*;
import java.net.Socket;

public class NetworkManager {
    private Socket socket;
    private BufferedReader reader;
    private PrintWriter writer;
    private boolean isConnected;
    private MainChatWindow mainWindow;
    private LoginWindow loginWindow;
    private RegisterWindow registerWindow;
    private Thread messageListener;
    
    public NetworkManager() {
        isConnected = false;
    }
    
    public boolean connect() {
        try {
            System.out.println("Attempting to connect to: " + Protocol.SERVER_HOST + ":" + Protocol.SERVER_PORT);
            
            socket = new Socket(Protocol.SERVER_HOST, Protocol.SERVER_PORT);
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            writer = new PrintWriter(socket.getOutputStream(), true);
            isConnected = true;
            
            System.out.println("Connected to server: " + Protocol.SERVER_HOST + ":" + Protocol.SERVER_PORT);
            
            // Start listening for messages from server
            startMessageListener();
            
            return true;
            
        } catch (IOException e) {
            System.err.println("Failed to connect to server: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }
    
    public void disconnect() {
        isConnected = false;
        
        try {
            if (messageListener != null) {
                messageListener.interrupt();
            }
            
            if (reader != null) reader.close();
            if (writer != null) writer.close();
            if (socket != null) socket.close();
            
            System.out.println("Disconnected from server");
            
        } catch (IOException e) {
            System.err.println("Error disconnecting: " + e.getMessage());
        }
    }
    
    public void sendMessage(String message) {
        if (isConnected && writer != null) {
            writer.println(message);
            System.out.println("Sent to server: " + message);
        } else {
            System.err.println("Not connected to server");
        }
    }
    
    private void startMessageListener() {
        messageListener = new Thread(() -> {
            try {
                String receivedMessage;
                while (isConnected && (receivedMessage = reader.readLine()) != null) {
                    final String message = receivedMessage;
                    
                    System.out.println("Received from server: " + message);
                    
                    // Process message on UI thread
                    SwingUtilities.invokeLater(() -> handleServerMessage(message));
                }
            } catch (IOException e) {
                if (isConnected) {
                    System.err.println("Error reading from server: " + e.getMessage());
                    
                    // Notify UI about connection loss
                    SwingUtilities.invokeLater(() -> {
                        if (mainWindow != null) {
                            mainWindow.showError("Connection lost to server");
                        }
                    });
                }
            }
        });
        
        messageListener.setDaemon(true);
        messageListener.start();
    }
    
    private void handleServerMessage(String message) {
        String[] parts = Protocol.parseMessage(message);
        if (parts.length == 0) return;
        
        String command = parts[0];
        
        switch (command) {
            case Protocol.SUCCESS:
                if (parts.length > 1 && parts[1].equals("LOGIN")) {
                    handleLoginSuccess(parts);
                } else if (parts.length > 1 && parts[1].equals("User registered successfully")) {
                    handleRegistrationSuccess(parts);
                } else {
                    handleSuccessMessage(parts);
                }
                break;
                
            case Protocol.ERROR:
                handleErrorMessage(parts);
                break;
                
            case Protocol.NEW_MESSAGE:
                handleNewMessage(parts);
                break;
                
            case "CONVERSATION_LIST":
                handleConversationList(parts);
                break;
                
            case "MESSAGE_LIST":
                handleMessageList(parts);
                break;
                
            case "CONVERSATION_LIST_WITH_INFO":
                handleConversationListWithInfo(parts);
                break;
                
            case "USER_LIST":
                handleUserList(parts);
                break;
                
            case Protocol.USER_ONLINE:
            case Protocol.USER_OFFLINE:
                handleUserStatusChange(parts);
                break;
             
            case "REFRESH_CONVERSATIONS":
                // FIXED: Ignore refresh commands to break the loop
                System.out.println("Ignoring REFRESH_CONVERSATIONS to prevent loop");
                break;
                
            case "SYSTEM_MESSAGE":
                handleSystemMessage(parts);
                break;
                
            case "MESSAGE_LIST_WITH_STATUS":
                handleMessageListWithStatus(parts);
                break;
                
            case Protocol.DELIVERY_RECEIPT:
                handleDeliveryReceipt(parts);
                break;
                
            case Protocol.READ_RECEIPT:
                handleReadReceipt(parts);
                break;
                
            case Protocol.MESSAGE_STATUS_UPDATE:
                handleMessageStatusUpdate(parts);
                break;

            case "NEW_CONVERSATION":
                if (mainWindow != null && parts.length >= 3) {
                    String conversationName = parts[2];
                    mainWindow.showSuccess("New conversation: " + conversationName);
                    // FIXED: Don't auto-refresh to prevent loops
                }
                break;
                
            default:
                System.out.println("Unknown message type: " + command);
                break;
        }
    }

    private void handleLoginSuccess(String[] parts) {
        if (parts.length >= 6 && loginWindow != null) {
            String userId = parts[2];
            String username = parts[3];
            String displayName = parts[4];
            String statusMessage = parts[5];
            System.out.println("Login successful for user: " + displayName);
            loginWindow.handleLoginResponse(true, "Login successful", userId, username, displayName, statusMessage);
        }
    }
    
    private void handleRegistrationSuccess(String[] parts) {
        System.out.println("Registration successful!");
        
        if (registerWindow != null) {
            registerWindow.handleRegistrationResponse(true, "Registration successful!");
        }
    }
    
    private void handleNewMessage(String[] parts) {
        if (parts.length >= 6 && mainWindow != null) {
            try {
                int conversationId = Integer.parseInt(parts[1]);
                int messageId = Integer.parseInt(parts[2]);
                String senderName = parts[3];
                String content = parts[4];
                String timestamp = parts[5];

                mainWindow.displayNewMessage(conversationId, messageId, senderName, content, timestamp);

            } catch (NumberFormatException e) {
                System.err.println("Error parsing new message: " + e.getMessage());
            }
        }
    }
    
    private void handleConversationList(String[] parts) {
        if (mainWindow != null) {
            mainWindow.updateConversationList(parts);
        }
    }
    
    private void handleMessageList(String[] parts) {
        if (mainWindow != null) {
            mainWindow.updateMessageList(parts);
        }
    }
    
    private void handleUserList(String[] parts) {
        if (mainWindow != null) {
            mainWindow.updateUserList(parts);
        }
    }
    
    private void handleUserStatusChange(String[] parts) {
        if (parts.length >= 3 && mainWindow != null) {
            try {
                int userId = Integer.parseInt(parts[1]);
                String userName = parts[2];
                boolean isOnline = parts[0].equals(Protocol.USER_ONLINE);
                
                mainWindow.updateUserStatus(userId, userName, isOnline);
                
            } catch (NumberFormatException e) {
                System.err.println("Error parsing user status: " + e.getMessage());
            }
        }
    }
    
    private void handleSystemMessage(String[] parts) {
        if (parts.length >= 4 && mainWindow != null) {
            try {
                int conversationId = Integer.parseInt(parts[1]);
                String systemMessage = parts[2];
                String timestamp = parts[3];
                mainWindow.displaySystemMessage(conversationId, systemMessage, timestamp);
            } catch (NumberFormatException e) {
                System.err.println("Error parsing system message: " + e.getMessage());
            }
        } else {
            System.err.println("Bad SYSTEM_MESSAGE payload");
        }
    }

    private void handleSuccessMessage(String[] parts) {
        if (mainWindow != null && parts.length > 1) {
            mainWindow.showSuccess(parts[1]);
        }
    }
    
    private void handleErrorMessage(String[] parts) {
        if (parts.length > 1) {
            String errorMessage = parts[1];
            System.err.println("Server error: " + errorMessage);
            
            // Show error in appropriate window
            if (registerWindow != null) {
                registerWindow.showError(errorMessage);
            }
            if (loginWindow != null) {
                loginWindow.showError(errorMessage);
            }
            if (mainWindow != null) {
                mainWindow.showError(errorMessage);
            }
        }
    }
    
    private void handleMessageListWithStatus(String[] parts) {
        if (mainWindow != null) {
            mainWindow.updateMessageListWithStatus(parts);
        }
    }

    // FIXED: Don't auto-refresh on delivery receipts to break the loop
    private void handleDeliveryReceipt(String[] parts) {
        if (mainWindow == null) return;

        try {
            if (parts.length >= 3) {
                int conversationId = Integer.parseInt(parts[1]);
                String userName = parts[2];
                
                // FIXED: Just show notification, don't refresh anything
                mainWindow.updateMessageDeliveryStatusQuiet(conversationId, userName);
            } else {
                System.err.println("Bad DELIVERY_RECEIPT payload - expected at least 3 parts, got " + parts.length);
            }
        } catch (NumberFormatException e) {
            System.err.println("Error parsing delivery receipt: " + e.getMessage());
        }
    }

    // FIXED: Don't auto-refresh on read receipts to break the loop
    private void handleReadReceipt(String[] parts) {
        if (mainWindow == null) return;

        try {
            if (parts.length >= 3) {
                int conversationId = Integer.parseInt(parts[1]);
                String userName = parts[2];
                
                // FIXED: Just show notification, don't refresh anything
                mainWindow.updateMessageReadStatusQuiet(conversationId, userName);
            } else {
                System.err.println("Bad READ_RECEIPT payload - expected at least 3 parts, got " + parts.length);
            }
        } catch (NumberFormatException e) {
            System.err.println("Error parsing read receipt: " + e.getMessage());
        }
    }

    private void handleMessageStatusUpdate(String[] parts) {
        if (parts.length >= 3 && mainWindow != null) {
            try {
                int messageId = Integer.parseInt(parts[1]);
                String status = parts[2];
                
                mainWindow.updateSpecificMessageStatus(messageId, status);
            } catch (NumberFormatException e) {
                System.err.println("Error parsing message status update: " + e.getMessage());
            }
        }
    }
    
    private void handleConversationListWithInfo(String[] parts) {
        if (mainWindow != null) {
            mainWindow.updateConversationListWithInfo(parts);
        }
    }
    
    public boolean isConnected() {
        return isConnected;
    }
    
    public void setMainWindow(MainChatWindow mainWindow) {
        this.mainWindow = mainWindow;
    }
    
    public void setLoginWindow(LoginWindow loginWindow) {
        this.loginWindow = loginWindow;
    }
    
    public void setRegisterWindow(RegisterWindow registerWindow) {
        this.registerWindow = registerWindow;
    }
 }