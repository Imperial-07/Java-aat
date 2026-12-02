import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Extra business calculations using the existing project's model classes.
 * This class does not write to the database and can be added without replacing
 * EnergyModels.java or EnergyRepository.java.
 */
public final class EnergyInsights {
    // Illustrative grid emission factor. Make this configurable and cite the
    // chosen source in the project report before presenting it as a real factor.
    public static final double DEFAULT_GRID_EMISSION_KG_PER_KWH = 0.70;

    private EnergyInsights() { }

    public static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    public static double energyBalance(double generatedKwh, double consumedKwh) {
        return round2(generatedKwh - consumedKwh);
    }

    public static double renewableCoveragePercent(double generatedKwh, double consumedKwh) {
        if (consumedKwh <= 0) return 0.0;
        return round2(Math.min(generatedKwh / consumedKwh * 100.0, 100.0));
    }

    public static double estimatedGridImportKwh(double generatedKwh, double consumedKwh) {
        return round2(Math.max(0.0, consumedKwh - generatedKwh));
    }

    public static double estimatedSurplusKwh(double generatedKwh, double consumedKwh) {
        return round2(Math.max(0.0, generatedKwh - consumedKwh));
    }

    public static double estimatedSavingsRupees(double renewableUsedKwh, double tariffPerKwh) {
        if (renewableUsedKwh < 0 || tariffPerKwh < 0)
            throw new IllegalArgumentException("Energy and tariff cannot be negative.");
        return round2(renewableUsedKwh * tariffPerKwh);
    }

    public static double estimatedCarbonAvoidedKg(double renewableUsedKwh, double emissionFactor) {
        if (renewableUsedKwh < 0 || emissionFactor < 0)
            throw new IllegalArgumentException("Energy and emission factor cannot be negative.");
        return round2(renewableUsedKwh * emissionFactor);
    }

    /** Sums net generated energy by calendar month. */
    public static Map<YearMonth, Double> monthlyGeneration(List<GenerationRecord> records) {
        Map<YearMonth, Double> result = new TreeMap<>();
        if (records == null) return result;
        for (GenerationRecord record : records) {
            if (record == null || record.getDate() == null) continue;
            YearMonth month = YearMonth.from(record.getDate());
            result.merge(month, record.getNetKwh(), Double::sum);
        }
        result.replaceAll((month, value) -> round2(value));
        return result;
    }

    /** Sums consumption by calendar month. */
    public static Map<YearMonth, Double> monthlyConsumption(List<ConsumptionRecord> records) {
        Map<YearMonth, Double> result = new TreeMap<>();
        if (records == null) return result;
        for (ConsumptionRecord record : records) {
            if (record == null || record.getDate() == null) continue;
            result.merge(YearMonth.from(record.getDate()), record.getKwh(), Double::sum);
        }
        result.replaceAll((month, value) -> round2(value));
        return result;
    }

    public static String performanceStatus(double generatedKwh, double consumedKwh) {
        double balance = energyBalance(generatedKwh, consumedKwh);
        if (balance > 0.0001) return "SURPLUS";
        if (balance < -0.0001) return "DEFICIT";
        return "BALANCED";
    }

    public static boolean isValidDailyReading(double rawKwh, double capacityKw, LocalDate date) {
        return Double.isFinite(rawKwh) && Double.isFinite(capacityKw)
                && rawKwh > 0 && capacityKw > 0 && date != null
                && !date.isAfter(LocalDate.now()) && rawKwh <= capacityKw * 24.0;
    }
}
