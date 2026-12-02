
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DatabaseConnection {

    private static final String URL = System.getenv("ENERGY_DB_URL");
    private static final String USER = System.getenv("ENERGY_DB_USER");
    private static final String PASSWORD = System.getenv("ENERGY_DB_PASSWORD");

    private static Connection connection = null;

    // Creates a new connection whenever required.
    public static Connection openNewConnection() throws SQLException {
        checkCredentials();

        try {
            Class.forName("org.postgresql.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException("PostgreSQL JDBC Driver not found.", e);
        }

        return DriverManager.getConnection(URL, USER, PASSWORD);
    }

    // Returns the shared connection.
    public static synchronized Connection getConnection() throws SQLException {
        if (connection == null || connection.isClosed()) {
            connection = openNewConnection();
            System.out.println("Connected to Neon PostgreSQL successfully!");
        }
        return connection;
    }

    private static void checkCredentials() throws SQLException {
        if (URL == null || USER == null || PASSWORD == null
                || URL.isBlank() || USER.isBlank() || PASSWORD.isBlank()) {
            throw new SQLException(
                "Database settings are missing. Set ENERGY_DB_URL, "
                + "ENERGY_DB_USER and ENERGY_DB_PASSWORD."
            );
        }
    }

    public static synchronized void closeConnection() {
        if (connection != null) {
            try {
                connection.close();
                connection = null;
                System.out.println("Database connection closed.");
            } catch (SQLException e) {
                System.err.println("Error closing connection: " + e.getMessage());
            }
        }
    }
}
