package server;

import model.User;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.ArrayList;

public class UserManager {
   private static UserManager instance;
   private ConcurrentHashMap<Integer, ClientHandler> onlineUsers; // userId -> ClientHandler
   private ConcurrentHashMap<Integer, User> userProfiles; // userId -> User object
   
   private UserManager() {
       onlineUsers = new ConcurrentHashMap<>();
       userProfiles = new ConcurrentHashMap<>();
   }
   
   public static UserManager getInstance() {
       if (instance == null) {
           instance = new UserManager();
       }
       return instance;
   }
   
   // Add user when they come online
   public void addOnlineUser(User user, ClientHandler clientHandler) {
       onlineUsers.put(user.getUserId(), clientHandler);
       userProfiles.put(user.getUserId(), user);
       
       // Update database
       DatabaseManager.getInstance().updateUserOnlineStatus(user.getUserId(), true);
       
       System.out.println("User " + user.getDisplayName() + " is now online");
       
       // FIXED: Delay status broadcast slightly to ensure client is fully connected
       javax.swing.Timer broadcastTimer = new javax.swing.Timer(500, e -> {
           broadcastUserStatusChange(user, true);
       });
       broadcastTimer.setRepeats(false);
       broadcastTimer.start();
   }
   
   // Remove user when they go offline
   public void removeOnlineUser(int userId) {
       ClientHandler clientHandler = onlineUsers.remove(userId);
       User user = userProfiles.get(userId);
       
       if (user != null) {
           // Update database
           DatabaseManager.getInstance().updateUserOnlineStatus(userId, false);
           
           System.out.println("User " + user.getDisplayName() + " is now offline");
           
           // Notify other users that this user went offline
           broadcastUserStatusChange(user, false);
       }
   }
   
   // Get client handler for a user
   public ClientHandler getClientHandler(int userId) {
       return onlineUsers.get(userId);
   }
   
   // Check if user is online
   public boolean isUserOnline(int userId) {
       return onlineUsers.containsKey(userId);
   }
   
   // Get all online users
   public List<User> getOnlineUsers() {
       return new ArrayList<>(userProfiles.values());
   }
   
   // Get count of online users
   public int getOnlineUserCount() {
       return onlineUsers.size();
   }
   
   // FIXED: More conservative status change broadcasting
   private void broadcastUserStatusChange(User user, boolean isOnline) {
       String statusMessage;
       if (isOnline) {
           statusMessage = "USER_ONLINE::" + user.getUserId() + "::" + user.getDisplayName() + "|||";
       } else {
           statusMessage = "USER_OFFLINE::" + user.getUserId() + "::" + user.getDisplayName() + "|||";
       }
       
       // Send to all online users except the user whose status changed
       for (Integer userId : onlineUsers.keySet()) {
           if (!userId.equals(user.getUserId())) {
               ClientHandler clientHandler = onlineUsers.get(userId);
               if (clientHandler != null) {
                   try {
                       clientHandler.sendMessage(statusMessage);
                   } catch (Exception e) {
                       System.err.println("Error sending status update to user " + userId + ": " + e.getMessage());
                       // Don't remove user here, let connection cleanup handle it
                   }
               }
           }
       }
   }
   
   // FIXED: Return delivery status to indicate success/failure
   public boolean sendMessageToUser(int userId, String message) {
       ClientHandler clientHandler = onlineUsers.get(userId);
       if (clientHandler != null) {
           try {
               clientHandler.sendMessage(message);
               return true; // Successfully delivered to online user
           } catch (Exception e) {
               System.err.println("Error sending message to user " + userId + ": " + e.getMessage());
               // Remove broken connection
               onlineUsers.remove(userId);
               return false;
           }
       }
       return false; // User is offline
   }
   
   // Broadcast message to all online users
   public void broadcastToAllUsers(String message) {
       // Create a copy of the keySet to avoid concurrent modification
       List<Integer> userIds = new ArrayList<>(onlineUsers.keySet());
       
       for (Integer userId : userIds) {
           ClientHandler clientHandler = onlineUsers.get(userId);
           if (clientHandler != null) {
               try {
                   clientHandler.sendMessage(message);
               } catch (Exception e) {
                   System.err.println("Error broadcasting to user " + userId + ": " + e.getMessage());
                   // Remove broken connection
                   onlineUsers.remove(userId);
                   userProfiles.remove(userId);
               }
           }
       }
   }
   
   // Get user profile
   public User getUserProfile(int userId) {
       return userProfiles.get(userId);
   }
   
   // Print current online users (for debugging)
   public void printOnlineUsers() {
       System.out.println("=== Online Users (" + onlineUsers.size() + ") ===");
       for (User user : userProfiles.values()) {
           System.out.println("- " + user.getDisplayName() + " (" + user.getUsername() + ")");
       }
       System.out.println("========================");
   }
}