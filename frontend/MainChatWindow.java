package frontend;

import model.Protocol;
import java.time.LocalDate;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.time.Instant;
import java.time.ZoneId;
import java.awt.geom.RoundRectangle2D;

public class MainChatWindow extends JFrame {
    private NetworkManager networkManager;
    private String currentUserId;
    private String currentUserName;
    
    // Modern Color Palette
    private static final Color PRIMARY_GREEN = new Color(37, 211, 102);
    private static final Color DARK_GREEN = new Color(0, 150, 80);
    private static final Color SENT_BUBBLE_COLOR = new Color(220, 248, 198);
    private static final Color RECEIVED_BUBBLE_COLOR = Color.WHITE;
    private static final Color CHAT_BACKGROUND = new Color(230, 221, 212);
    private static final Color SIDEBAR_COLOR = new Color(245, 245, 245);
    private static final Color HOVER_COLOR = new Color(235, 235, 235);
    private static final Color HEADER_GRADIENT_START = new Color(0, 168, 132);
    private static final Color HEADER_GRADIENT_END = new Color(37, 211, 102);
    private static final Color TEXT_PRIMARY = new Color(51, 51, 51);
    private static final Color TEXT_SECONDARY = new Color(102, 102, 102);
    private static final Color ONLINE_DOT = new Color(76, 217, 100);
    
    // UI Components
    private DefaultListModel<String> conversationListModel;
    private JList<String> conversationList;
    private JPanel chatMessagesPanel;
    private JScrollPane chatScrollPane;
    private JTextField messageField;
    private JButton sendButton;
    private JLabel statusLabel;
    private DefaultListModel<String> userListModel;
    private JList<String> userList;
    private JLabel chatTitleLabel;
    private JLabel chatSubtitleLabel;
    
    // Data
    private Map<String, Integer> conversationMap;
    private Map<String, Integer> unreadCountMap;
    private Map<Integer, String> userMap;
    private int currentConversationId = -1;
    
    // State management
    private boolean isUpdatingList = false;
    private Timer statusResetTimer;
    
    public MainChatWindow(NetworkManager networkManager, String userId, String userName) {
        this.networkManager = networkManager;
        this.currentUserId = userId;
        this.currentUserName = userName;
        this.conversationMap = new HashMap<>();
        this.unreadCountMap = new HashMap<>();
        this.userMap = new HashMap<>();
        
        initializeComponents();
        setupLayout();
        setupEventHandlers();
        loadInitialData();
    }
    
    private void initializeComponents() {
        setTitle("WhatsApp Clone - " + currentUserName);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setSize(1100, 700);
        setLocationRelativeTo(null);
        setMinimumSize(new Dimension(900, 600));
        
        // Conversation list with custom renderer
        conversationListModel = new DefaultListModel<>();
        conversationList = new JList<>(conversationListModel);
        conversationList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        conversationList.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        conversationList.setCellRenderer(new ModernConversationRenderer());
        conversationList.setBackground(SIDEBAR_COLOR);
        conversationList.setFixedCellHeight(72);
        
        // User list
        userListModel = new DefaultListModel<>();
        userList = new JList<>(userListModel);
        userList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        userList.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        userList.setCellRenderer(new ModernUserRenderer());
        userList.setBackground(SIDEBAR_COLOR);
        userList.setFixedCellHeight(60);
        
        // Chat messages panel (will contain message bubbles)
        chatMessagesPanel = new JPanel();
        chatMessagesPanel.setLayout(new BoxLayout(chatMessagesPanel, BoxLayout.Y_AXIS));
        chatMessagesPanel.setBackground(CHAT_BACKGROUND);
        chatMessagesPanel.setBorder(new EmptyBorder(15, 15, 15, 15));
        
        // Message input field with modern styling
        messageField = new JTextField();
        messageField.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        messageField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(220, 220, 220), 1),
            BorderFactory.createEmptyBorder(10, 15, 10, 15)));
        messageField.setBackground(Color.WHITE);
        
        // Modern send button with icon
        sendButton = new JButton("➤");
        sendButton.setFont(new Font("Segoe UI", Font.BOLD, 18));
        sendButton.setBackground(PRIMARY_GREEN);
        sendButton.setForeground(Color.WHITE);
        sendButton.setEnabled(false);
        sendButton.setPreferredSize(new Dimension(50, 50));
        sendButton.setFocusPainted(false);
        sendButton.setBorderPainted(false);
        sendButton.setOpaque(true);
        sendButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        
        // Add hover effect
        sendButton.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseEntered(java.awt.event.MouseEvent evt) {
                if (sendButton.isEnabled()) {
                    sendButton.setBackground(DARK_GREEN);
                }
            }
            public void mouseExited(java.awt.event.MouseEvent evt) {
                sendButton.setBackground(PRIMARY_GREEN);
            }
        });
        
        // Chat title and subtitle
        chatTitleLabel = new JLabel("Select a conversation");
        chatTitleLabel.setForeground(Color.WHITE);
        chatTitleLabel.setFont(new Font("Segoe UI", Font.BOLD, 17));
        
        chatSubtitleLabel = new JLabel("Tap on a chat to start messaging");
        chatSubtitleLabel.setForeground(new Color(255, 255, 255, 180));
        chatSubtitleLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        
        // Status label
        statusLabel = new JLabel("Connected");
        statusLabel.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        statusLabel.setForeground(TEXT_SECONDARY);
    }
    
    private void setupLayout() {
        setLayout(new BorderLayout());
        
        // ===== LEFT SIDEBAR =====
        JPanel leftPanel = new JPanel(new BorderLayout());
        leftPanel.setPreferredSize(new Dimension(340, 0));
        leftPanel.setBackground(SIDEBAR_COLOR);
        
        // Sidebar header with gradient
        JPanel sidebarHeader = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2d = (Graphics2D) g;
                g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                GradientPaint gp = new GradientPaint(0, 0, HEADER_GRADIENT_START, 0, getHeight(), HEADER_GRADIENT_END);
                g2d.setPaint(gp);
                g2d.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        sidebarHeader.setPreferredSize(new Dimension(0, 70));
        sidebarHeader.setBorder(new EmptyBorder(15, 20, 15, 20));
        
        // Profile section in sidebar
        JPanel profileSection = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        profileSection.setOpaque(false);
        
        JLabel profileIcon = new JLabel(createCircularIcon(currentUserName, 42));
        profileSection.add(profileIcon);
        
        JPanel profileText = new JPanel(new GridLayout(2, 1, 0, 2));
        profileText.setOpaque(false);
        JLabel nameLabel = new JLabel(currentUserName);
        nameLabel.setFont(new Font("Segoe UI", Font.BOLD, 15));
        nameLabel.setForeground(Color.WHITE);
        JLabel statusBadge = new JLabel("● Online");
        statusBadge.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        statusBadge.setForeground(new Color(255, 255, 255, 200));
        profileText.add(nameLabel);
        profileText.add(statusBadge);
        profileSection.add(profileText);
        
        sidebarHeader.add(profileSection, BorderLayout.WEST);
        
        // Tabbed pane with modern styling
        JTabbedPane tabbedPane = new JTabbedPane();
        tabbedPane.setFont(new Font("Segoe UI", Font.BOLD, 12));
        tabbedPane.setBackground(SIDEBAR_COLOR);
        tabbedPane.setForeground(TEXT_PRIMARY);
        
        // Conversations tab
        JPanel conversationPanel = new JPanel(new BorderLayout());
        conversationPanel.setBackground(SIDEBAR_COLOR);
        
        JScrollPane conversationScrollPane = new JScrollPane(conversationList);
        conversationScrollPane.setBorder(null);
        conversationScrollPane.getVerticalScrollBar().setUnitIncrement(16);
        conversationPanel.add(conversationScrollPane, BorderLayout.CENTER);
        
        // Modern "New Chat" button
        JButton newChatButton = createModernButton("+ New Chat", PRIMARY_GREEN);
        newChatButton.setPreferredSize(new Dimension(0, 50));
        newChatButton.addActionListener(e -> showNewChatDialog());
        conversationPanel.add(newChatButton, BorderLayout.SOUTH);
        
        // Users tab
        JPanel userPanel = new JPanel(new BorderLayout());
        userPanel.setBackground(SIDEBAR_COLOR);
        
        JPanel userHeaderPanel = new JPanel(new BorderLayout());
        userHeaderPanel.setBackground(SIDEBAR_COLOR);
        userHeaderPanel.setBorder(new EmptyBorder(15, 15, 10, 15));
        JLabel userHeader = new JLabel("All Users");
        userHeader.setFont(new Font("Segoe UI", Font.BOLD, 14));
        userHeader.setForeground(TEXT_PRIMARY);
        JLabel userSubtitle = new JLabel("Double-click to start chatting");
        userSubtitle.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        userSubtitle.setForeground(TEXT_SECONDARY);
        JPanel userHeaderText = new JPanel(new GridLayout(2, 1, 0, 3));
        userHeaderText.setOpaque(false);
        userHeaderText.add(userHeader);
        userHeaderText.add(userSubtitle);
        userHeaderPanel.add(userHeaderText, BorderLayout.WEST);
        userPanel.add(userHeaderPanel, BorderLayout.NORTH);
        
        JScrollPane userScrollPane = new JScrollPane(userList);
        userScrollPane.setBorder(null);
        userScrollPane.getVerticalScrollBar().setUnitIncrement(16);
        userPanel.add(userScrollPane, BorderLayout.CENTER);
        
        tabbedPane.addTab("  Chats  ", conversationPanel);
        tabbedPane.addTab("  Users  ", userPanel);
        
        leftPanel.add(sidebarHeader, BorderLayout.NORTH);
        leftPanel.add(tabbedPane, BorderLayout.CENTER);
        
        // ===== RIGHT PANEL (CHAT AREA) =====
        JPanel rightPanel = new JPanel(new BorderLayout());
        rightPanel.setBackground(Color.WHITE);
        
        // Chat header with gradient
        JPanel chatHeader = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2d = (Graphics2D) g;
                g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                GradientPaint gp = new GradientPaint(0, 0, HEADER_GRADIENT_START, 0, getHeight(), HEADER_GRADIENT_END);
                g2d.setPaint(gp);
                g2d.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        chatHeader.setPreferredSize(new Dimension(0, 70));
        chatHeader.setBorder(new EmptyBorder(15, 25, 15, 25));
        
        // Chat title area
        JPanel chatTitlePanel = new JPanel(new GridLayout(2, 1, 0, 3));
        chatTitlePanel.setOpaque(false);
        chatTitlePanel.add(chatTitleLabel);
        chatTitlePanel.add(chatSubtitleLabel);
        chatHeader.add(chatTitlePanel, BorderLayout.WEST);
        
        // Header buttons
        JPanel headerButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        headerButtons.setOpaque(false);
        
        JButton refreshButton = createIconButton("🔄");
        refreshButton.setToolTipText("Refresh messages");
        refreshButton.addActionListener(e -> {
            if (currentConversationId != -1) {
                networkManager.sendMessage(Protocol.formatMessage(Protocol.GET_MESSAGES, String.valueOf(currentConversationId)));
            }
            networkManager.sendMessage(Protocol.formatMessage(Protocol.GET_CONVERSATIONS));
            setStatusText("Refreshing...");
        });
        headerButtons.add(refreshButton);
        
        chatHeader.add(headerButtons, BorderLayout.EAST);
        rightPanel.add(chatHeader, BorderLayout.NORTH);
        
        // Chat messages area with custom scrollpane
        chatScrollPane = new JScrollPane(chatMessagesPanel);
        chatScrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        chatScrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        chatScrollPane.setBorder(null);
        chatScrollPane.getVerticalScrollBar().setUnitIncrement(16);
        rightPanel.add(chatScrollPane, BorderLayout.CENTER);
        
        // Message input panel with modern styling
        JPanel messagePanel = new JPanel(new BorderLayout());
        messagePanel.setBorder(new EmptyBorder(15, 20, 20, 20));
        messagePanel.setBackground(Color.WHITE);
        
        JPanel inputWrapper = new JPanel(new BorderLayout(10, 0));
        inputWrapper.setBackground(Color.WHITE);
        inputWrapper.add(messageField, BorderLayout.CENTER);
        inputWrapper.add(sendButton, BorderLayout.EAST);
        
        messagePanel.add(inputWrapper, BorderLayout.CENTER);
        rightPanel.add(messagePanel, BorderLayout.SOUTH);
        
        // Add panels to main frame
        add(leftPanel, BorderLayout.WEST);
        add(rightPanel, BorderLayout.CENTER);
        
        // Status bar with modern styling
        JPanel statusPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        statusPanel.setBackground(new Color(250, 250, 250));
        statusPanel.setBorder(new EmptyBorder(8, 15, 8, 15));
        statusPanel.add(statusLabel);
        add(statusPanel, BorderLayout.SOUTH);
    }
    
    private JButton createModernButton(String text, Color bgColor) {
        JButton button = new JButton(text);
        button.setFont(new Font("Segoe UI", Font.BOLD, 13));
        button.setBackground(bgColor);
        button.setForeground(Color.WHITE);
        button.setFocusPainted(false);
        button.setBorderPainted(false);
        button.setOpaque(true);
        button.setCursor(new Cursor(Cursor.HAND_CURSOR));
        
        Color darkerColor = bgColor.darker();
        button.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseEntered(java.awt.event.MouseEvent evt) {
                button.setBackground(darkerColor);
            }
            public void mouseExited(java.awt.event.MouseEvent evt) {
                button.setBackground(bgColor);
            }
        });
        
        return button;
    }
    
    private JButton createIconButton(String icon) {
        JButton button = new JButton(icon);
        button.setFont(new Font("Segoe UI", Font.PLAIN, 16));
        button.setBackground(new Color(255, 255, 255, 50));
        button.setForeground(Color.WHITE);
        button.setPreferredSize(new Dimension(38, 38));
        button.setFocusPainted(false);
        button.setBorderPainted(false);
        button.setOpaque(true);
        button.setCursor(new Cursor(Cursor.HAND_CURSOR));
        
        button.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseEntered(java.awt.event.MouseEvent evt) {
                button.setBackground(new Color(255, 255, 255, 80));
            }
            public void mouseExited(java.awt.event.MouseEvent evt) {
                button.setBackground(new Color(255, 255, 255, 50));
            }
        });
        
        return button;
    }
    
    private Icon createCircularIcon(String text, int size) {
        return new Icon() {
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                
                // Draw circle
                g2.setColor(new Color(100, 180, 255));
                g2.fillOval(x, y, size, size);
                
                // Draw initial
                g2.setColor(Color.WHITE);
                g2.setFont(new Font("Segoe UI", Font.BOLD, size / 2));
                String initial = text.isEmpty() ? "?" : text.substring(0, 1).toUpperCase();
                FontMetrics fm = g2.getFontMetrics();
                int textX = x + (size - fm.stringWidth(initial)) / 2;
                int textY = y + ((size - fm.getHeight()) / 2) + fm.getAscent();
                g2.drawString(initial, textX, textY);
                
                g2.dispose();
            }
            
            public int getIconWidth() { return size; }
            public int getIconHeight() { return size; }
        };
    }
    
    private void setupEventHandlers() {
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                logout();
            }
        });
        
        conversationList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !isUpdatingList) {
                String selectedConversation = conversationList.getSelectedValue();
                if (selectedConversation != null) {
                    openConversation(selectedConversation);
                }
            }
        });
        
        userList.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) {
                    startChatWithSelectedUser();
                }
            }
        });
        
        sendButton.addActionListener(e -> sendMessage());
        messageField.addActionListener(e -> sendMessage());
        
        messageField.addCaretListener(e -> {
            sendButton.setEnabled(!messageField.getText().trim().isEmpty() && currentConversationId != -1);
        });
    }
    
    private void loadInitialData() {
        networkManager.sendMessage(Protocol.formatMessage(Protocol.GET_CONVERSATIONS));
        networkManager.sendMessage(Protocol.formatMessage(Protocol.GET_USERS));
    }
    
    private void openConversation(String conversationName) {
        String cleanConversationName = conversationName.replaceAll(" \\(\\d+\\)$", "");
        Integer conversationId = conversationMap.get(cleanConversationName);
        
        if (conversationId != null) {
            currentConversationId = conversationId;
            
            chatTitleLabel.setText(cleanConversationName);
            chatSubtitleLabel.setText("Online");
            
            chatMessagesPanel.removeAll();
            chatMessagesPanel.revalidate();
            chatMessagesPanel.repaint();
            
            networkManager.sendMessage("MARK_READ::" + conversationId + "|||");
            networkManager.sendMessage(Protocol.formatMessage(Protocol.GET_MESSAGES, String.valueOf(conversationId)));
            
            messageField.setEnabled(true);
            sendButton.setEnabled(!messageField.getText().trim().isEmpty());
            
            unreadCountMap.put(cleanConversationName, 0);
            refreshConversationDisplay();
        }
    }
    
    private void sendMessage() {
        String message = messageField.getText().trim();
        if (!message.isEmpty() && currentConversationId != -1) {
            networkManager.sendMessage(Protocol.formatMessage(Protocol.SEND_MESSAGE, 
                String.valueOf(currentConversationId), message));
            
            messageField.setText("");
            sendButton.setEnabled(false);
            
            LocalDateTime now = LocalDateTime.now();
            String timestamp = formatMessageTimestamp(now);
            addMessageBubble(message, timestamp, "⏳", true);
        }
    }
    
    private void showNewChatDialog() {
        java.util.List<String> availableUsers = new java.util.ArrayList<>();
        for (int i = 0; i < userListModel.size(); i++) {
            String user = userListModel.get(i);
            if (!user.contains("(You)")) {
                String displayName = user.split(" \\(")[0];
                availableUsers.add(displayName);
            }
        }
        
        if (availableUsers.isEmpty()) {
            JOptionPane.showMessageDialog(this, "No other users available to chat with.", 
                "New Chat", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        
        String[] userArray = availableUsers.toArray(new String[0]);
        String selectedUser = (String) JOptionPane.showInputDialog(
            this, "Select user to chat with:", "New Chat",
            JOptionPane.QUESTION_MESSAGE, null, userArray, userArray[0]);
        
        if (selectedUser != null) {
            requestChatWithUser(selectedUser);
        }
    }
    
    private void startChatWithSelectedUser() {
        String selectedUser = userList.getSelectedValue();
        if (selectedUser != null && !selectedUser.contains("(You)")) {
            String displayName = selectedUser.split(" \\(")[0];
            requestChatWithUser(displayName);
        }
    }
    
    private void requestChatWithUser(String targetDisplayName) {
        String message = "CREATE_CHAT::" + targetDisplayName + "|||";
        networkManager.sendMessage(message);
        setStatusText("Creating chat with " + targetDisplayName + "...");
        
        Timer refreshTimer = new Timer(2000, e -> {
            setStatusText("Chat created! Click refresh button to see new conversation.");
        });
        refreshTimer.setRepeats(false);
        refreshTimer.start();
    }
    
    private void logout() {
        int option = JOptionPane.showConfirmDialog(this, 
            "Are you sure you want to logout?", "Logout", JOptionPane.YES_NO_OPTION);
        
        if (option == JOptionPane.YES_OPTION) {
            networkManager.sendMessage(Protocol.formatMessage(Protocol.LOGOUT));
            networkManager.disconnect();
            this.dispose();
            
            NetworkManager newNetworkManager = new NetworkManager();
            LoginWindow loginWindow = new LoginWindow(newNetworkManager);
            loginWindow.setVisible(true);
        }
    }
    
    // ===== MESSAGE BUBBLE METHODS =====
    
    private void addMessageBubble(String content, String timestamp, String status, boolean isSent) {
        MessageBubblePanel bubble = new MessageBubblePanel(content, timestamp, status, isSent);
        
        JPanel bubbleWrapper = new JPanel(new FlowLayout(isSent ? FlowLayout.RIGHT : FlowLayout.LEFT, 10, 5));
        bubbleWrapper.setOpaque(false);
        bubbleWrapper.add(bubble);
        
        chatMessagesPanel.add(bubbleWrapper);
        chatMessagesPanel.revalidate();
        
        SwingUtilities.invokeLater(() -> {
            JScrollBar vertical = chatScrollPane.getVerticalScrollBar();
            vertical.setValue(vertical.getMaximum());
        });
    }
    
    private void addMessageBubbleWithSender(String senderName, String content, String timestamp, boolean isSent) {
        JPanel messageGroup = new JPanel();
        messageGroup.setLayout(new BoxLayout(messageGroup, BoxLayout.Y_AXIS));
        messageGroup.setOpaque(false);
        
        if (!isSent) {
            JLabel senderLabel = new JLabel(senderName);
            senderLabel.setFont(new Font("Segoe UI", Font.BOLD, 11));
            senderLabel.setForeground(PRIMARY_GREEN);
            JPanel senderWrapper = new JPanel(new FlowLayout(FlowLayout.LEFT, 15, 2));
            senderWrapper.setOpaque(false);
            senderWrapper.add(senderLabel);
            messageGroup.add(senderWrapper);
        }
        
        MessageBubblePanel bubble = new MessageBubblePanel(content, timestamp, "", isSent);
        JPanel bubbleWrapper = new JPanel(new FlowLayout(isSent ? FlowLayout.RIGHT : FlowLayout.LEFT, 10, 0));
        bubbleWrapper.setOpaque(false);
        bubbleWrapper.add(bubble);
        
        messageGroup.add(bubbleWrapper);
        chatMessagesPanel.add(messageGroup);
        chatMessagesPanel.revalidate();
        
        SwingUtilities.invokeLater(() -> {
            JScrollBar vertical = chatScrollPane.getVerticalScrollBar();
            vertical.setValue(vertical.getMaximum());
        });
    }
    
    // Custom Message Bubble Component
    class MessageBubblePanel extends JPanel {
        private String content;
        private String timestamp;
        private String status;
        private boolean isSent;
        private static final int MAX_WIDTH = 400;
        
        public MessageBubblePanel(String content, String timestamp, String status, boolean isSent) {
            this.content = content;
            this.timestamp = timestamp;
            this.status = status;
            this.isSent = isSent;
            
            setOpaque(false);
            setLayout(new BorderLayout());
            setBorder(new EmptyBorder(8, 12, 8, 12));
            
            JTextArea textArea = new JTextArea(content);
            textArea.setWrapStyleWord(true);
            textArea.setLineWrap(true);
            textArea.setEditable(false);
            textArea.setFocusable(false);
            textArea.setFont(new Font("Segoe UI", Font.PLAIN, 13));
            textArea.setForeground(TEXT_PRIMARY);
            textArea.setOpaque(false);
            textArea.setBorder(null);
            
            FontMetrics fm = textArea.getFontMetrics(textArea.getFont());
            int textWidth = Math.min(fm.stringWidth(content) + 20, MAX_WIDTH);
            textArea.setSize(new Dimension(textWidth, Short.MAX_VALUE));
            int preferredHeight = textArea.getPreferredSize().height;
            textArea.setPreferredSize(new Dimension(textWidth, preferredHeight));
            
            add(textArea, BorderLayout.CENTER);
            
            JPanel metaPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
            metaPanel.setOpaque(false);
            
            JLabel timeLabel = new JLabel(timestamp);
            timeLabel.setFont(new Font("Segoe UI", Font.PLAIN, 10));
            timeLabel.setForeground(new Color(102, 102, 102, 180));
            metaPanel.add(timeLabel);
            
            if (isSent && !status.isEmpty()) {
                JLabel statusLabel = new JLabel(status);
                statusLabel.setFont(new Font("Segoe UI", Font.PLAIN, 10));
                statusLabel.setForeground(new Color(76, 150, 255));
                metaPanel.add(statusLabel);
            }
            
            add(metaPanel, BorderLayout.SOUTH);
            
            int finalWidth = Math.max(textWidth, 100);
            setPreferredSize(new Dimension(finalWidth, preferredHeight + 35));
            setMaximumSize(new Dimension(MAX_WIDTH + 30, preferredHeight + 50));
        }
        
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            
            Color bubbleColor = isSent ? SENT_BUBBLE_COLOR : RECEIVED_BUBBLE_COLOR;
            g2.setColor(bubbleColor);
            
            int arc = 15;
            RoundRectangle2D.Float bubble = new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
            g2.fill(bubble);
            
            g2.setColor(new Color(0, 0, 0, 20));
            g2.setStroke(new BasicStroke(1));
            g2.draw(bubble);
            
            g2.dispose();
        }
    }
    
    // ===== NETWORK MESSAGE HANDLERS =====
    
    public void updateConversationList(String[] parts) {
        SwingUtilities.invokeLater(() -> {
            isUpdatingList = true;
            String currentSelection = conversationList.getSelectedValue();
            String currentCleanSelection = null;
            if (currentSelection != null) {
                currentCleanSelection = currentSelection.replaceAll(" \\(\\d+\\)$", "");
            }
            
            conversationListModel.clear();
            conversationMap.clear();
            
            int selectionIndex = -1;
            for (int i = 1; i < parts.length; i++) {
                String[] convData = parts[i].split(",");
                if (convData.length >= 3) {
                    int convId = Integer.parseInt(convData[0]);
                    String name = convData[2];
                    conversationListModel.addElement(name);
                    conversationMap.put(name, convId);
                    
                    if (!unreadCountMap.containsKey(name)) {
                        unreadCountMap.put(name, 0);
                    }
                    
                    if (currentCleanSelection != null && name.equals(currentCleanSelection)) {
                        selectionIndex = conversationListModel.size() - 1;
                    }
                }
            }
            
            if (conversationListModel.isEmpty()) {
                setStatusText("No conversations yet. Start a new chat!");
            } else if (statusLabel.getText().equals("No conversations yet. Start a new chat!")) {
                setStatusText("Connected");
            }
            
            refreshConversationDisplay();
            if (selectionIndex >= 0) {
                conversationList.setSelectedIndex(selectionIndex);
            }
            
            isUpdatingList = false;
        });
    }
    
    public void updateConversationListWithInfo(String[] parts) {
        SwingUtilities.invokeLater(() -> {
            isUpdatingList = true;
            String currentSelection = conversationList.getSelectedValue();
            String currentCleanSelection = null;
            if (currentSelection != null) {
                currentCleanSelection = currentSelection.replaceAll(" \\(\\d+\\)$", "");
            }
            
            conversationListModel.clear();
            conversationMap.clear();
            unreadCountMap.clear();
            
            int selectionIndex = -1;
            for (int i = 1; i < parts.length; i++) {
                String[] convData = parts[i].split(",");
                if (convData.length >= 4) {
                    int convId = Integer.parseInt(convData[0]);
                    String name = convData[2];
                    int unreadCount = Integer.parseInt(convData[3]);
                    
                    conversationMap.put(name, convId);
                    unreadCountMap.put(name, unreadCount);
                    conversationListModel.addElement(name);
                    
                    if (currentCleanSelection != null && name.equals(currentCleanSelection)) {
                        selectionIndex = conversationListModel.size() - 1;
                    }
                }
            }
            
            if (selectionIndex >= 0) {
                conversationList.setSelectedIndex(selectionIndex);
            }
            
            if (conversationListModel.isEmpty()) {
                setStatusText("No conversations yet. Start a new chat!");
            } else if (statusLabel.getText().contains("Refreshing")) {
                setStatusText("Connected");
            }
            
            isUpdatingList = false;
            conversationList.repaint();
        });
    }
    
    private void refreshConversationDisplay() {
        if (isUpdatingList) return;
        conversationList.repaint();
    }
    
    public void updateMessageListWithStatus(String[] parts) {
        SwingUtilities.invokeLater(() -> {
            chatMessagesPanel.removeAll();
            
            for (int i = 1; i < parts.length; i++) {
                String[] msgData = parts[i].split(",", 6);
                if (msgData.length >= 6) {
                    String senderName = msgData[1];
                    String content = msgData[2];
                    String timestamp = msgData[3];
                    String status = msgData[4];
                    String userRole = msgData[5];
                    
                    try {
                        LocalDateTime dateTime = parseServerTime(timestamp);
                        String formattedTime = formatMessageTimestamp(dateTime);
                        
                        if ("SENDER".equals(userRole)) {
                            addMessageBubble(content, formattedTime, getStatusIcon(status), true);
                        } else {
                            addMessageBubbleWithSender(senderName, content, formattedTime, false);
                        }
                    } catch (Exception e) {
                        if ("SENDER".equals(userRole)) {
                            addMessageBubble(content, "now", "⏳", true);
                        } else {
                            addMessageBubbleWithSender(senderName, content, "now", false);
                        }
                    }
                }
            }
            
            chatMessagesPanel.revalidate();
            chatMessagesPanel.repaint();
            
            if (statusLabel.getText().contains("Refreshing")) {
                setStatusText("Connected");
            }
        });
    }
    
    private String getStatusIcon(String status) {
        switch (status.toUpperCase()) {
            case "SENT": return "✓";
            case "DELIVERED": return "✓✓";
            case "READ": return "✓✓";
            default: return "⏳";
        }
    }
    
    private String formatMessageTimestamp(LocalDateTime messageDateTime) {
        if (messageDateTime == null) {
            return LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
        }
        
        LocalDateTime now = LocalDateTime.now();
        LocalDate messageDate = messageDateTime.toLocalDate();
        LocalDate today = now.toLocalDate();
        
        long hoursDiff = Math.abs(java.time.Duration.between(messageDateTime, now).toHours());
        
        if (messageDate.equals(today) || hoursDiff <= 24) {
            return messageDateTime.format(DateTimeFormatter.ofPattern("HH:mm"));
        }
        
        if (messageDate.equals(today.minusDays(1))) {
            return "Yesterday " + messageDateTime.format(DateTimeFormatter.ofPattern("HH:mm"));
        }
        
        if (hoursDiff <= 168) {
            return messageDateTime.format(DateTimeFormatter.ofPattern("EEE HH:mm"));
        }
        
        if (messageDate.getYear() == today.getYear()) {
            return messageDateTime.format(DateTimeFormatter.ofPattern("MMM dd HH:mm"));
        }
        
        return messageDateTime.format(DateTimeFormatter.ofPattern("MMM dd, yyyy HH:mm"));
    }
    
    private LocalDateTime parseServerTime(String ts) {
        try {
            if (ts.endsWith("Z")) {
                Instant instant = Instant.parse(ts);
                return instant.atZone(ZoneId.systemDefault()).toLocalDateTime();
            }
            
            if (ts.contains("T")) {
                return LocalDateTime.parse(ts);
            }
            
            if (ts.matches("\\d{4}-\\d{2}-\\d{2}")) {
                return LocalDate.parse(ts).atStartOfDay();
            }
            
            return LocalDateTime.parse(ts);
        } catch (Exception e) {
            System.err.println("Failed to parse timestamp '" + ts + "': " + e.getMessage());
            return LocalDateTime.now();
        }
    }
    
    public void updateMessageList(String[] parts) {
        SwingUtilities.invokeLater(() -> {
            chatMessagesPanel.removeAll();
            
            for (int i = 1; i < parts.length; i++) {
                String[] msgData = parts[i].split(",", 4);
                if (msgData.length >= 4) {
                    String senderName = msgData[1];
                    String content = msgData[2];
                    String timestamp = msgData[3];
                    
                    try {
                        LocalDateTime dateTime = parseServerTime(timestamp);
                        String formattedTime = formatMessageTimestamp(dateTime);
                        boolean isSent = senderName.equals(currentUserName);
                        
                        if (isSent) {
                            addMessageBubble(content, formattedTime, "", true);
                        } else {
                            addMessageBubbleWithSender(senderName, content, formattedTime, false);
                        }
                    } catch (Exception e) {
                        boolean isSent = senderName.equals(currentUserName);
                        if (isSent) {
                            addMessageBubble(content, "now", "", true);
                        } else {
                            addMessageBubbleWithSender(senderName, content, "now", false);
                        }
                    }
                }
            }
            
            chatMessagesPanel.revalidate();
            chatMessagesPanel.repaint();
        });
    }
    
    public void updateUserList(String[] parts) {
        SwingUtilities.invokeLater(() -> {
            userListModel.clear();
            userMap.clear();
            
            for (int i = 1; i < parts.length; i++) {
                String[] userData = parts[i].split(",");
                if (userData.length >= 3) {
                    int userId = Integer.parseInt(userData[0]);
                    String displayName = userData[1];
                    String status = userData[2];
                    
                    String displayText = displayName + " (" + status + ")";
                    userListModel.addElement(displayText);
                    userMap.put(userId, displayName);
                }
            }
            
            userListModel.add(0, currentUserName + " (You)");
        });
    }
    
    public void displayNewMessage(int conversationId, int messageId, String senderName, 
                                  String content, String timestamp) {
        SwingUtilities.invokeLater(() -> {
            if (conversationId == currentConversationId) {
                try {
                    LocalDateTime dateTime = parseServerTime(timestamp);
                    String formattedTime = formatMessageTimestamp(dateTime);
                    addMessageBubbleWithSender(senderName, content, formattedTime, false);
                } catch (Exception e) {
                    addMessageBubbleWithSender(senderName, content, "now", false);
                }
            } else {
                updateUnreadCountForNewMessage(conversationId, senderName, content);
            }
            
            if (!this.isActive()) {
                showNotification("New message from " + senderName);
            }
        });
    }
    
    private void updateUnreadCountForNewMessage(int conversationId, String senderName, String content) {
        for (Map.Entry<String, Integer> entry : conversationMap.entrySet()) {
            if (entry.getValue() == conversationId) {
                String conversationName = entry.getKey();
                Integer currentUnread = unreadCountMap.get(conversationName);
                if (currentUnread == null) currentUnread = 0;
                
                unreadCountMap.put(conversationName, currentUnread + 1);
                conversationList.repaint();
                
                String preview = content.length() > 30 ? content.substring(0, 30) + "..." : content;
                showNotification("New message from " + senderName + ": " + preview);
                break;
            }
        }
    }
    
    public void displaySystemMessage(int conversationId, String systemMessage, String timestamp) {
        SwingUtilities.invokeLater(() -> {
            if (conversationId == currentConversationId) {
                JLabel sysLabel = new JLabel("[System] " + systemMessage);
                sysLabel.setFont(new Font("Segoe UI", Font.ITALIC, 11));
                sysLabel.setForeground(TEXT_SECONDARY);
                JPanel sysPanel = new JPanel(new FlowLayout(FlowLayout.CENTER));
                sysPanel.setOpaque(false);
                sysPanel.add(sysLabel);
                chatMessagesPanel.add(sysPanel);
                chatMessagesPanel.revalidate();
            }
        });
    }
    
    public void updateUserStatus(int userId, String userName, boolean isOnline) {
        SwingUtilities.invokeLater(() -> {
            for (int i = 0; i < userListModel.size(); i++) {
                String item = userListModel.get(i);
                if (item.startsWith(userName + " (")) {
                    String newStatus = isOnline ? "ONLINE" : "OFFLINE";
                    userListModel.set(i, userName + " (" + newStatus + ")");
                    break;
                }
            }
            
            String statusText = isOnline ? "came online" : "went offline";
            showNotification(userName + " " + statusText);
        });
    }
    
    public void updateMessageDeliveryStatus(int conversationId, String userName) {
        updateMessageDeliveryStatusQuiet(conversationId, userName);
    }
    
    public void updateMessageReadStatus(int conversationId, String userName) {
        updateMessageReadStatusQuiet(conversationId, userName);
    }
    
    public void updateMessageDeliveryStatusQuiet(int conversationId, String userName) {
        SwingUtilities.invokeLater(() -> {
            if (!this.isActive()) {
                showNotification(userName + " received your message");
            }
        });
    }
    
    public void updateMessageReadStatusQuiet(int conversationId, String userName) {
        SwingUtilities.invokeLater(() -> {
            if (!this.isActive()) {
                showNotification(userName + " read your message");
            }
        });
    }
    
    public void updateSpecificMessageStatus(int messageId, String status) {
        // Intentionally quiet to avoid refresh loops
    }
    
    public void showError(String message) {
        SwingUtilities.invokeLater(() -> {
            JOptionPane.showMessageDialog(this, message, "Error", JOptionPane.ERROR_MESSAGE);
            setStatusText("Error: " + message);
        });
    }
    
    public void showSuccess(String message) {
        SwingUtilities.invokeLater(() -> {
            setStatusText(message);
            Timer timer = new Timer(3000, e -> setStatusText("Connected"));
            timer.setRepeats(false);
            timer.start();
        });
    }
    
    private void showNotification(String message) {
        SwingUtilities.invokeLater(() -> {
            if (!message.equals("Connected") && !message.equals("No conversations yet. Start a new chat!")) {
                setStatusText(message);
                
                if (statusResetTimer != null && statusResetTimer.isRunning()) {
                    statusResetTimer.stop();
                }
                
                statusResetTimer = new Timer(3000, e -> {
                    if (conversationListModel.isEmpty()) {
                        setStatusText("No conversations yet. Start a new chat!");
                    } else {
                        setStatusText("Connected");
                    }
                });
                statusResetTimer.setRepeats(false);
                statusResetTimer.start();
            }
        });
    }
    
    private void setStatusText(String text) {
        SwingUtilities.invokeLater(() -> {
            statusLabel.setText(text);
        });
    }
    
    // ===== CUSTOM RENDERERS =====
    
    class ModernConversationRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                boolean isSelected, boolean cellHasFocus) {
            
            JPanel panel = new JPanel(new BorderLayout(12, 0));
            panel.setBorder(new EmptyBorder(10, 15, 10, 15));
            
            String conversationName = value.toString();
            Integer unreadCount = unreadCountMap.get(conversationName);
            
            if (isSelected) {
                panel.setBackground(new Color(220, 240, 255));
            } else {
                panel.setBackground(SIDEBAR_COLOR);
            }
            
            // Avatar
            JLabel avatar = new JLabel(createCircularIcon(conversationName, 48));
            panel.add(avatar, BorderLayout.WEST);
            
            // Text content
            JPanel textPanel = new JPanel(new GridLayout(2, 1, 0, 4));
            textPanel.setOpaque(false);
            
            JLabel nameLabel = new JLabel(conversationName);
            if (unreadCount != null && unreadCount > 0) {
                nameLabel.setFont(new Font("Segoe UI", Font.BOLD, 14));
                nameLabel.setForeground(TEXT_PRIMARY);
            } else {
                nameLabel.setFont(new Font("Segoe UI", Font.PLAIN, 14));
                nameLabel.setForeground(TEXT_PRIMARY);
            }
            
            JLabel previewLabel = new JLabel("Tap to open");
            previewLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            previewLabel.setForeground(TEXT_SECONDARY);
            
            textPanel.add(nameLabel);
            textPanel.add(previewLabel);
            panel.add(textPanel, BorderLayout.CENTER);
            
            // Unread badge
            if (unreadCount != null && unreadCount > 0) {
                JLabel badge = new JLabel(String.valueOf(unreadCount));
                badge.setFont(new Font("Segoe UI", Font.BOLD, 11));
                badge.setForeground(Color.WHITE);
                badge.setBackground(PRIMARY_GREEN);
                badge.setOpaque(true);
                badge.setHorizontalAlignment(SwingConstants.CENTER);
                badge.setPreferredSize(new Dimension(24, 24));
                badge.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));
                
                JPanel badgeWrapper = new JPanel(new FlowLayout(FlowLayout.CENTER));
                badgeWrapper.setOpaque(false);
                badgeWrapper.add(badge);
                panel.add(badgeWrapper, BorderLayout.EAST);
            }
            
            return panel;
        }
    }
    
    class ModernUserRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                boolean isSelected, boolean cellHasFocus) {
            
            JPanel panel = new JPanel(new BorderLayout(12, 0));
            panel.setBorder(new EmptyBorder(8, 15, 8, 15));
            
            String text = value.toString();
            String displayName = text.split(" \\(")[0];
            boolean isOnline = text.contains("ONLINE");
            boolean isYou = text.contains("You");
            
            if (isSelected) {
                panel.setBackground(new Color(220, 240, 255));
            } else {
                panel.setBackground(SIDEBAR_COLOR);
            }
            
            // Avatar with online indicator
            JPanel avatarPanel = new JPanel(null);
            avatarPanel.setOpaque(false);
            avatarPanel.setPreferredSize(new Dimension(42, 42));
            
            JLabel avatar = new JLabel(createCircularIcon(displayName, 42));
            avatar.setBounds(0, 0, 42, 42);
            avatarPanel.add(avatar);
            
            if (isOnline && !isYou) {
                JLabel onlineDot = new JLabel("●");
                onlineDot.setFont(new Font("Segoe UI", Font.PLAIN, 14));
                onlineDot.setForeground(ONLINE_DOT);
                onlineDot.setBounds(30, 30, 12, 12);
                avatarPanel.add(onlineDot);
            }
            
            panel.add(avatarPanel, BorderLayout.WEST);
            
            // Text content
            JPanel textPanel = new JPanel(new GridLayout(2, 1, 0, 2));
            textPanel.setOpaque(false);
            
            JLabel nameLabel = new JLabel(displayName);
            if (isYou) {
                nameLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
                nameLabel.setForeground(PRIMARY_GREEN);
            } else {
                nameLabel.setFont(new Font("Segoe UI", Font.PLAIN, 13));
                nameLabel.setForeground(TEXT_PRIMARY);
            }
            
            JLabel statusLabel = new JLabel(isOnline ? "Online" : "Offline");
            statusLabel.setFont(new Font("Segoe UI", Font.PLAIN, 11));
            statusLabel.setForeground(isOnline ? ONLINE_DOT : TEXT_SECONDARY);
            
            textPanel.add(nameLabel);
            textPanel.add(statusLabel);
            panel.add(textPanel, BorderLayout.CENTER);
            
            return panel;
        }
    }
}