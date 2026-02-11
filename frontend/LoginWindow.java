package frontend;

import model.Protocol;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

public class LoginWindow extends JFrame {
    private JTextField usernameField;
    private JPasswordField passwordField;
    private JButton loginButton;
    private JButton registerButton;
    private NetworkManager networkManager;
    private Timer currentTimeoutTimer; // Add this field
    
    public LoginWindow(NetworkManager networkManager) {
        this.networkManager = networkManager;
        networkManager.setLoginWindow(this); // Set this window in NetworkManager
        initializeComponents();
        setupLayout();
        setupEventHandlers();
    }
    
    private void initializeComponents() {
        setTitle("WhatsApp Clone - Login");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(350, 250);
        setLocationRelativeTo(null);
        setResizable(false);
        
        usernameField = new JTextField(20);
        passwordField = new JPasswordField(20);
        loginButton = new JButton("Login");
        registerButton = new JButton("Register");
        
        // Make login button default
        getRootPane().setDefaultButton(loginButton);
    }
    
    private void setupLayout() {
        setLayout(new BorderLayout());
        
        // Title panel
        JPanel titlePanel = new JPanel();
        titlePanel.setBackground(new Color(37, 211, 102)); // WhatsApp green
        JLabel titleLabel = new JLabel("WhatsApp Clone");
        titleLabel.setFont(new Font("Arial", Font.BOLD, 24));
        titleLabel.setForeground(Color.WHITE);
        titlePanel.add(titleLabel);
        
        // Form panel
        JPanel formPanel = new JPanel(new GridBagLayout());
        formPanel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);
        
        // Username
        gbc.gridx = 0; gbc.gridy = 0; gbc.anchor = GridBagConstraints.EAST;
        formPanel.add(new JLabel("Username:"), gbc);
        
        gbc.gridx = 1; gbc.fill = GridBagConstraints.HORIZONTAL;
        formPanel.add(usernameField, gbc);
        
        // Password
        gbc.gridx = 0; gbc.gridy = 1; gbc.fill = GridBagConstraints.NONE; gbc.anchor = GridBagConstraints.EAST;
        formPanel.add(new JLabel("Password:"), gbc);
        
        gbc.gridx = 1; gbc.fill = GridBagConstraints.HORIZONTAL;
        formPanel.add(passwordField, gbc);
        
        // Button panel
        JPanel buttonPanel = new JPanel(new FlowLayout());
        loginButton.setBackground(new Color(37, 211, 102));
        loginButton.setForeground(Color.WHITE);
        loginButton.setPreferredSize(new Dimension(80, 30));
        
        registerButton.setBackground(new Color(64, 128, 191));
        registerButton.setForeground(Color.WHITE);
        registerButton.setPreferredSize(new Dimension(80, 30));
        
        buttonPanel.add(loginButton);
        buttonPanel.add(registerButton);
        
        // Add panels to frame
        add(titlePanel, BorderLayout.NORTH);
        add(formPanel, BorderLayout.CENTER);
        add(buttonPanel, BorderLayout.SOUTH);
    }
    
    private void setupEventHandlers() {
        loginButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                performLogin();
            }
        });
        
        registerButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                showRegisterDialog();
            }
        });
    }
    
    private void performLogin() {
        String username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword());
        
        if (username.isEmpty() || password.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Please enter username and password", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }
        
        // Disable login button during login attempt
        loginButton.setEnabled(false);
        loginButton.setText("Logging in...");
        
        // Try to connect to server if not connected
        if (!networkManager.isConnected()) {
            System.out.println("Attempting to connect to server...");
            if (!networkManager.connect()) {
                JOptionPane.showMessageDialog(this, "Cannot connect to server", "Connection Error", JOptionPane.ERROR_MESSAGE);
                resetLoginButton();
                return;
            }
            System.out.println("Successfully connected to server!");
        }
        
        // Send login request
        String loginMessage = Protocol.formatMessage(Protocol.LOGIN, username, password);
        networkManager.sendMessage(loginMessage);
        
        // Cancel any existing timeout timer
        if (currentTimeoutTimer != null) {
            currentTimeoutTimer.stop();
        }
        
        // Set timeout for login response
        currentTimeoutTimer = new Timer(10000, e -> {
            resetLoginButton();
            JOptionPane.showMessageDialog(this, "Login timeout. Please try again.", "Error", JOptionPane.ERROR_MESSAGE);
        });
        currentTimeoutTimer.setRepeats(false);
        currentTimeoutTimer.start();
    }
    
    private void resetLoginButton() {
        loginButton.setEnabled(true);
        loginButton.setText("Login");
    }
    
    public void handleLoginResponse(boolean success, String message, String userId, String username, String displayName, String statusMessage) {
        SwingUtilities.invokeLater(() -> {
            // Cancel timeout timer first
            if (currentTimeoutTimer != null) {
                currentTimeoutTimer.stop();
                currentTimeoutTimer = null;
            }
            
            resetLoginButton();
            
            if (success) {
                System.out.println("Opening main chat window for: " + displayName);
                
                // Login successful - open main chat window
                this.setVisible(false);
                
                MainChatWindow mainWindow = new MainChatWindow(networkManager, userId, displayName);
                networkManager.setMainWindow(mainWindow);
                mainWindow.setVisible(true);
                
                // Close login window
                this.dispose();
                
            } else {
                JOptionPane.showMessageDialog(this, message, "Login Failed", JOptionPane.ERROR_MESSAGE);
            }
        });
    }
    
    private void showRegisterDialog() {
        // Make sure we're connected first
        if (!networkManager.isConnected()) {
            if (!networkManager.connect()) {
                JOptionPane.showMessageDialog(this, "Cannot connect to server", "Connection Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
        }
        
        RegisterWindow registerWindow = new RegisterWindow(this, networkManager);
        registerWindow.setVisible(true);
    }
    
    public void showError(String message) {
        SwingUtilities.invokeLater(() -> {
            // Cancel timeout timer when showing error
            if (currentTimeoutTimer != null) {
                currentTimeoutTimer.stop();
                currentTimeoutTimer = null;
            }
            
            resetLoginButton();
            JOptionPane.showMessageDialog(this, message, "Error", JOptionPane.ERROR_MESSAGE);
        });
    }
    
    public void showSuccess(String message) {
        SwingUtilities.invokeLater(() -> {
            JOptionPane.showMessageDialog(this, message, "Success", JOptionPane.INFORMATION_MESSAGE);
        });
    }
}