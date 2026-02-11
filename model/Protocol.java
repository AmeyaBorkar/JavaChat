package model;

public class Protocol {
    // Message delimiters
    public static final String MESSAGE_DELIMITER = "|||";
    public static final String FIELD_DELIMITER = "::";
    
    // Protocol commands
    public static final String LOGIN = "LOGIN";
    public static final String REGISTER = "REGISTER";
    public static final String LOGOUT = "LOGOUT";
    public static final String SEND_MESSAGE = "SEND_MESSAGE";
    public static final String GET_CONVERSATIONS = "GET_CONVERSATIONS";
    public static final String GET_MESSAGES = "GET_MESSAGES";
    public static final String CREATE_GROUP = "CREATE_GROUP";
    public static final String JOIN_GROUP = "JOIN_GROUP";
    public static final String GET_USERS = "GET_USERS";
    public static final String SEND_DIRECT_MESSAGE = "SEND_DIRECT_MESSAGE";

    // Message status protocols
    public static final String MESSAGE_STATUS_UPDATE = "MESSAGE_STATUS_UPDATE";
    public static final String DELIVERY_RECEIPT = "DELIVERY_RECEIPT";
    public static final String READ_RECEIPT = "READ_RECEIPT";
    public static final String REQUEST_MESSAGE_STATUS = "REQUEST_MESSAGE_STATUS";

    // Status types
    public static final String STATUS_SENT = "SENT";
    public static final String STATUS_DELIVERED = "DELIVERED";
    public static final String STATUS_READ = "READ";
    
    // Response types
    public static final String SUCCESS = "SUCCESS";
    public static final String ERROR = "ERROR";
    public static final String NEW_MESSAGE = "NEW_MESSAGE";
    public static final String USER_ONLINE = "USER_ONLINE";
    public static final String USER_OFFLINE = "USER_OFFLINE";
    
    // Server configuration
    public static final String SERVER_HOST = "localhost";
    public static final int SERVER_PORT = 8080;
    
    // Utility methods for message formatting
    public static String formatMessage(String command, String... params) {
        StringBuilder sb = new StringBuilder();
        sb.append(command);
        for (String param : params) {
            sb.append(FIELD_DELIMITER).append(param);
        }
        sb.append(MESSAGE_DELIMITER);
        return sb.toString();
    }
    
    public static String[] parseMessage(String message) {
        if (message.endsWith(MESSAGE_DELIMITER)) {
            message = message.substring(0, message.length() - MESSAGE_DELIMITER.length());
        }
        return message.split(FIELD_DELIMITER);
    }
}