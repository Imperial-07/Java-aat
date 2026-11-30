import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

class DashboardStats {
    public final double totalGenerated;
    public final double totalConsumed;
    public final double solarTotal;
    public final double windTotal;
    public final int sourceCount;

    public DashboardStats(double gen, double con, double solar, double wind, int count) {
        this.totalGenerated = gen;
        this.totalConsumed = con;
        this.solarTotal = solar;
        this.windTotal = wind;
        this.sourceCount = count;
    }
}

class EnergyRepository {
    // Collections storing domain objects (Backend teammate backs these with JDBC)
    private final List<EnergySource> sources = new ArrayList<>();
    private final List<GenerationRecord> generationRecords = new ArrayList<>();
    private final List<ConsumptionRecord> consumptionRecords = new ArrayList<>();
    private final ExecutorService executor = Executors.newFixedThreadPool(4);

    private int nextSourceId = 1;
    private int nextGenId = 1;
    private int nextConId = 1;

    public EnergyRepository() {
        seedInitialData();
    }

    private void seedInitialData() {
        try {
            EnergySource s1 = addSource("Solar", "Block A Rooftop Array", "Main Campus", 50.0);
            EnergySource s2 = addSource("Wind", "North Ridge Turbine", "Hilltop Zone", 80.0);
            EnergySource s3 = addSource("Solar", "Library Solar Canopy", "Central Block", 35.0);

            LocalDate today = LocalDate.now();
            addGeneration(s1, 210.0, today.minusDays(4));
            addGeneration(s2, 340.0, today.minusDays(4));
            addGeneration(s1, 235.0, today.minusDays(3));
            addGeneration(s3, 150.0, today.minusDays(2));
            addGeneration(s2, 410.0, today.minusDays(1));
            addGeneration(s1, 245.0, today);

            addConsumption(480.0, today.minusDays(4));
            addConsumption(310.0, today.minusDays(3));
            addConsumption(290.0, today.minusDays(2));
            addConsumption(350.0, today.minusDays(1));
            addConsumption(220.0, today);
        } catch (InvalidMeterReadingException ignored) {}
    }

    // --- Source CRUD ---
    public EnergySource addSource(String type, String name, String location, double capacityKw)
            throws InvalidMeterReadingException {
        if (name == null || name.isBlank() || location == null || location.isBlank()) {
            throw new InvalidMeterReadingException("Source name and location cannot be empty.");
        }
        if (capacityKw <= 0) {
            throw new InvalidMeterReadingException("Generation capacity must be greater than 0 kW.");
        }
        EnergySource src = type.equalsIgnoreCase("Solar")
                ? new SolarEnergy(nextSourceId++, name.trim(), location.trim(), capacityKw)
                : new WindEnergy(nextSourceId++, name.trim(), location.trim(), capacityKw);
        sources.add(src);
        return src;
    }

    public void updateSource(int id, String type, String name, String location, double capacityKw)
            throws InvalidMeterReadingException {
        if (name == null || name.isBlank() || location == null || location.isBlank()) {
            throw new InvalidMeterReadingException("Source name and location cannot be empty.");
        }
        if (capacityKw <= 0) {
            throw new InvalidMeterReadingException("Capacity must be > 0 kW.");
        }
        for (int i = 0; i < sources.size(); i++) {
            if (sources.get(i).getId() == id) {
                EnergySource updated = type.equalsIgnoreCase("Solar")
                        ? new SolarEnergy(id, name.trim(), location.trim(), capacityKw)
                        : new WindEnergy(id, name.trim(), location.trim(), capacityKw);
                sources.set(i, updated);
                return;
            }
        }
    }

    public void deleteSource(int id) {
        sources.removeIf(s -> s.getId() == id);
        generationRecords.removeIf(g -> g.getSource().getId() == id);
    }

    public List<EnergySource> getAllSources() {
        return new ArrayList<>(sources);
    }

    // --- Generation & Consumption ---
    public GenerationRecord addGeneration(EnergySource source, double rawKwh, LocalDate date)
            throws InvalidMeterReadingException {
        if (source == null) {
            throw new InvalidMeterReadingException("Please select an energy source.");
        }
        if (rawKwh <= 0) {
            throw new InvalidMeterReadingException("Meter reading must be positive (> 0 kWh).");
        }
        double maxDailyPossible = source.getCapacityKw() * 24.0;
        if (rawKwh > maxDailyPossible) {
            throw new InvalidMeterReadingException(
                String.format("Invalid reading: %.1f kWh exceeds 24h max capacity (%.1f kWh) for %s.",
                rawKwh, maxDailyPossible, source.getName()));
        }
        GenerationRecord rec = new GenerationRecord(nextGenId++, source, rawKwh, date);
        generationRecords.add(rec);
        return rec;
    }

    public void deleteGeneration(int id) {
        generationRecords.removeIf(r -> r.getId() == id);
    }

    public ConsumptionRecord addConsumption(double kwh, LocalDate date)
            throws InvalidMeterReadingException {
        if (kwh <= 0 || kwh > 100000) {
            throw new InvalidMeterReadingException("Consumption reading must be between 0.1 and 100,000 kWh.");
        }
        ConsumptionRecord rec = new ConsumptionRecord(nextConId++, kwh, date);
        consumptionRecords.add(rec);
        return rec;
    }

    public void deleteConsumption(int id) {
        consumptionRecords.removeIf(r -> r.getId() == id);
    }

    public List<GenerationRecord> getGenerationRecords() {
        return generationRecords.stream()
                .sorted(Comparator.comparing(GenerationRecord::getDate).reversed())
                .collect(Collectors.toList());
    }

    public List<ConsumptionRecord> getConsumptionRecords() {
        return consumptionRecords.stream()
                .sorted(Comparator.comparing(ConsumptionRecord::getDate).reversed())
                .collect(Collectors.toList());
    }

    // --- Multithreaded Concurrent Metric Processing ---
    public DashboardStats computeStatsConcurrently() throws ExecutionException, InterruptedException {
        Callable<Double> totalGenTask = () ->
                generationRecords.stream().mapToDouble(GenerationRecord::getNetKwh).sum();
        Callable<Double> totalConTask = () ->
                consumptionRecords.stream().mapToDouble(ConsumptionRecord::getKwh).sum();
        Callable<Double> solarTask = () ->
                generationRecords.stream()
                        .filter(r -> r.getSource() instanceof SolarEnergy)
                        .mapToDouble(GenerationRecord::getNetKwh).sum();
        Callable<Double> windTask = () ->
                generationRecords.stream()
                        .filter(r -> r.getSource() instanceof WindEnergy)
                        .mapToDouble(GenerationRecord::getNetKwh).sum();

        Future<Double> fGen = executor.submit(totalGenTask);
        Future<Double> fCon = executor.submit(totalConTask);
        Future<Double> fSolar = executor.submit(solarTask);
        Future<Double> fWind = executor.submit(windTask);

        return new DashboardStats(fGen.get(), fCon.get(), fSolar.get(), fWind.get(), sources.size());
    }

    public Map<String, Double> getGroupedGeneration(String period) {
        Map<String, Double> map = new TreeMap<>();
        for (GenerationRecord r : generationRecords) {
            String key;
            if ("Weekly".equals(period)) {
                int week = (r.getDate().getDayOfMonth() - 1) / 7 + 1;
                key = r.getDate().getMonth().toString().substring(0, 3) + " W" + week;
            } else if ("Monthly".equals(period)) {
                key = YearMonth.from(r.getDate()).toString();
            } else {
                key = r.getDate().toString().substring(5); // MM-DD
            }
            map.merge(key, r.getNetKwh(), Double::sum);
        }
        return map;
    }

    public void shutdown() {
        executor.shutdown();
    }
}