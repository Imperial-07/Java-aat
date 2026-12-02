
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class TestExcessGeneration {

    public static void main(String[] args) {

        // Create sample energy sources.
        EnergySource solar = new SolarEnergy(
                1, "Solar Panel", "Campus Roof", 5.0);

        EnergySource wind = new WindEnergy(
                2, "Wind Turbine", "Campus Ground", 2.0);

        // Create sample generation records.
        List<GenerationRecord> generationRecords = new ArrayList<>();

        generationRecords.add(
                new GenerationRecord(
                        1, solar, 10.0,
                        LocalDate.of(2026, 12, 10)));

        generationRecords.add(
                new GenerationRecord(
                        2, wind, 2.0,
                        LocalDate.of(2026, 12, 10)));

        // Create sample consumption records.
        List<ConsumptionRecord> consumptionRecords = new ArrayList<>();

        consumptionRecords.add(
                new ConsumptionRecord(
                        1, 5.0,
                        LocalDate.of(2026, 12, 10)));

        // Generate monthly report using sample data.
        MonthlyPerformanceReport report =
                new MonthlyPerformanceReport();

        Map<YearMonth, MonthlyPerformanceReport.MonthlySummary> monthlyData =
                report.generateMonthlyReport(
                        generationRecords,
                        consumptionRecords);

        report.displayMonthlyReport(monthlyData);

        // Analyse excess generation.
        EnergyAnalysis analysis = new EnergyAnalysis();

        analysis.analyseMonthlyPerformance(monthlyData);
    }
}
