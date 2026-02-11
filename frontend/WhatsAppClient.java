package frontend;

import javax.swing.*;

public class WhatsAppClient {
    public static void main(String[] args) {
        // Run on Event Dispatch Thread
        SwingUtilities.invokeLater(() -> {
            try {
                // Create network manager
                NetworkManager networkManager = new NetworkManager();
                
                // Create and show login window
                LoginWindow loginWindow = new LoginWindow(networkManager);
                loginWindow.setVisible(true);
                
                System.out.println("WhatsApp Clone Client Started");
                
            } catch (Exception e) {
                System.err.println("Error starting client: " + e.getMessage());
                e.printStackTrace();
                
                JOptionPane.showMessageDialog(null, 
                    "Error starting application: " + e.getMessage(), 
                    "Startup Error", 
                    JOptionPane.ERROR_MESSAGE);
            }
        });
    }
}