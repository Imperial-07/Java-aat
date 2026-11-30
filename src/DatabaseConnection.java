import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * DatabaseConnection — Manages the JDBC connection to Supabase PostgreSQL.
 *
 * HOW IT WORKS:
 * 1. Supabase gives you a PostgreSQL database with a host, port, user, and password.
 * 2. This class uses JDBC (Java Database Connectivity) to connect to it.
 * 3. We use a "singleton" pattern — only ONE connection exists at a time,
 *    shared across the whole application, so we don't waste resources.
 *
 * WHAT IS JDBC?
 * - JDBC is Java's standard API for talking to any SQL database.
 * - You need a "driver" (a .jar file) for the specific database you use.
 * - For PostgreSQL, the driver is "postgresql-xx.x.x.jar".
 * - The driver translates Java method calls into PostgreSQL wire protocol.
 *
 * WHERE TO FIND YOUR SUPABASE CREDENTIALS:
 * - Go to Supabase Dashboard → Project Settings → Database
 * - Copy: Host, Port (usually 5432), Database name, User, Password
 */
public class DatabaseConnection {

    // ── Connection parameters (replace with your Supabase credentials) ──
    // Format: jdbc:postgresql://HOST:PORT/DATABASE
    private static final String URL      = "jdbc:postgresql://YOUR_SUPABASE_HOST:5432/postgres";
    private static final String USER     = "postgres";
    private static final String PASSWORD = "YOUR_SUPABASE_PASSWORD";

    // The single shared connection instance (Singleton pattern)
    private static Connection connection = null;

    /**
     * Returns the shared database connection.
     * If no connection exists yet (or it was closed), a new one is created.
     *
     * "synchronized" ensures thread safety — if two threads call this at
     * the same time, only one creates the connection.
     */
    public static synchronized Connection getConnection() throws SQLException {
        if (connection == null || connection.isClosed()) {
            try {
                // Step 1: Load the PostgreSQL JDBC driver class into memory.
                // This tells Java "hey, the PostgreSQL driver exists, register it."
                Class.forName("org.postgresql.Driver");

                // Step 2: DriverManager.getConnection() actually opens the
                // TCP connection to Supabase and authenticates.
                connection = DriverManager.getConnection(URL, USER, PASSWORD);

                System.out.println("✅ Connected to Supabase PostgreSQL successfully!");
            } catch (ClassNotFoundException e) {
                // This happens if postgresql-xx.jar is not in the classpath
                System.err.println("❌ PostgreSQL JDBC Driver not found!");
                System.err.println("   Add postgresql-42.7.3.jar to your classpath.");
                throw new SQLException("Driver not found", e);
            }
        }
        return connection;
    }

    /**
     * Closes the database connection gracefully.
     * Called when the application exits (from EnergyRepository.shutdown()).
     */
    public static synchronized void closeConnection() {
        if (connection != null) {
            try {
                connection.close();
                System.out.println("🔌 Database connection closed.");
            } catch (SQLException e) {
                System.err.println("Error closing connection: " + e.getMessage());
            }
        }
    }
}
