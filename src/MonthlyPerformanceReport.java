
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.Locale;

public class MonthlyPerformanceReport {

    public static class MonthlySummary {

        private final YearMonth month;
        private double solarGeneration;
        private double windGeneration;
        private double totalConsumption;

        public MonthlySummary(YearMonth month) {
            this.month = month;
        }

        public void addSolarGeneration(double value) {
            solarGeneration += value;
        }

        public void addWindGeneration(double value) {
            windGeneration += value;
        }

        public void addConsumption(double value) {
            totalConsumption += value;
        }

        public double getSolarGeneration() {
            return solarGeneration;
        }

        public double getWindGeneration() {
            return windGeneration;
        }

        public double getTotalGenerated() {
            return solarGeneration + windGeneration;
        }

        public double getTotalConsumption() {
            return totalConsumption;
        }

        public double getRenewableEnergyUsed() {
            return Math.min(getTotalGenerated(), totalConsumption);
        }

        public double getGridEnergyRequired() {
            return Math.max(0, totalConsumption - getTotalGenerated());
        }

        public double getExcessEnergy() {
            return Math.max(0, getTotalGenerated() - totalConsumption);
        }

        public double getCostSavings() {
            return getRenewableEnergyUsed() * EnergySource.TARIFF_RATE;
        }

        public double getGridElectricityCost() {
            return getGridEnergyRequired() * EnergySource.TARIFF_RATE;
        }

        public double getGridDependency() {
            if (totalConsumption == 0) {
                return 0;
            }

            return (getGridEnergyRequired() / totalConsumption) * 100;
        }

        private double round(double value) {
            return Math.round(value * 100.0) / 100.0;
        }

        @Override
        public String toString() {
            return "\n========== MONTH: " + month + " =========="
                    + "\nSolar Generation: " + round(solarGeneration) + " kWh"
                    + "\nWind Generation: " + round(windGeneration) + " kWh"
                    + "\nTotal Generation: " + round(getTotalGenerated()) + " kWh"
                    + "\nTotal Consumption: " + round(totalConsumption) + " kWh"
                    + "\nRenewable Energy Used: " + round(getRenewableEnergyUsed()) + " kWh"
                    + "\nGrid Energy Required: " + round(getGridEnergyRequired()) + " kWh"
                    + "\nExcess Energy: " + round(getExcessEnergy()) + " kWh"
                    + "\nCost Savings: Rs. " + round(getCostSavings())
                    + "\nGrid Electricity Cost: Rs. " + round(getGridElectricityCost())
                    + "\nGrid Dependency: " + round(getGridDependency()) + "%";
        }
    }

    public Map<YearMonth, MonthlySummary> generateMonthlyReport(
            List<GenerationRecord> generationRecords,
            List<ConsumptionRecord> consumptionRecords) {

        if (generationRecords == null || consumptionRecords == null) {
            throw new IllegalArgumentException("Records cannot be null.");
        }

        Map<YearMonth, MonthlySummary> monthlyData = new TreeMap<>();

        // Group generation records by month.
        for (GenerationRecord record : generationRecords) {

            if (record == null || record.getDate() == null
                    || record.getSource() == null) {
                continue;
            }

            YearMonth month = YearMonth.from(record.getDate());

            MonthlySummary summary = monthlyData.computeIfAbsent(
                    month, MonthlySummary::new);

            String type = record.getSource().getSourceType();

            if ("Solar".equalsIgnoreCase(type)) {
                summary.addSolarGeneration(record.getNetKwh());

            } else if ("Wind".equalsIgnoreCase(type)) {
                summary.addWindGeneration(record.getNetKwh());
            }
        }

        // Group consumption records by month.
        for (ConsumptionRecord record : consumptionRecords) {

            if (record == null || record.getDate() == null) {
                continue;
            }

            YearMonth month = YearMonth.from(record.getDate());

            MonthlySummary summary = monthlyData.computeIfAbsent(
                    month, MonthlySummary::new);

            summary.addConsumption(record.getKwh());
        }

        return monthlyData;
    }

    public void displayMonthlyReport(
            Map<YearMonth, MonthlySummary> monthlyData) {

        if (monthlyData == null || monthlyData.isEmpty()) {
            System.out.println("No monthly records available.");
            return;
        }

        System.out.println("\n===== MONTHLY ENERGY PERFORMANCE REPORT =====");

        for (MonthlySummary summary : monthlyData.values()) {
            System.out.println(summary);
        }

        System.out.println("\n===== END OF MONTHLY REPORT =====");
    }
}
