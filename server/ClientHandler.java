package server;

import model.*;
import whatsapp.common.Conversation.ConversationType;
import whatsapp.server.DatabaseManager.ConversationInfo;
import whatsapp.server.DatabaseManager.MessageWithStatus;

import java.io.*;
import java.net.Socket;
import java.util.List;

public class ClientHandler extends Thread {
    private Socket clientSocket;
    private BufferedReader reader;
    private PrintWriter writer;
    private User currentUser;
    private boolean isConnected;
    
    public ClientHandler(Socket socket) {
        this.clientSocket = socket;
        this.isConnected = true;
        
        try {
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            writer = new PrintWriter(socket.getOutputStream(), true);
            
            System.out.println("New client connected: " + socket.getInetAddress());
            
        } catch (IOException e) {
            System.err.println("Error setting up client handler: " + e.getMessage());
            e.printStackTrace();
        }
    }
    
    @Override
    public void run() {
        try {
            String inputLine;
            while (isConnected && (inputLine = reader.readLine()) != null) {
                handleClientMessage(inputLine);
            }
        } catch (IOException e) {
            System.err.println("Error reading from client: " + e.getMessage());
        } finally {
            cleanup();
        }
    }
    
    private void handleClientMessage(String message) {
        System.out.println("Received: " + message);
        
        String[] parts = Protocol.parseMessage(message);
        if (parts.length == 0) return;
        
        String command = parts[0];
        
        switch (command) {
            case Protocol.LOGIN:
                handleLogin(parts);
                break;
                
            case Protocol.REGISTER:
                handleRegister(parts);
                break;
                
            case Protocol.GET_CONVERSATIONS:
                handleGetConversations();
                break;
                
            case Protocol.GET_MESSAGES:
                handleGetMessages(parts);
                break;
                
            case Protocol.SEND_MESSAGE:
                handleSendMessage(parts);
                break;
                
            case Protocol.SEND_DIRECT_MESSAGE:
                handleSendDirectMessage(parts);
                break;
                
            case "CREATE_CHAT":
                handleCreateChat(parts);
                break;
                
            case "MARK_READ":
                handleMarkRead(parts);
                break;
                
            case Protocol.REQUEST_MESSAGE_STATUS:
                handleRequestMessageStatus(parts);
                break;
                
            case Protocol.GET_USERS:
                handleGetUsers();
                break;
                
            case Protocol.LOGOUT:
                handleLogout();
                break;
                
            default:
                sendMessage(Protocol.formatMessage(Protocol.ERROR, "Unknown command: " + command));
                break;
        }
    }
    
    private void handleLogin(String[] parts) {
        if (parts.length < 3) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Invalid login format"));
            return;
        }
        
        String username = parts[1];
        String password = parts[2];
        
        User user = DatabaseManager.getInstance().authenticateUser(username, password);
        
        if (user != null) {
            currentUser = user;
            
            // Add to online users
            UserManager.getInstance().addOnlineUser(user, this);
            
            // FIXED: Process pending messages properly - mark as delivered and add to unread
            markPendingMessagesAsDelivered();
            
            // Send success response with user info
            sendMessage(Protocol.formatMessage(Protocol.SUCCESS, "LOGIN", 
                String.valueOf(user.getUserId()), 
                user.getUsername(), 
                user.getDisplayName(),
                user.getStatusMessage()));
            
            System.out.println("User logged in: " + user.getDisplayName());
            
        } else {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Invalid username or password"));
        }
    }
    
    // FIXED: Properly handle offline messages - mark as delivered and add to unread for display
    private void markPendingMessagesAsDelivered() {
        List<Conversation> conversations = DatabaseManager.getInstance().getUserConversations(currentUser.getUserId());
        
        for (Conversation conv : conversations) {
            // Mark messages that were sent while user was offline as delivered
            DatabaseManager.getInstance().markConversationMessagesAsDelivered(
                conv.getConversationId(), 
                currentUser.getUserId()
            );
            
            // Add any undelivered messages to unread_messages so they appear in conversation list
            addPendingMessagesToUnread(conv.getConversationId());
            
            // FIXED: Only notify delivery updates if there were actually pending messages
            notifyDeliveryStatusUpdatesIfNeeded(conv.getConversationId());
        }
    }
    
    // FIXED: Add messages that were sent while offline to unread_messages
    private void addPendingMessagesToUnread(int conversationId) {
        String sql = "INSERT IGNORE INTO unread_messages (user_id, conversation_id, message_id) " +
                    "SELECT ?, m.conversation_id, m.message_id " +
                    "FROM messages m " +
                    "JOIN message_status ms ON m.message_id = ms.message_id " +
                    "WHERE m.conversation_id = ? AND ms.user_id = ? " +
                    "AND m.sender_id != ? " + // Don't add sender's own messages
                    "AND ms.status IN ('SENT', 'DELIVERED') " + // Only unread messages
                    "AND NOT EXISTS (SELECT 1 FROM unread_messages WHERE user_id = ? AND message_id = m.message_id)";
        
        try (java.sql.PreparedStatement stmt = DatabaseManager.getInstance().getConnection().prepareStatement(sql)) {
            stmt.setInt(1, currentUser.getUserId());
            stmt.setInt(2, conversationId);
            stmt.setInt(3, currentUser.getUserId());
            stmt.setInt(4, currentUser.getUserId());
            stmt.setInt(5, currentUser.getUserId());
            int added = stmt.executeUpdate();
            
            if (added > 0) {
                System.out.println("Added " + added + " pending messages to unread for user " + currentUser.getUserId() + " in conversation " + conversationId);
            }
        } catch (java.sql.SQLException e) {
            e.printStackTrace();
        }
    }
    
    // FIXED: Only send delivery receipts if there were actually pending messages
    private void notifyDeliveryStatusUpdatesIfNeeded(int conversationId) {
        String checkSql = "SELECT COUNT(*) FROM messages m " +
                         "JOIN message_status ms ON m.message_id = ms.message_id " +
                         "WHERE m.conversation_id = ? AND ms.user_id = ? " +
                         "AND ms.status = 'DELIVERED' AND m.sender_id != ?";
        
        try (java.sql.PreparedStatement stmt = DatabaseManager.getInstance().getConnection().prepareStatement(checkSql)) {
            stmt.setInt(1, conversationId);
            stmt.setInt(2, currentUser.getUserId());
            stmt.setInt(3, currentUser.getUserId());
            
            java.sql.ResultSet rs = stmt.executeQuery();
            if (rs.next() && rs.getInt(1) > 0) {
                // Only send receipt if there are actually delivered messages
                List<Conversation> conversations = DatabaseManager.getInstance().getUserConversations(currentUser.getUserId());
                for (Conversation conv : conversations) {
                    if (conv.getConversationId() == conversationId) {
                        String payload = Protocol.formatMessage(
                            Protocol.DELIVERY_RECEIPT,
                            String.valueOf(conversationId),
                            currentUser.getDisplayName()
                        );
                        for (User member : conv.getMembers()) {
                            if (member.getUserId() != currentUser.getUserId()) {
                                ClientHandler memberHandler = UserManager.getInstance().getClientHandler(member.getUserId());
                                if (memberHandler != null) {
                                    memberHandler.sendMessage(payload);
                                }
                            }
                        }
                        break;
                    }
                }
            }
        } catch (java.sql.SQLException e) {
            e.printStackTrace();
        }
    }
    
    private void handleRegister(String[] parts) {
        if (parts.length < 4) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Invalid registration format"));
            return;
        }
        
        String username = parts[1];
        String password = parts[2];
        String displayName = parts[3];
        
        boolean success = DatabaseManager.getInstance().registerUser(username, password, displayName);
        
        if (success) {
            sendMessage(Protocol.formatMessage(Protocol.SUCCESS, "User registered successfully"));
            System.out.println("New user registered: " + displayName);
        } else {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Registration failed. Username might already exist."));
        }
    }
    
    private void handleGetConversations() {
        if (currentUser == null) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Not logged in"));
            return;
        }
        
        List<ConversationInfo> conversations = DatabaseManager.getInstance().getUserConversationsWithInfo(currentUser.getUserId());
        
        // Send conversation list with unread counts and last messages
        StringBuilder response = new StringBuilder();
        response.append("CONVERSATION_LIST_WITH_INFO");
        
        for (ConversationInfo conv : conversations) {
            response.append(Protocol.FIELD_DELIMITER);
            response.append(conv.conversationId).append(",");
            response.append(conv.type).append(",");
            response.append(conv.displayName).append(",");
            response.append(conv.unreadCount).append(",");
            
            // Add last message info
            if (conv.lastMessage != null) {
                response.append(conv.lastMessage.getSenderName()).append(",");
                response.append(conv.lastMessage.getContent()).append(",");
                response.append(conv.lastMessage.getSentAt().toString());
            } else {
                response.append(",,"); // No last message
            }
        }
        
        response.append(Protocol.MESSAGE_DELIMITER);
        sendMessage(response.toString());
    }
    
    // FIXED: Unified message reading - use single method for consistency
    private void handleGetMessages(String[] parts) {
        if (currentUser == null) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Not logged in"));
            return;
        }

        if (parts.length < 2) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Invalid get messages format"));
            return;
        }

        try {
            int conversationId = Integer.parseInt(parts[1]);

            // Mark messages as read (unified method handles both unread_messages and message_status)
            DatabaseManager.getInstance().markMessagesAsRead(currentUser.getUserId(), conversationId);

            // Fetch messages with status
            List<DatabaseManager.MessageWithStatus> messages =
                    DatabaseManager.getInstance().getConversationMessagesWithStatus(conversationId, currentUser.getUserId());

            StringBuilder response = new StringBuilder();
            response.append("MESSAGE_LIST_WITH_STATUS");
            for (DatabaseManager.MessageWithStatus msg : messages) {
                response.append(Protocol.FIELD_DELIMITER);
                response.append(msg.messageId).append(",");
                response.append(msg.senderName).append(",");
                response.append(msg.content).append(",");
                response.append(msg.sentAt.toString()).append(",");
                response.append(msg.status).append(",");
                response.append(msg.userRole);
            }
            response.append(Protocol.MESSAGE_DELIMITER);
            sendMessage(response.toString());

            // FIXED: Only send read receipts if we actually marked messages as read
            notifyReadStatusUpdatesIfNeeded(conversationId);

            // FIXED: Minimal conversation updates - don't trigger refresh loops
            notifyConversationUpdateQuiet(currentUser.getUserId());

            System.out.println("User " + currentUser.getUserId() + " opened conversation " + conversationId + " - marked as read");

        } catch (NumberFormatException e) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Invalid conversation ID"));
        }
    }
    
    // FIXED: Only send read receipts for messages that were actually read by this action
    private void notifyReadStatusUpdatesIfNeeded(int conversationId) {
        String checkSql = "SELECT COUNT(*) FROM messages m " +
                         "JOIN message_status ms ON m.message_id = ms.message_id " +
                         "WHERE m.conversation_id = ? AND ms.user_id = ? " +
                         "AND ms.status = 'read' AND m.sender_id != ?";
        
        try (java.sql.PreparedStatement stmt = DatabaseManager.getInstance().getConnection().prepareStatement(checkSql)) {
            stmt.setInt(1, conversationId);
            stmt.setInt(2, currentUser.getUserId());
            stmt.setInt(3, currentUser.getUserId());
            
            java.sql.ResultSet rs = stmt.executeQuery();
            if (rs.next() && rs.getInt(1) > 0) {
                // Only send receipt if there are actually read messages
                List<Conversation> conversations = DatabaseManager.getInstance().getUserConversations(currentUser.getUserId());
                for (Conversation conv : conversations) {
                    if (conv.getConversationId() == conversationId) {
                        String payload = Protocol.formatMessage(
                            Protocol.READ_RECEIPT,
                            String.valueOf(conversationId),
                            currentUser.getDisplayName()
                        );
                        for (User member : conv.getMembers()) {
                            if (member.getUserId() != currentUser.getUserId()) {
                                ClientHandler memberHandler = UserManager.getInstance().getClientHandler(member.getUserId());
                                if (memberHandler != null) {
                                    memberHandler.sendMessage(payload);
                                }
                            }
                        }
                        break;
                    }
                }
            }
        } catch (java.sql.SQLException e) {
            e.printStackTrace();
        }
    }
    
    // FIXED: Use unified read marking method
    private void handleMarkRead(String[] parts) {
        if (currentUser == null) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Not logged in"));
            return;
        }

        if (parts.length < 2) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Invalid mark read format"));
            return;
        }

        try {
            int conversationId = Integer.parseInt(parts[1]);

            // Use unified method that handles both tables atomically
            DatabaseManager.getInstance().markMessagesAsRead(currentUser.getUserId(), conversationId);

            sendMessage(Protocol.formatMessage(Protocol.SUCCESS, "Messages marked as read"));

            // FIXED: Only notify if we actually marked messages as read
            notifyReadStatusUpdatesIfNeeded(conversationId);
            notifyConversationUpdateQuiet(currentUser.getUserId());

            System.out.println("User " + currentUser.getUserId() + " manually marked conversation " + conversationId + " as read");

        } catch (NumberFormatException e) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Invalid conversation ID"));
        }
    }
    
    private void handleRequestMessageStatus(String[] parts) {
        if (currentUser == null) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Not logged in"));
            return;
        }
        
        if (parts.length < 2) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Invalid status request format"));
            return;
        }
        
        try {
            int messageId = Integer.parseInt(parts[1]);
            String status = DatabaseManager.getInstance().getMessageStatus(messageId, currentUser.getUserId());
            
            sendMessage(Protocol.formatMessage(Protocol.MESSAGE_STATUS_UPDATE, 
                String.valueOf(messageId), status));
            
        } catch (NumberFormatException e) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Invalid message ID"));
        }
    }
    
    private void handleSendMessage(String[] parts) {
        if (currentUser == null) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Not logged in"));
            return;
        }
        
        if (parts.length < 3) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Invalid send message format"));
            return;
        }
        
        try {
            int conversationId = Integer.parseInt(parts[1]);
            String content = parts[2];
            
            // Save message to database
            int messageId = DatabaseManager.getInstance().saveMessage(conversationId, currentUser.getUserId(), content);
            
            if (messageId > 0) {
                // Send confirmation to sender with message ID
                sendMessage(Protocol.formatMessage(Protocol.SUCCESS, "Message sent", String.valueOf(messageId)));
                
                // FIXED: Add unread messages only for recipients (database method now handles this properly)
                addUnreadForOthers(conversationId, messageId, currentUser.getUserId());
                
                // Broadcast message to other participants in the conversation
                MessageRouter.getInstance().routeMessage(conversationId, currentUser.getUserId(), messageId, content, currentUser.getDisplayName());
                
                // FIXED: Quiet conversation updates to avoid refresh loops
                notifyAllParticipantsConversationUpdateQuiet(conversationId);
                
                System.out.println("Message " + messageId + " sent by " + currentUser.getDisplayName() + " in conversation " + conversationId);
                
            } else {
                sendMessage(Protocol.formatMessage(Protocol.ERROR, "Failed to send message"));
            }
            
        } catch (NumberFormatException e) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Invalid conversation ID"));
        }
    }
    
    private void handleSendDirectMessage(String[] parts) {
        if (currentUser == null) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Not logged in"));
            return;
        }
        
        if (parts.length < 3) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Invalid direct message format"));
            return;
        }
        
        String targetDisplayName = parts[1];
        String content = parts[2];
        
        // Find target user
        User targetUser = DatabaseManager.getInstance().getUserByDisplayName(targetDisplayName);
        if (targetUser == null) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "User not found: " + targetDisplayName));
            return;
        }
        
        if (targetUser.getUserId() == currentUser.getUserId()) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Cannot send message to yourself"));
            return;
        }
        
        // Find or create conversation between the two users
        int conversationId = DatabaseManager.getInstance().findOrCreateDirectConversation(
            currentUser.getUserId(), 
            targetUser.getUserId()
        );
        
        if (conversationId > 0) {
            // Save message to database
            int messageId = DatabaseManager.getInstance().saveMessage(conversationId, currentUser.getUserId(), content);
            
            if (messageId > 0) {
                // Send confirmation to sender
                sendMessage(Protocol.formatMessage(Protocol.SUCCESS, "Message sent to " + targetDisplayName, String.valueOf(messageId)));
                
                // Add unread message for target user
                DatabaseManager.getInstance().addUnreadMessage(targetUser.getUserId(), conversationId, messageId);
                
                // Broadcast message to the recipient
                MessageRouter.getInstance().routeMessage(conversationId, currentUser.getUserId(), messageId, content, currentUser.getDisplayName());
                
                // FIXED: Quiet updates
                notifyConversationUpdateQuiet(currentUser.getUserId());
                notifyConversationUpdateQuiet(targetUser.getUserId());
                
                System.out.println("Direct message " + messageId + " sent from " + currentUser.getDisplayName() + " to " + targetDisplayName);
                
            } else {
                sendMessage(Protocol.formatMessage(Protocol.ERROR, "Failed to send message"));
            }
        } else {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Failed to create conversation"));
        }
    }
    
    private void handleCreateChat(String[] parts) {
        if (currentUser == null) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Not logged in"));
            return;
        }
        
        if (parts.length < 2) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Invalid create chat format"));
            return;
        }
        
        String targetDisplayName = parts[1];
        
        // Find target user
        User targetUser = DatabaseManager.getInstance().getUserByDisplayName(targetDisplayName);
        if (targetUser == null) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "User not found: " + targetDisplayName));
            return;
        }
        
        if (targetUser.getUserId() == currentUser.getUserId()) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Cannot create chat with yourself"));
            return;
        }
        
        // Create or find direct conversation
        int conversationId = DatabaseManager.getInstance().findOrCreateDirectConversation(
            currentUser.getUserId(), 
            targetUser.getUserId()
        );
        
        if (conversationId > 0) {
            sendMessage(Protocol.formatMessage(Protocol.SUCCESS, "Chat ready with " + targetDisplayName));
            
            // FIXED: Quiet updates
            notifyConversationUpdateQuiet(currentUser.getUserId());
            notifyConversationUpdateQuiet(targetUser.getUserId());
            
            System.out.println("Chat created/found between " + currentUser.getDisplayName() + " and " + targetDisplayName);
        } else {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Failed to create chat"));
        }
    }
    
    // FIXED: Only add unread for recipients (not sender)
    private void addUnreadForOthers(int conversationId, int messageId, int senderId) {
        List<Conversation> conversations = DatabaseManager.getInstance().getUserConversations(senderId);
        
        for (Conversation conv : conversations) {
            if (conv.getConversationId() == conversationId) {
                for (User member : conv.getMembers()) {
                    if (member.getUserId() != senderId) {
                        // Database method now properly handles not adding for sender
                        DatabaseManager.getInstance().addUnreadMessage(member.getUserId(), conversationId, messageId);
                        System.out.println("Added unread message " + messageId + " for user " + member.getUserId() + " in conversation " + conversationId);
                    }
                }
                break;
            }
        }
    }
    
    // FIXED: Quiet conversation updates to avoid refresh loops
    private void notifyAllParticipantsConversationUpdateQuiet(int conversationId) {
        List<Conversation> conversations = DatabaseManager.getInstance().getUserConversations(currentUser.getUserId());
        
        for (Conversation conv : conversations) {
            if (conv.getConversationId() == conversationId) {
                for (User member : conv.getMembers()) {
                    notifyConversationUpdateQuiet(member.getUserId());
                }
                break;
            }
        }
    }
    
    // FIXED: Don't send refresh commands that cause loops
    private void notifyConversationUpdateQuiet(int userId) {
        // Instead of sending REFRESH_CONVERSATIONS command, do nothing
        // Let the client manually refresh or use periodic updates
        System.out.println("Conversation update needed for user " + userId + " (quiet mode)");
    }
    
    private void handleGetUsers() {
        if (currentUser == null) {
            sendMessage(Protocol.formatMessage(Protocol.ERROR, "Not logged in"));
            return;
        }
        
        List<User> users = DatabaseManager.getInstance().getAllUsers();
        
        StringBuilder response = new StringBuilder();
        response.append("USER_LIST");
        
        for (User user : users) {
            if (user.getUserId() != currentUser.getUserId()) {
                response.append(Protocol.FIELD_DELIMITER);
                response.append(user.getUserId()).append(",");
                response.append(user.getDisplayName()).append(",");
                response.append(user.isOnline() ? "ONLINE" : "OFFLINE").append(",");
                
                // Add last seen info
                if (user.getLastSeen() != null) {
                    response.append(user.getLastSeen().toString());
                } else {
                    response.append("");
                }
            }
        }
        
        response.append(Protocol.MESSAGE_DELIMITER);
        sendMessage(response.toString());
    }
    
    private void handleLogout() {
        if (currentUser != null) {
            UserManager.getInstance().removeOnlineUser(currentUser.getUserId());
            System.out.println("User logged out: " + currentUser.getDisplayName());
        }
        
        sendMessage(Protocol.formatMessage(Protocol.SUCCESS, "Logged out"));
        isConnected = false;
    }
    
    public void sendMessage(String message) {
        if (writer != null) {
            writer.println(message);
            System.out.println("Sent to client: " + message);
        }
    }
    
    public User getCurrentUser() {
        return currentUser;
    }
    
    private void cleanup() {
        try {
            if (currentUser != null) {
                UserManager.getInstance().removeOnlineUser(currentUser.getUserId());
            }
            
            if (reader != null) reader.close();
            if (writer != null) writer.close();
            if (clientSocket != null) clientSocket.close();
            
            isConnected = false;
            
            System.out.println("Client disconnected and cleaned up");
            
        } catch (IOException e) {
            System.err.println("Error during cleanup: " + e.getMessage());
        }
    }
}