# WhatsApp Clone

This is a simple WhatsApp Clone application built with Java (Swing for GUI) and MySQL.

## Project Structure

- `server/`: Contains the server-side code and configuration.
- `frontend/`: Contains the client-side code and UI forms.
- `model/`: Contains shared data models and protocol definitions.
- `lib/`: Contains external libraries (MySQL Connector).
- `misc/`: Contains old project files and backups.

## Prerequisites

- Java Development Kit (JDK) 8 or higher
- MySQL Server

## Configuration

1.  Make sure MySQL is running.
2.  Create a database and user as per your requirements.
3.  Update `server/config/database.properties` with your database credentials:
    ```properties
    db.url=jdbc:mysql://localhost:3306/your_database_name
    db.username=your_username
    db.password=your_password
    ```

## How to Compile and Run

### compilation

Open a terminal in the project root directory and run:

```bash
# Compile all files
javac -cp "lib/mysql-connector-j-9.4.0.jar;." server/*.java frontend/*.java model/*.java
```

### Running the Server

```bash
java -cp "lib/mysql-connector-j-9.4.0.jar;." server.WhatsAppServer
```

### Running the Client

```bash
java -cp "lib/mysql-connector-j-9.4.0.jar;." frontend.LoginWindow
```

## Features

- User Registration and Login
- One-on-one Chat
- Group Chat (if implemented)
- Real-time messaging
