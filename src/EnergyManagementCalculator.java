
class EnergyManagementReport {

    private final double totalGenerated;
    private final double totalConsumed;
    private final double energyBalance;
    private final double gridEnergyRequired;
    private final double excessEnergy;
    private final double renewableEnergyUsed;
    private final double costSavings;
    private final double gridElectricityCost;
    private final double gridDependencyPercentage;

    public EnergyManagementReport(
            double generated,
            double consumed,
            double balance,
            double gridRequired,
            double excess,
            double renewableUsed,
            double savings,
            double gridCost,
            double dependencyPercentage) {

        totalGenerated = generated;
        totalConsumed = consumed;
        energyBalance = balance;
        gridEnergyRequired = gridRequired;
        excessEnergy = excess;
        renewableEnergyUsed = renewableUsed;
        costSavings = savings;
        gridElectricityCost = gridCost;
        gridDependencyPercentage = dependencyPercentage;
    }

    public double getTotalGenerated() {
        return totalGenerated;
    }

    public double getTotalConsumed() {
        return totalConsumed;
    }

    public double getEnergyBalance() {
        return energyBalance;
    }

    public double getGridEnergyRequired() {
        return gridEnergyRequired;
    }

    public double getExcessEnergy() {
        return excessEnergy;
    }

    public double getRenewableEnergyUsed() {
        return renewableEnergyUsed;
    }

    public double getCostSavings() {
        return costSavings;
    }

    public double getGridElectricityCost() {
        return gridElectricityCost;
    }

    public double getGridDependencyPercentage() {
        return gridDependencyPercentage;
    }

    @Override
    public String toString() {
        return "\n===== ENERGY MANAGEMENT REPORT ====="
                + "\nTotal Generation: " + totalGenerated + " kWh"
                + "\nTotal Consumption: " + totalConsumed + " kWh"
                + "\nEnergy Balance: " + energyBalance + " kWh"
                + "\nGrid Energy Required: " + gridEnergyRequired + " kWh"
                + "\nExcess Energy: " + excessEnergy + " kWh"
                + "\nRenewable Energy Used: " + renewableEnergyUsed + " kWh"
                + "\nCost Savings: Rs. " + costSavings
                + "\nGrid Electricity Cost: Rs. " + gridElectricityCost
                + "\nGrid Dependency: " + gridDependencyPercentage + "%";
    }
}

public class EnergyManagementCalculator {

    public EnergyManagementReport calculate(DashboardStats stats) {

        if (stats == null) {
            throw new IllegalArgumentException(
                    "Dashboard statistics cannot be null.");
        }

        double generated = stats.totalGenerated;
        double consumed = stats.totalConsumed;
        double tariff = EnergySource.TARIFF_RATE;

        if (!Double.isFinite(generated) || generated < 0
                || !Double.isFinite(consumed) || consumed < 0
                || !Double.isFinite(tariff) || tariff < 0) {
            throw new IllegalArgumentException(
                    "Invalid energy or tariff values.");
        }

        // Energy balance
        double balance = generated - consumed;

        // Grid electricity required
        double gridRequired = Math.max(0, consumed - generated);

        // Excess renewable energy
        double excess = Math.max(0, generated - consumed);

        // Renewable energy actually used
        double renewableUsed = Math.min(generated, consumed);

        // Financial calculations
        double savings = renewableUsed * tariff;
        double gridCost = gridRequired * tariff;

        // Grid dependency percentage
        double dependency = consumed > 0
                ? (gridRequired / consumed) * 100
                : 0;

        return new EnergyManagementReport(
                round(generated),
                round(consumed),
                round(balance),
                round(gridRequired),
                round(excess),
                round(renewableUsed),
                round(savings),
                round(gridCost),
                round(dependency)
        );
    }

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
