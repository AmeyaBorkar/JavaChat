package frontend;

import model.Protocol;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

public class RegisterWindow extends JDialog {
    private JTextField usernameField;
    private JPasswordField passwordField;
    private JPasswordField confirmPasswordField;
    private JTextField displayNameField;
    private JButton registerButton;
    private JButton cancelButton;
    private NetworkManager networkManager;
    private Timer currentTimeoutTimer; // Add this field
    
    public RegisterWindow(JFrame parent, NetworkManager networkManager) {
        super(parent, "Register New User", true);
        this.networkManager = networkManager;
        networkManager.setRegisterWindow(this);
        initializeComponents();
        setupLayout();
        setupEventHandlers();
    }
    
    private void initializeComponents() {
        setSize(400, 300);
        setLocationRelativeTo(getParent());
        setResizable(false);
        
        usernameField = new JTextField(20);
        passwordField = new JPasswordField(20);
        confirmPasswordField = new JPasswordField(20);
        displayNameField = new JTextField(20);
        registerButton = new JButton("Register");
        cancelButton = new JButton("Cancel");
        
        getRootPane().setDefaultButton(registerButton);
    }
    
    private void setupLayout() {
        setLayout(new BorderLayout());
        
        // Title panel
        JPanel titlePanel = new JPanel();
        titlePanel.setBackground(new Color(64, 128, 191));
        JLabel titleLabel = new JLabel("Create New Account");
        titleLabel.setFont(new Font("Arial", Font.BOLD, 18));
        titleLabel.setForeground(Color.WHITE);
        titlePanel.add(titleLabel);
        
        // Form panel
        JPanel formPanel = new JPanel(new GridBagLayout());
        formPanel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 8, 8, 8);
        
        // Username
        gbc.gridx = 0; gbc.gridy = 0; gbc.anchor = GridBagConstraints.EAST;
        formPanel.add(new JLabel("Username:"), gbc);
        
        gbc.gridx = 1; gbc.fill = GridBagConstraints.HORIZONTAL;
        formPanel.add(usernameField, gbc);
        
        // Display Name
        gbc.gridx = 0; gbc.gridy = 1; gbc.fill = GridBagConstraints.NONE; gbc.anchor = GridBagConstraints.EAST;
        formPanel.add(new JLabel("Display Name:"), gbc);
        
        gbc.gridx = 1; gbc.fill = GridBagConstraints.HORIZONTAL;
        formPanel.add(displayNameField, gbc);
        
        // Password
        gbc.gridx = 0; gbc.gridy = 2; gbc.fill = GridBagConstraints.NONE; gbc.anchor = GridBagConstraints.EAST;
        formPanel.add(new JLabel("Password:"), gbc);
        
        gbc.gridx = 1; gbc.fill = GridBagConstraints.HORIZONTAL;
        formPanel.add(passwordField, gbc);
        
        // Confirm Password
        gbc.gridx = 0; gbc.gridy = 3; gbc.fill = GridBagConstraints.NONE; gbc.anchor = GridBagConstraints.EAST;
        formPanel.add(new JLabel("Confirm Password:"), gbc);
        
        gbc.gridx = 1; gbc.fill = GridBagConstraints.HORIZONTAL;
        formPanel.add(confirmPasswordField, gbc);
        
        // Button panel
        JPanel buttonPanel = new JPanel(new FlowLayout());
        registerButton.setBackground(new Color(64, 128, 191));
        registerButton.setForeground(Color.WHITE);
        registerButton.setPreferredSize(new Dimension(90, 30));
        
        cancelButton.setBackground(new Color(128, 128, 128));
        cancelButton.setForeground(Color.WHITE);
        cancelButton.setPreferredSize(new Dimension(90, 30));
        
        buttonPanel.add(registerButton);
        buttonPanel.add(cancelButton);
        
        // Add panels to dialog
        add(titlePanel, BorderLayout.NORTH);
        add(formPanel, BorderLayout.CENTER);
        add(buttonPanel, BorderLayout.SOUTH);
    }
    
    private void setupEventHandlers() {
        registerButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                performRegistration();
            }
        });
        
        cancelButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                dispose();
            }
        });
    }
    
    private void performRegistration() {
        String username = usernameField.getText().trim();
        String displayName = displayNameField.getText().trim();
        String password = new String(passwordField.getPassword());
        String confirmPassword = new String(confirmPasswordField.getPassword());
        
        // Validation
        if (username.isEmpty() || displayName.isEmpty() || password.isEmpty()) {
            showError("All fields are required");
            return;
        }
        
        if (username.length() < 3) {
            showError("Username must be at least 3 characters");
            return;
        }
        
        if (password.length() < 4) {
            showError("Password must be at least 4 characters");
            return;
        }
        
        if (!password.equals(confirmPassword)) {
            showError("Passwords do not match");
            return;
        }
        
        // Disable register button during registration
        registerButton.setEnabled(false);
        registerButton.setText("Registering...");
        
        // Send registration request
        String registerMessage = Protocol.formatMessage(Protocol.REGISTER, username, password, displayName);
        networkManager.sendMessage(registerMessage);
        
        // Cancel any existing timeout timer
        if (currentTimeoutTimer != null) {
            currentTimeoutTimer.stop();
        }
        
        // Set timeout for registration response
        currentTimeoutTimer = new Timer(10000, e -> {
            resetRegisterButton();
            showError("Registration timeout. Please try again.");
        });
        currentTimeoutTimer.setRepeats(false);
        currentTimeoutTimer.start();
    }
    
    private void resetRegisterButton() {
        registerButton.setEnabled(true);
        registerButton.setText("Register");
    }
    
    public void handleRegistrationResponse(boolean success, String message) {
        SwingUtilities.invokeLater(() -> {
            // Cancel timeout timer first
            if (currentTimeoutTimer != null) {
                currentTimeoutTimer.stop();
                currentTimeoutTimer = null;
            }
            
            resetRegisterButton();
            
            if (success) {
                JOptionPane.showMessageDialog(this, "Registration successful! You can now login.", "Success", JOptionPane.INFORMATION_MESSAGE);
                
                // Clear fields and close dialog
                usernameField.setText("");
                displayNameField.setText("");
                passwordField.setText("");
                confirmPasswordField.setText("");
                
                dispose();
            } else {
                showError(message);
            }
        });
    }
    
    public void showError(String message) {
        SwingUtilities.invokeLater(() -> {
            // Cancel timeout timer when showing error
            if (currentTimeoutTimer != null) {
                currentTimeoutTimer.stop();
                currentTimeoutTimer = null;
            }
            
            resetRegisterButton();
            JOptionPane.showMessageDialog(this, message, "Registration Error", JOptionPane.ERROR_MESSAGE);
        });
    }
    
    public void showSuccess(String message) {
        SwingUtilities.invokeLater(() -> {
            JOptionPane.showMessageDialog(this, message, "Success", JOptionPane.INFORMATION_MESSAGE);
        });
    }
}