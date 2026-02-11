package server;

import model.*;
import model.Conversation.ConversationType;

import java.io.FileInputStream;
import java.io.IOException;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.time.Instant;


public class DatabaseManager {
    private static DatabaseManager instance;
    private Connection connection;
    
    private DatabaseManager() {
        connect();
    }
    
    public static DatabaseManager getInstance() {
        if (instance == null) {
            instance = new DatabaseManager();
        }
        return instance;
    }
    
    private void connect() {
        try {
            Properties props = new Properties();
            props.load(new FileInputStream("server/config/database.properties"));
            
            String url = props.getProperty("db.url");
            String username = props.getProperty("db.username");
            String password = props.getProperty("db.password");
            
            Class.forName("com.mysql.cj.jdbc.Driver");
            setConnection(DriverManager.getConnection(url, username, password));
            
            System.out.println("Database connected successfully!");
            
        } catch (Exception e) {
            System.err.println("Database connection failed: " + e.getMessage());
            e.printStackTrace();
        }
    }
    
    // User authentication
    public User authenticateUser(String username, String password) {
        String sql = "SELECT user_id, username, display_name, status_message FROM users WHERE username = ? AND password_hash = ?";
        
        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setString(1, username);
            stmt.setString(2, password); // In real app, hash the password first
            
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                User user = new User();
                user.setUserId(rs.getInt("user_id"));
                user.setUsername(rs.getString("username"));
                user.setDisplayName(rs.getString("display_name"));
                user.setStatusMessage(rs.getString("status_message"));
                return user;
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }
    
    // Register new user
    public boolean registerUser(String username, String password, String displayName) {
        String sql = "INSERT INTO users (username, password_hash, display_name) VALUES (?, ?, ?)";
        
        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setString(1, username);
            stmt.setString(2, password); // In real app, hash the password
            stmt.setString(3, displayName);
            
            int result = stmt.executeUpdate();
            return result > 0;
            
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }
    
    // Update user online status
    public void updateUserOnlineStatus(int userId, boolean isOnline) {
        String sql = "UPDATE users SET is_online = ?, last_seen = CURRENT_TIMESTAMP WHERE user_id = ?";
        
        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setBoolean(1, isOnline);
            stmt.setInt(2, userId);
            stmt.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
    
    // Get all users
    public List<User> getAllUsers() {
        List<User> users = new ArrayList<>();
        String sql = "SELECT user_id, username, display_name, status_message, is_online, last_seen FROM users";
        
        try (Statement stmt = getConnection().createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            
            while (rs.next()) {
                User user = new User();
                user.setUserId(rs.getInt("user_id"));
                user.setUsername(rs.getString("username"));
                user.setDisplayName(rs.getString("display_name"));
                user.setStatusMessage(rs.getString("status_message"));
                user.setOnline(rs.getBoolean("is_online"));
                
                Timestamp lastSeen = rs.getTimestamp("last_seen");
                if (lastSeen != null) {
                    user.setLastSeen(lastSeen.toLocalDateTime());
                }
                
                users.add(user);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return users;
    }
    
    // Get conversations for a user
    public List<Conversation> getUserConversations(int userId) {
        List<Conversation> conversations = new ArrayList<>();
        String sql = "SELECT c.conversation_id, c.name, c.type, c.created_by, c.created_at " +
                    "FROM conversations c " +
                    "JOIN conversation_members cm ON c.conversation_id = cm.conversation_id " +
                    "WHERE cm.user_id = ? AND cm.is_active = TRUE " +
                    "ORDER BY c.conversation_id";
        
        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setInt(1, userId);
            ResultSet rs = stmt.executeQuery();
            
            while (rs.next()) {
                Conversation conv = new Conversation();
                conv.setConversationId(rs.getInt("conversation_id"));
                conv.setName(rs.getString("name"));
                conv.setType(ConversationType.valueOf(rs.getString("type")));
                conv.setCreatedBy(rs.getInt("created_by"));
                
                Timestamp createdAt = rs.getTimestamp("created_at");
                if (createdAt != null) {
                    conv.setCreatedAt(createdAt.toLocalDateTime());
                }
                
                // Load members for this conversation
                loadConversationMembers(conv);
                
                conversations.add(conv);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return conversations;
    }
    
    // Load members for a conversation
    private void loadConversationMembers(Conversation conversation) {
        String sql = "SELECT u.user_id, u.username, u.display_name, u.status_message, u.is_online " +
                    "FROM users u " +
                    "JOIN conversation_members cm ON u.user_id = cm.user_id " +
                    "WHERE cm.conversation_id = ? AND cm.is_active = TRUE";
        
        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setInt(1, conversation.getConversationId());
            ResultSet rs = stmt.executeQuery();
            
            while (rs.next()) {
                User user = new User();
                user.setUserId(rs.getInt("user_id"));
                user.setUsername(rs.getString("username"));
                user.setDisplayName(rs.getString("display_name"));
                user.setStatusMessage(rs.getString("status_message"));
                user.setOnline(rs.getBoolean("is_online"));
                
                conversation.addMember(user);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
    
    // FIXED: Save message with consistent status tracking
    public int saveMessage(int conversationId, int senderId, String content) {
        String insertMsgSql = "INSERT INTO messages (conversation_id, sender_id, content, message_type) VALUES (?, ?, ?, 'TEXT')";
        String seedStatusSql = "INSERT INTO message_status (message_id, user_id, status) " +
                              "SELECT ?, cm.user_id, CASE WHEN cm.user_id = ? THEN 'SENT' ELSE 'SENT' END " +
                              "FROM conversation_members cm " +
                              "WHERE cm.conversation_id = ? AND cm.is_active = TRUE";

        boolean oldAutoCommit = true;
        try (PreparedStatement insertMsg = getConnection().prepareStatement(insertMsgSql, Statement.RETURN_GENERATED_KEYS);
             PreparedStatement seedStatus = getConnection().prepareStatement(seedStatusSql)) {

            // Begin transaction
            oldAutoCommit = getConnection().getAutoCommit();
            getConnection().setAutoCommit(false);

            // Insert message
            insertMsg.setInt(1, conversationId);
            insertMsg.setInt(2, senderId);
            insertMsg.setString(3, content);
            int result = insertMsg.executeUpdate();
            if (result == 0) {
                getConnection().rollback();
                return -1;
            }

            // Get generated message_id
            int messageId;
            try (ResultSet keys = insertMsg.getGeneratedKeys()) {
                if (!keys.next()) {
                    getConnection().rollback();
                    return -1;
                }
                messageId = keys.getInt(1);
            }

            // Seed message_status rows for ALL conversation members (including sender)
            seedStatus.setInt(1, messageId);
            seedStatus.setInt(2, senderId);
            seedStatus.setInt(3, conversationId);
            seedStatus.executeUpdate();

            getConnection().commit();
            return messageId;

        } catch (SQLException e) {
            try { getConnection().rollback(); } catch (SQLException ignore) {}
            e.printStackTrace();
            return -1;
        } finally {
            try { getConnection().setAutoCommit(oldAutoCommit); } catch (SQLException ignore) {}
        }
    }
    
    // Get messages for a conversation
    public List<Message> getConversationMessages(int conversationId) {
        List<Message> messages = new ArrayList<>();
        String sql = "SELECT m.message_id, m.conversation_id, m.sender_id, m.content, m.sent_at, " +
                    "u.display_name as sender_name " +
                    "FROM messages m " +
                    "JOIN users u ON m.sender_id = u.user_id " +
                    "WHERE m.conversation_id = ? " +
                    "ORDER BY m.sent_at";
        
        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setInt(1, conversationId);
            ResultSet rs = stmt.executeQuery();
            
            while (rs.next()) {
                Message message = new Message();
                message.setMessageId(rs.getInt("message_id"));
                message.setConversationId(rs.getInt("conversation_id"));
                message.setSenderId(rs.getInt("sender_id"));
                message.setContent(rs.getString("content"));
                message.setSenderName(rs.getString("sender_name"));
                
                Timestamp sentAt = rs.getTimestamp("sent_at");
                if (sentAt != null) {
                    message.setSentAt(sentAt.toLocalDateTime());
                }
                
                messages.add(message);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return messages;
    }
    
    // Create direct conversation between two users
    public int createDirectConversation(int user1Id, int user2Id) {
        String createSql = "INSERT INTO conversations (type, created_by) VALUES ('DIRECT', ?)";
        try (PreparedStatement stmt = getConnection().prepareStatement(createSql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setInt(1, user1Id);
            
            int result = stmt.executeUpdate();
            if (result > 0) {
                ResultSet keys = stmt.getGeneratedKeys();
                if (keys.next()) {
                    int conversationId = keys.getInt(1);
                    
                    // Add both users to the conversation
                    addUserToConversation(conversationId, user1Id);
                    addUserToConversation(conversationId, user2Id);
                    
                    System.out.println("Created new conversation ID: " + conversationId + " between users " + user1Id + " and " + user2Id);
                    return conversationId;
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return -1;
    }
    
    public int findOrCreateDirectConversation(int user1Id, int user2Id) {
        // First check if conversation already exists between these users (bidirectional check)
        String checkSql = "SELECT c.conversation_id FROM conversations c " +
                         "JOIN conversation_members cm1 ON c.conversation_id = cm1.conversation_id " +
                         "JOIN conversation_members cm2 ON c.conversation_id = cm2.conversation_id " +
                         "WHERE c.type = 'DIRECT' AND " +
                         "((cm1.user_id = ? AND cm2.user_id = ?) OR (cm1.user_id = ? AND cm2.user_id = ?)) " +
                         "AND cm1.is_active = TRUE AND cm2.is_active = TRUE " +
                         "AND cm1.user_id != cm2.user_id";
        
        try (PreparedStatement stmt = getConnection().prepareStatement(checkSql)) {
            stmt.setInt(1, user1Id);
            stmt.setInt(2, user2Id);
            stmt.setInt(3, user2Id);
            stmt.setInt(4, user1Id);
            
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                int existingConvId = rs.getInt("conversation_id");
                System.out.println("Found existing conversation: " + existingConvId + " between users " + user1Id + " and " + user2Id);
                return existingConvId;
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        
        System.out.println("Creating new conversation between users " + user1Id + " and " + user2Id);
        return createDirectConversation(user1Id, user2Id);
    }
    
    // Add user to conversation
    private void addUserToConversation(int conversationId, int userId) {
        String sql = "INSERT INTO conversation_members (conversation_id, user_id) VALUES (?, ?)";
        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setInt(1, conversationId);
            stmt.setInt(2, userId);
            stmt.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
    
    public User getUserByDisplayName(String displayName) {
        String sql = "SELECT user_id, username, display_name, status_message, is_online FROM users WHERE display_name = ?";
        
        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setString(1, displayName);
            ResultSet rs = stmt.executeQuery();
            
            if (rs.next()) {
                User user = new User();
                user.setUserId(rs.getInt("user_id"));
                user.setUsername(rs.getString("username"));
                user.setDisplayName(rs.getString("display_name"));
                user.setStatusMessage(rs.getString("status_message"));
                user.setOnline(rs.getBoolean("is_online"));
                return user;
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }
    
    // FIXED: Unified unread tracking - only add to unread_messages for recipients who haven't read
    public void addUnreadMessage(int userId, int conversationId, int messageId) {
        // Only add unread entry if this isn't the sender and message isn't already read
        String checkSenderSql = "SELECT sender_id FROM messages WHERE message_id = ?";
        String unreadSql = "INSERT IGNORE INTO unread_messages (user_id, conversation_id, message_id) " +
                          "SELECT ?, ?, ? FROM DUAL " +
                          "WHERE NOT EXISTS (SELECT 1 FROM message_status WHERE message_id = ? AND user_id = ? AND status = 'READ')";

        try (PreparedStatement checkStmt = getConnection().prepareStatement(checkSenderSql);
             PreparedStatement unreadStmt = getConnection().prepareStatement(unreadSql)) {

            // Check if user is the sender
            checkStmt.setInt(1, messageId);
            ResultSet rs = checkStmt.executeQuery();
            if (rs.next() && rs.getInt("sender_id") == userId) {
                // Don't add unread for sender
                return;
            }

            // Add unread entry only if not already read
            unreadStmt.setInt(1, userId);
            unreadStmt.setInt(2, conversationId);
            unreadStmt.setInt(3, messageId);
            unreadStmt.setInt(4, messageId);
            unreadStmt.setInt(5, userId);
            unreadStmt.executeUpdate();

        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    // FIXED: Synchronized read marking - clear unread and update status atomically
    public void markMessagesAsRead(int userId, int conversationId) {
        String deleteUnreadSql = "DELETE FROM unread_messages WHERE user_id = ? AND conversation_id = ?";
        String updateStatusSql = "UPDATE message_status ms " +
                               "JOIN messages m ON ms.message_id = m.message_id " +
                               "SET ms.status = 'read', ms.read_at = CURRENT_TIMESTAMP " +
                               "WHERE m.conversation_id = ? AND ms.user_id = ? " +
                               "AND ms.status IN ('SENT', 'DELIVERED') " +
                               "AND m.sender_id != ?";
        
        boolean oldAutoCommit = true;
        try (PreparedStatement deleteStmt = getConnection().prepareStatement(deleteUnreadSql);
             PreparedStatement updateStmt = getConnection().prepareStatement(updateStatusSql)) {
            
            oldAutoCommit = getConnection().getAutoCommit();
            getConnection().setAutoCommit(false);
            
            // Remove from unread_messages
            deleteStmt.setInt(1, userId);
            deleteStmt.setInt(2, conversationId);
            int deletedCount = deleteStmt.executeUpdate();
            
            // Update message_status (don't mark sender's own messages as read)
            updateStmt.setInt(1, conversationId);
            updateStmt.setInt(2, userId);
            updateStmt.setInt(3, userId);
            int updatedCount = updateStmt.executeUpdate();
            
            getConnection().commit();
            System.out.println("Marked " + deletedCount + " unread messages and " + updatedCount + " status entries as read for user " + userId + " in conversation " + conversationId);
            
        } catch (SQLException e) {
            try { getConnection().rollback(); } catch (SQLException ignore) {}
            e.printStackTrace();
        } finally {
            try { getConnection().setAutoCommit(oldAutoCommit); } catch (SQLException ignore) {}
        }
    }

    // FIXED: Use unread_messages table for accurate count
    public int getUnreadCount(int userId, int conversationId) {
        String sql = "SELECT COUNT(*) FROM unread_messages WHERE user_id = ? AND conversation_id = ?";
        
        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setInt(1, userId);
            stmt.setInt(2, conversationId);
            ResultSet rs = stmt.executeQuery();
            
            if (rs.next()) {
                return rs.getInt(1);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    // Get total unread count for a user
    public int getTotalUnreadCount(int userId) {
        String sql = "SELECT COUNT(*) FROM unread_messages WHERE user_id = ?";
        
        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setInt(1, userId);
            ResultSet rs = stmt.executeQuery();
            
            if (rs.next()) {
                return rs.getInt(1);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    // Get last message for each conversation (for preview)
    public Message getLastMessage(int conversationId) {
        String sql = "SELECT m.message_id, m.conversation_id, m.sender_id, m.content, m.sent_at, " +
                    "u.display_name as sender_name " +
                    "FROM messages m " +
                    "JOIN users u ON m.sender_id = u.user_id " +
                    "WHERE m.conversation_id = ? " +
                    "ORDER BY m.sent_at DESC LIMIT 1";
        
        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setInt(1, conversationId);
            ResultSet rs = stmt.executeQuery();
            
            if (rs.next()) {
                Message message = new Message();
                message.setMessageId(rs.getInt("message_id"));
                message.setConversationId(rs.getInt("conversation_id"));
                message.setSenderId(rs.getInt("sender_id"));
                message.setContent(rs.getString("content"));
                message.setSenderName(rs.getString("sender_name"));
                
                Timestamp sentAt = rs.getTimestamp("sent_at");
                if (sentAt != null) {
                    message.setSentAt(sentAt.toLocalDateTime());
                }
                
                return message;
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    // FIXED: Use unread_messages for accurate conversation info
    public List<ConversationInfo> getUserConversationsWithInfo(int userId) {
        List<ConversationInfo> conversations = new ArrayList<>();
        String sql = "SELECT c.conversation_id, c.name, c.type, c.created_by, c.created_at " +
                    "FROM conversations c " +
                    "JOIN conversation_members cm ON c.conversation_id = cm.conversation_id " +
                    "WHERE cm.user_id = ? AND cm.is_active = TRUE " +
                    "ORDER BY c.conversation_id DESC";
        
        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setInt(1, userId);
            ResultSet rs = stmt.executeQuery();
            
            while (rs.next()) {
                int conversationId = rs.getInt("conversation_id");
                String name = rs.getString("name");
                String type = rs.getString("type");
                
                // Get conversation name for direct chats
                String displayName = name;
                if ("DIRECT".equals(type)) {
                    displayName = getOtherUserName(conversationId, userId);
                }
                
                // Get unread count from unread_messages table
                int unreadCount = getUnreadCount(userId, conversationId);
                
                // Get last message
                Message lastMessage = getLastMessage(conversationId);
                
                ConversationInfo info = new ConversationInfo();
                info.conversationId = conversationId;
                info.displayName = displayName;
                info.type = type;
                info.unreadCount = unreadCount;
                info.lastMessage = lastMessage;
                
                conversations.add(info);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return conversations;
    }

    // Helper method to get other user's name in direct chat
    private String getOtherUserName(int conversationId, int currentUserId) {
        String sql = "SELECT u.display_name FROM users u " +
                    "JOIN conversation_members cm ON u.user_id = cm.user_id " +
                    "WHERE cm.conversation_id = ? AND u.user_id != ? AND cm.is_active = TRUE";
        
        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setInt(1, conversationId);
            stmt.setInt(2, currentUserId);
            ResultSet rs = stmt.executeQuery();
            
            if (rs.next()) {
                return rs.getString("display_name");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return "Unknown User";
    }

    // Helper class for conversation info
    public static class ConversationInfo {
        public int conversationId;
        public String displayName;
        public String type;
        public int unreadCount;
        public Message lastMessage;
    }
    
    // FIXED: Update status only for recipients (not sender)
    public void markMessageAsDelivered(int messageId, int userId) {
        String sql = "UPDATE message_status ms " +
                    "JOIN messages m ON ms.message_id = m.message_id " +
                    "SET ms.status = 'DELIVERED', ms.delivered_at = CURRENT_TIMESTAMP " +
                    "WHERE ms.message_id = ? AND ms.user_id = ? AND ms.status = 'SENT' AND m.sender_id != ?";
        
        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setInt(1, messageId);
            stmt.setInt(2, userId);
            stmt.setInt(3, userId); // Don't mark sender's own message as delivered
            int updated = stmt.executeUpdate();
            
            if (updated > 0) {
                System.out.println("Message " + messageId + " marked as delivered to user " + userId);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    // FIXED: Update status only for recipients (not sender)
    public void markMessageAsRead(int messageId, int userId) {
        String sql = "UPDATE message_status ms " +
                    "JOIN messages m ON ms.message_id = m.message_id " +
                    "SET ms.status = 'read', ms.read_at = CURRENT_TIMESTAMP " +
                    "WHERE ms.message_id = ? AND ms.user_id = ? AND ms.status IN ('SENT', 'DELIVERED') AND m.sender_id != ?";
        
        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setInt(1, messageId);
            stmt.setInt(2, userId);
            stmt.setInt(3, userId); // Don't mark sender's own message as read
            int updated = stmt.executeUpdate();
            
            if (updated > 0) {
                System.out.println("Message " + messageId + " marked as read by user " + userId);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    // FIXED: Mark all conversation messages as delivered for user (excluding sender's own messages)
    public void markConversationMessagesAsDelivered(int conversationId, int userId) {
        String sql = "UPDATE message_status ms " +
                    "JOIN messages m ON ms.message_id = m.message_id " +
                    "SET ms.status = 'DELIVERED', ms.delivered_at = CURRENT_TIMESTAMP " +
                    "WHERE m.conversation_id = ? AND ms.user_id = ? AND ms.status = 'SENT' AND m.sender_id != ?";
        
        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setInt(1, conversationId);
            stmt.setInt(2, userId);
            stmt.setInt(3, userId); // Don't mark sender's own messages
            int updated = stmt.executeUpdate();
            
            if (updated > 0) {
                System.out.println("Marked " + updated + " messages as delivered in conversation " + conversationId + " for user " + userId);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    // FIXED: Mark conversation messages as read (excluding sender's own messages) and sync with unread
    public void markConversationMessagesAsRead(int conversationId, int userId) {
        // This method now delegates to the unified markMessagesAsRead method
        markMessagesAsRead(userId, conversationId);
    }

    // FIXED: Get status for sender - only consider recipients' status
    public String getMessageStatus(int messageId, int senderId) {
        String sql = "SELECT " +
                    "COUNT(CASE WHEN ms.status = 'read' THEN 1 END) as read_count, " +
                    "COUNT(CASE WHEN ms.status = 'DELIVERED' THEN 1 END) as delivered_count, " +
                    "COUNT(CASE WHEN ms.status = 'SENT' THEN 1 END) as sent_count, " +
                    "COUNT(*) as total_recipients " +
                    "FROM message_status ms " +
                    "JOIN messages m ON ms.message_id = m.message_id " +
                    "WHERE ms.message_id = ? AND m.sender_id = ? AND ms.user_id != ?";
        
        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setInt(1, messageId);
            stmt.setInt(2, senderId);
            stmt.setInt(3, senderId); // Exclude sender from status calculation
            ResultSet rs = stmt.executeQuery();
            
            if (rs.next()) {
                int readCount = rs.getInt("read_count");
                int deliveredCount = rs.getInt("delivered_count");
                int sentCount = rs.getInt("sent_count");
                int totalRecipients = rs.getInt("total_recipients");
                
                if (totalRecipients == 0) return "SENT"; // No recipients
                
                // Determine overall status
                if (readCount == totalRecipients) {
                    return "READ"; // All recipients have read
                } else if (deliveredCount + readCount == totalRecipients) {
                    return "DELIVERED"; // All delivered or read
                } else {
                    return "SENT"; // Some still pending
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return "SENT"; // Default status
    }

    // Returns the DB 'sent_at' as an Instant for the given message ID.
    public Instant getMessageSentAtInstant(int messageId) {
        String sql = "SELECT sent_at FROM messages WHERE message_id = ?";
        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setInt(1, messageId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    Timestamp ts = rs.getTimestamp("sent_at");
                    return (ts != null) ? ts.toInstant() : null;
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    // FIXED: Enhanced messages with proper status calculation
 // FIXED: Ensure consistent timestamp handling in database retrieval
    public List<MessageWithStatus> getConversationMessagesWithStatus(int conversationId, int requestingUserId) {
        List<MessageWithStatus> messages = new ArrayList<>();
        // FIXED: Convert timestamp to consistent local timezone
        String sql = "SELECT m.message_id, m.conversation_id, m.sender_id, m.content, " +
                    "CONVERT_TZ(m.sent_at, @@session.time_zone, '+00:00') as sent_at_utc, " +
                    "u.display_name as sender_name " +
                    "FROM messages m " +
                    "JOIN users u ON m.sender_id = u.user_id " +
                    "WHERE m.conversation_id = ? " +
                    "ORDER BY m.sent_at";
        
        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setInt(1, conversationId);
            ResultSet rs = stmt.executeQuery();
            
            while (rs.next()) {
                MessageWithStatus message = new MessageWithStatus();
                message.messageId = rs.getInt("message_id");
                message.conversationId = rs.getInt("conversation_id");
                message.senderId = rs.getInt("sender_id");
                message.content = rs.getString("content");
                message.senderName = rs.getString("sender_name");
                
                // FIXED: Handle timestamp consistently
                Timestamp sentAt = rs.getTimestamp("sent_at_utc");
                if (sentAt != null) {
                    // Convert to local timezone consistently
                    message.sentAt = sentAt.toInstant()
                        .atZone(java.time.ZoneId.systemDefault())
                        .toLocalDateTime();
                }
                
                // Role and status determination
                if (message.senderId == requestingUserId) {
                    message.userRole = "SENDER";
                    message.status = getMessageStatusForSender(message.messageId, message.senderId);
                } else {
                    message.userRole = "RECIPIENT";
                    message.status = "RECEIVED";
                }
                
                messages.add(message);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return messages;
    }
    
    // FIXED: Only look at recipients' status, exclude sender
    private String getMessageStatusForSender(int messageId, int senderId) {
        String sql = "SELECT " +
                    "SUM(CASE WHEN ms.status = 'read' THEN 1 ELSE 0 END) AS read_count, " +
                    "SUM(CASE WHEN ms.status = 'DELIVERED' THEN 1 ELSE 0 END) AS delivered_count, " +
                    "SUM(CASE WHEN ms.status = 'SENT' THEN 1 ELSE 0 END) AS sent_count, " +
                    "COUNT(*) AS total_recipients " +
                    "FROM message_status ms " +
                    "WHERE ms.message_id = ? AND ms.user_id != ?";

        try (PreparedStatement stmt = getConnection().prepareStatement(sql)) {
            stmt.setInt(1, messageId);
            stmt.setInt(2, senderId); // Exclude sender
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    int read = rs.getInt("read_count");
                    int deliv = rs.getInt("delivered_count");
                    int sent = rs.getInt("sent_count");
                    int total = rs.getInt("total_recipients");

                    if (total == 0) return "SENT";            // no recipients
                    if (read == total) return "READ";          // everyone read
                    if (read + deliv == total) return "DELIVERED"; // all at least delivered
                    return "SENT";                              // some still only SENT
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return "SENT";
    }

    // Helper class for messages with status
    public static class MessageWithStatus {
        public int messageId;
        public int conversationId;
        public int senderId;
        public String content;
        public String senderName;
        public LocalDateTime sentAt;
        public String status; // SENT, DELIVERED, READ, RECEIVED
        public String userRole; // SENDER, RECIPIENT
    }
    
    // Close database connection
    public void close() {
        try {
            if (getConnection() != null && !getConnection().isClosed()) {
                getConnection().close();
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

	public Connection getConnection() {
		return connection;
	}

	public void setConnection(Connection connection) {
		this.connection = connection;
	}
}