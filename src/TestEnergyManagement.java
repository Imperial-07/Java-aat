
import java.util.concurrent.ExecutionException;

public class TestEnergyManagement {

    public static void main(String[] args) {

        EnergyRepository repo = new EnergyRepository();

        try {
            // Fetch actual dashboard data from Neon.
            DashboardStats stats = repo.computeStatsConcurrently();

            // Perform advanced energy calculations.
            EnergyManagementCalculator calculator =
                    new EnergyManagementCalculator();

            EnergyManagementReport report =
                    calculator.calculate(stats);

            // Display the complete report.
            System.out.println(report);

        } catch (ExecutionException | InterruptedException e) {
            System.out.println("Dashboard calculation failed: "
                    + e.getMessage());

            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }

        } catch (IllegalArgumentException e) {
            System.out.println("Invalid calculation: " + e.getMessage());

        } finally {
            repo.shutdown();
        }
    }
}

