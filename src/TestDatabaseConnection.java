
import java.sql.Connection;
import java.sql.DatabaseMetaData;

public class TestDatabaseConnection {

    public static void main(String[] args) {
        try (Connection con = DatabaseConnection.openNewConnection()) {

            DatabaseMetaData meta = con.getMetaData();

            System.out.println("Connected to Neon successfully!");
            System.out.println("Database: " + meta.getDatabaseProductName());
            System.out.println("Version: " + meta.getDatabaseProductVersion());

        } catch (Exception e) {
            System.out.println("Connection failed!");
            System.out.println(e.getMessage());
        }
    }
}
