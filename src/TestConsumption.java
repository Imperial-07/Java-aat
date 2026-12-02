import java.time.LocalDate;

public class TestConsumption {

    public static void main(String[] args) {

        EnergyRepository repo = new EnergyRepository();

        try {
            // Add 5 kWh consumption for Main Building
            repo.addConsumption(5.0, LocalDate.now());

            System.out.println("Consumption record inserted!");

            System.out.println("Building: Main Building");
            System.out.println("Energy Consumed: 5.0 kWh");

            System.out.println("Total Consumption Records: "
                    + repo.getConsumptionRecords().size());

        } catch (Exception e) {
            System.out.println("Test failed: " + e.getMessage());
            e.printStackTrace();
        } finally {
            repo.shutdown();
        }
    }
}