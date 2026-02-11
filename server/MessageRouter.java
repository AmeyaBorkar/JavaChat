package server;
import java.time.Instant;
import java.time.LocalDateTime;

import model.*;
import whatsapp.common.Conversation.ConversationType;

import java.util.List;

public class MessageRouter {
   private static MessageRouter instance;
   
   private MessageRouter() {}
   
   public static MessageRouter getInstance() {
       if (instance == null) {
           instance = new MessageRouter();
       }
       return instance;
   }
   
// FIXED: Route message with consistent local timestamp
public void routeMessage(int conversationId, int senderId, int messageId, String content, String senderName) {
    // FIXED: Use local timestamp instead of UTC to avoid timezone date shifts
    String wireTs = LocalDateTime.now().toString(); // Always local timezone

    // Find target conversation
    List<Conversation> conversations = DatabaseManager.getInstance().getUserConversations(senderId);
    Conversation targetConversation = null;
    for (Conversation conv : conversations) {
        if (conv.getConversationId() == conversationId) {
            targetConversation = conv;
            break;
        }
    }
    if (targetConversation == null) {
        System.err.println("Conversation not found: " + conversationId);
        return;
    }

    // Build message payload
    String messageToSend = Protocol.formatMessage(
        Protocol.NEW_MESSAGE,
        String.valueOf(conversationId),
        String.valueOf(messageId),
        senderName,
        content,
        wireTs
    );

    // Send to recipients and handle delivery status properly
    for (User member : targetConversation.getMembers()) {
        if (member.getUserId() == senderId) continue; // Skip sender

        boolean isOnline = UserManager.getInstance().sendMessageToUser(member.getUserId(), messageToSend);
        
        if (isOnline) {
            // User is online - mark as delivered and add to unread
            DatabaseManager.getInstance().markMessageAsDelivered(messageId, member.getUserId());
            DatabaseManager.getInstance().addUnreadMessage(member.getUserId(), conversationId, messageId);

            // Send delivery receipt to sender
            ClientHandler senderHandler = UserManager.getInstance().getClientHandler(senderId);
            if (senderHandler != null) {
                String receipt = Protocol.formatMessage(
                    Protocol.DELIVERY_RECEIPT,
                    String.valueOf(conversationId),
                    member.getDisplayName()
                );
                senderHandler.sendMessage(receipt);
            }

            System.out.println("Message delivered to online user: " + member.getDisplayName());
        } else {
            // User is offline - message stays in SENT status, will be processed on login
            System.out.println("User offline, message pending delivery: " + member.getDisplayName());
        }
    }
}
   
   // Create direct conversation and send first message
   public int createDirectConversationAndSendMessage(int senderId, int recipientId, String content) {
       // Create or get existing direct conversation
       int conversationId = DatabaseManager.getInstance().createDirectConversation(senderId, recipientId);
       
       if (conversationId > 0) {
           // Save the message
           int messageId = DatabaseManager.getInstance().saveMessage(conversationId, senderId, content);
           
           if (messageId > 0) {
               // Get sender info
               User sender = UserManager.getInstance().getUserProfile(senderId);
               String senderName = sender != null ? sender.getDisplayName() : "Unknown";
               
               // Route the message
               routeMessage(conversationId, senderId, messageId, content, senderName);
               
               return conversationId;
           }
       }
       
       return -1;
   }
   
   // Broadcast system message to conversation (e.g., "User joined group")
   public void broadcastSystemMessage(int conversationId, String systemMessage) {
       String messageToSend = Protocol.formatMessage("SYSTEM_MESSAGE", 
           String.valueOf(conversationId),
           systemMessage,
           java.time.LocalDateTime.now().toString());
       
       // Get all participants in the conversation
       List<User> allUsers = DatabaseManager.getInstance().getAllUsers();
       
       for (User user : allUsers) {
           List<Conversation> userConversations = DatabaseManager.getInstance().getUserConversations(user.getUserId());
           
           for (Conversation conv : userConversations) {
               if (conv.getConversationId() == conversationId) {
                   UserManager.getInstance().sendMessageToUser(user.getUserId(), messageToSend);
                   break;
               }
           }
       }
   }
   
   // Send notification to user about new conversation
   public void notifyNewConversation(int userId, int conversationId, String conversationName) {
       String notification = Protocol.formatMessage("NEW_CONVERSATION", 
           String.valueOf(conversationId),
           conversationName);
       
       UserManager.getInstance().sendMessageToUser(userId, notification);
   }
}