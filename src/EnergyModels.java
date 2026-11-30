import java.time.LocalDate;

// Custom Exception for invalid meter readings
class InvalidMeterReadingException extends Exception {
    public InvalidMeterReadingException(String message) {
        super(message);
    }
}

// Interface for polymorphic energy calculation
interface EnergyCalculation {
    double calculateEffectiveGeneration(double rawMeterKwh);
    String getSourceType();
}

// Abstract base class with static tariff member
abstract class EnergySource implements EnergyCalculation {
    public static double TARIFF_RATE = 8.50; // Common static tariff (INR/kWh)

    private int id;
    private String name;
    private String location;
    private double capacityKw;

    public EnergySource(int id, String name, String location, double capacityKw) {
        this.id = id;
        this.name = name;
        this.location = location;
        this.capacityKw = capacityKw;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public double getCapacityKw() { return capacityKw; }
    public void setCapacityKw(double capacityKw) { this.capacityKw = capacityKw; }

    @Override
    public String toString() {
        return name + " [" + getSourceType() + " - " + capacityKw + " kW]";
    }
}

class SolarEnergy extends EnergySource {
    private static final double INVERTER_EFFICIENCY = 0.92;

    public SolarEnergy(int id, String name, String location, double capacityKw) {
        super(id, name, location, capacityKw);
    }

    @Override
    public String getSourceType() { return "Solar"; }

    @Override
    public double calculateEffectiveGeneration(double rawMeterKwh) {
        return Math.round(rawMeterKwh * INVERTER_EFFICIENCY * 100.0) / 100.0;
    }
}

class WindEnergy extends EnergySource {
    private static final double TURBINE_EFFICIENCY = 0.88;

    public WindEnergy(int id, String name, String location, double capacityKw) {
        super(id, name, location, capacityKw);
    }

    @Override
    public String getSourceType() { return "Wind"; }

    @Override
    public double calculateEffectiveGeneration(double rawMeterKwh) {
        return Math.round(rawMeterKwh * TURBINE_EFFICIENCY * 100.0) / 100.0;
    }
}

class GenerationRecord {
    private int id;
    private EnergySource source;
    private double rawKwh;
    private double netKwh;
    private LocalDate date;

    public GenerationRecord(int id, EnergySource source, double rawKwh, LocalDate date) {
        this.id = id;
        this.source = source;
        this.rawKwh = rawKwh;
        // Runtime polymorphism in action
        this.netKwh = source.calculateEffectiveGeneration(rawKwh);
        this.date = date;
    }

    public int getId() { return id; }
    public EnergySource getSource() { return source; }
    public double getRawKwh() { return rawKwh; }
    public double getNetKwh() { return netKwh; }
    public LocalDate getDate() { return date; }
}

class ConsumptionRecord {
    private int id;
    private double kwh;
    private LocalDate date;

    public ConsumptionRecord(int id, double kwh, LocalDate date) {
        this.id = id;
        this.kwh = kwh;
        this.date = date;
    }

    public int getId() { return id; }
    public double getKwh() { return kwh; }
    public LocalDate getDate() { return date; }
}