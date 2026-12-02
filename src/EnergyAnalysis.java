
import java.time.YearMonth;
import java.util.Map;

public class EnergyAnalysis {

    public void analyseMonthlyPerformance(
            Map<YearMonth, MonthlyPerformanceReport.MonthlySummary> monthlyData) {

        if (monthlyData == null || monthlyData.isEmpty()) {
            System.out.println("No monthly data available for analysis.");
            return;
        }

        int excessMonths = 0;
        int dependentMonths = 0;
        int balancedMonths = 0;

        double totalExcessEnergy = 0;
        double totalGridEnergy = 0;
        double totalRenewableUsed = 0;

        System.out.println("\n===== MONTHLY ENERGY ANALYSIS =====");

        for (Map.Entry<YearMonth,
                MonthlyPerformanceReport.MonthlySummary> entry
                : monthlyData.entrySet()) {

            YearMonth month = entry.getKey();
            MonthlyPerformanceReport.MonthlySummary summary =
                    entry.getValue();

            double generated = summary.getTotalGenerated();
            double consumed = summary.getTotalConsumption();

            System.out.println("\nMonth: " + month);
            System.out.printf("Generation: %.2f kWh%n", generated);
            System.out.printf("Consumption: %.2f kWh%n", consumed);

            if (generated > consumed) {
                System.out.println("Status: EXCESS GENERATION");
                System.out.printf("Unused Renewable Energy: %.2f kWh%n",
                        summary.getExcessEnergy());
                excessMonths++;

            } else if (generated < consumed) {
                System.out.println("Status: GRID DEPENDENT");
                System.out.printf("Additional Grid Energy Required: %.2f kWh%n",
                        summary.getGridEnergyRequired());
                dependentMonths++;

            } else {
                System.out.println("Status: ENERGY BALANCED");
                balancedMonths++;
            }

            totalExcessEnergy += summary.getExcessEnergy();
            totalGridEnergy += summary.getGridEnergyRequired();
            totalRenewableUsed += summary.getRenewableEnergyUsed();
        }

        System.out.println("\n===== OVERALL ANALYSIS =====");

        System.out.println("Months with Excess Generation: " + excessMonths);
        System.out.println("Grid Dependent Months: " + dependentMonths);
        System.out.println("Balanced Months: " + balancedMonths);

        System.out.printf("Total Excess Energy: %.2f kWh%n",
                totalExcessEnergy);

        System.out.printf("Total Grid Energy Required: %.2f kWh%n",
                totalGridEnergy);

        System.out.printf("Total Renewable Energy Utilised: %.2f kWh%n",
                totalRenewableUsed);

        System.out.println("\n===== ANALYSIS COMPLETE =====");
    }
}
