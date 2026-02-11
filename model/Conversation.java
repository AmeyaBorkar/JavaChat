package model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class Conversation {
    private int conversationId;
    private String name;
    private ConversationType type;
    private int createdBy;
    private LocalDateTime createdAt;
    private List<User> members;
    private Message lastMessage;
    
    // Constructor
    public Conversation() {
        this.members = new ArrayList<>();
        this.createdAt = LocalDateTime.now();
    }
    
    public Conversation(int conversationId, String name, ConversationType type, int createdBy) {
        this();
        this.conversationId = conversationId;
        this.name = name;
        this.type = type;
        this.createdBy = createdBy;
    }
    
    // Getters and Setters
    public int getConversationId() { return conversationId; }
    public void setConversationId(int conversationId) { this.conversationId = conversationId; }
    
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    
    public ConversationType getType() { return type; }
    public void setType(ConversationType type) { this.type = type; }
    
    public int getCreatedBy() { return createdBy; }
    public void setCreatedBy(int createdBy) { this.createdBy = createdBy; }
    
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    
    public List<User> getMembers() { return members; }
    public void setMembers(List<User> members) { this.members = members; }
    
    public Message getLastMessage() { return lastMessage; }
    public void setLastMessage(Message lastMessage) { this.lastMessage = lastMessage; }
    
    public void addMember(User user) {
        if (!members.contains(user)) {
            members.add(user);
        }
    }
    
    public void removeMember(User user) {
        members.remove(user);
    }
    
    @Override
    public String toString() {
        if (type == ConversationType.DIRECT && members.size() >= 2) {
            // For direct chat, show the other person's name
            return members.get(0).getDisplayName() + " & " + members.get(1).getDisplayName();
        }
        return name != null ? name : "Conversation " + conversationId;
    }
    
    // Enum for conversation type
    public enum ConversationType {
        DIRECT, GROUP
    }
}