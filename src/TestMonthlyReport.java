
import java.util.List;
import java.util.Map;
import java.time.YearMonth;

public class TestMonthlyReport {

    public static void main(String[] args) {

        EnergyRepository repo = new EnergyRepository();

        try {
            // Fetch actual records from Neon.
            List<GenerationRecord> generationRecords =
                    repo.getGenerationRecords();

            List<ConsumptionRecord> consumptionRecords =
                    repo.getConsumptionRecords();

            // Generate monthly performance report.
            MonthlyPerformanceReport report =
                    new MonthlyPerformanceReport();

            Map<YearMonth, MonthlyPerformanceReport.MonthlySummary> monthlyData =
                    report.generateMonthlyReport(
                            generationRecords,
                            consumptionRecords
                    );

            // Display monthly report.
            report.displayMonthlyReport(monthlyData);

            // Perform excess generation analysis.
            EnergyAnalysis analysis = new EnergyAnalysis();

            analysis.analyseMonthlyPerformance(monthlyData);

        } catch (Exception e) {
            System.out.println("Report failed: " + e.getMessage());
            e.printStackTrace();

        } finally {
            repo.shutdown();
        }
    }
}
