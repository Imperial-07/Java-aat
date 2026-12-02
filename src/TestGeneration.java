import java.time.LocalDate;
import java.util.List;

public class TestGeneration {

    public static void main(String[] args) {

        EnergyRepository repo = new EnergyRepository();

        try {
            List<EnergySource> sources = repo.getAllSources();

            if (sources.isEmpty()) {
                System.out.println("No energy source found!");
                return;
            }

            // Use the existing energy source
            EnergySource source = sources.get(0);

            // Add 1 kWh of raw generation
            GenerationRecord record =
                    repo.addGeneration(source, 1.0, LocalDate.now());

            System.out.println("Generation record inserted successfully!");

            System.out.println("Raw Generation: 1.0 kWh");
            System.out.println("Net Generation: "
                    + record.getNetKwh() + " kWh");

            // Read records back from the database
            System.out.println("\nTotal Generation Records: "
                    + repo.getGenerationRecords().size());

        } catch (Exception e) {
            System.out.println("Test failed: " + e.getMessage());
            e.printStackTrace();
        } finally {
            repo.shutdown();
        }
    }
}