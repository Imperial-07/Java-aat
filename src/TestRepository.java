
public class TestRepository {

    public static void main(String[] args) {

        EnergyRepository repo = new EnergyRepository();

        System.out.println("\n===== DATABASE TEST =====");

        System.out.println("Energy Sources: "
                + repo.getAllSources().size());

        System.out.println("Generation Records: "
                + repo.getGenerationRecords().size());

        System.out.println("Consumption Records: "
                + repo.getConsumptionRecords().size());

        try {
            DashboardStats stats = repo.computeStatsConcurrently();

            System.out.println("\n===== DASHBOARD TEST =====");
            System.out.println("Total Generated: " + stats.totalGenerated);
            System.out.println("Total Consumed: " + stats.totalConsumed);
            System.out.println("Solar Generation: " + stats.solarTotal);
            System.out.println("Wind Generation: " + stats.windTotal);
            System.out.println("Number of Sources: " + stats.sourceCount);

        } catch (Exception e) {
            System.out.println("Dashboard test failed: " + e.getMessage());
        }

        repo.shutdown();
    }
}
