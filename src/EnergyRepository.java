
import java.sql.*;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.concurrent.*;

class DashboardStats {
    public final double totalGenerated;
    public final double totalConsumed;
    public final double solarTotal;
    public final double windTotal;
    public final int sourceCount;

    public DashboardStats(double gen, double con, double solar,
                          double wind, int count) {
        totalGenerated = gen;
        totalConsumed = con;
        solarTotal = solar;
        windTotal = wind;
        sourceCount = count;
    }
}

class DashboardSnapshot {
    public final List<EnergySource> sources;
    public final List<GenerationRecord> generations;
    public final List<ConsumptionRecord> consumptions;
    public final DashboardStats stats;

    public DashboardSnapshot(List<EnergySource> sources,
                             List<GenerationRecord> generations,
                             List<ConsumptionRecord> consumptions,
                             DashboardStats stats) {
        this.sources = sources;
        this.generations = generations;
        this.consumptions = consumptions;
        this.stats = stats;
    }
}

class EnergyRepository {

    private final ExecutorService executor =
            Executors.newFixedThreadPool(4);

    public EnergyRepository() {
        this(true);
    }

    public EnergyRepository(boolean connectOnInit) {
        if (connectOnInit) {
            try {
                DatabaseConnection.getConnection();
            } catch (SQLException e) {
                System.err.println("Database connection warning: " + e.getMessage());
            }
        }
    }

    private Timestamp toTimestamp(LocalDate date) {
        return Timestamp.valueOf(date.atStartOfDay());
    }

    private LocalDate toLocalDate(Timestamp timestamp) {
        return timestamp.toLocalDateTime().toLocalDate();
    }

    private EnergySource createSource(int id, String type, String name,
                                      String location, double capacity) {
        if ("Solar".equalsIgnoreCase(type)) {
            return new SolarEnergy(id, name, location, capacity);
        } else if ("Wind".equalsIgnoreCase(type)) {
            return new WindEnergy(id, name, location, capacity);
        }
        throw new IllegalArgumentException("Unknown energy source type: " + type);
    }

    // 1. ENERGY SOURCE CRUD

    public EnergySource addSource(String type, String name,
                                   String location, double capacityKw)
            throws InvalidMeterReadingException {

        validateSource(type, name, location, capacityKw);
        String normalizedType = normalizeSourceType(type);

        String sql = "INSERT INTO energy_sources "
                + "(source_type, source_name, location, capacity_kw) "
                + "VALUES (?, ?, ?, ?) RETURNING id";

        try (Connection conn = DatabaseConnection.openNewConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, normalizedType);
            pstmt.setString(2, name.trim());
            pstmt.setString(3, location.trim());
            pstmt.setDouble(4, capacityKw);

            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return createSource(rs.getInt("id"), normalizedType,
                            name.trim(), location.trim(), capacityKw);
                }
            }

            throw new SQLException("Source ID was not returned.");

        } catch (SQLException | IllegalArgumentException e) {
            throw new InvalidMeterReadingException(
                    "Error adding energy source: " + e.getMessage());
        }
    }

    public void updateSource(int id, String type, String name,
                             String location, double capacityKw)
            throws InvalidMeterReadingException {

        validateSource(type, name, location, capacityKw);
        String normalizedType = normalizeSourceType(type);

        String sql = "UPDATE energy_sources SET "
                + "source_type = ?, source_name = ?, "
                + "location = ?, capacity_kw = ? WHERE id = ?";

        try (Connection conn = DatabaseConnection.openNewConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, normalizedType);
            pstmt.setString(2, name.trim());
            pstmt.setString(3, location.trim());
            pstmt.setDouble(4, capacityKw);
            pstmt.setInt(5, id);

            int rows = pstmt.executeUpdate();

            if (rows == 0) {
                throw new SQLException("Energy source not found.");
            }

        } catch (SQLException e) {
            throw new InvalidMeterReadingException(
                    "Error updating source: " + e.getMessage());
        }
    }

    // Keep Java source labels compatible with PostgreSQL's SOLAR/WIND constraint.
    private String normalizeSourceType(String type) {
        String normalized = type.trim().toUpperCase(Locale.ROOT);
        if (!normalized.equals("SOLAR") && !normalized.equals("WIND")) {
            throw new IllegalArgumentException("Unknown energy source type: " + type);
        }
        return normalized;
    }

    private void validateSource(String type, String name,
                                String location, double capacityKw)
            throws InvalidMeterReadingException {

        if (type == null ||
                (!type.trim().equalsIgnoreCase("Solar")
                && !type.trim().equalsIgnoreCase("Wind"))) {
            throw new InvalidMeterReadingException(
                    "Select either Solar or Wind.");
        }

        if (name == null || name.isBlank()
                || location == null || location.isBlank()) {
            throw new InvalidMeterReadingException(
                    "Source name and location cannot be empty.");
        }

        if (!Double.isFinite(capacityKw) || capacityKw <= 0) {
            throw new InvalidMeterReadingException(
                    "Capacity must be greater than 0 kW.");
        }
    }

    public void deleteSource(int id) {
        String sql = "DELETE FROM energy_sources WHERE id = ?";

        try (Connection conn = DatabaseConnection.openNewConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, id);
            pstmt.executeUpdate();

        } catch (SQLException e) {
            System.err.println("Error deleting source: " + e.getMessage());
        }
    }

    public List<EnergySource> getAllSources() {
        try (Connection conn = DatabaseConnection.openNewConnection()) {
            return getAllSources(conn);
        } catch (SQLException e) {
            System.err.println("Error fetching sources: " + e.getMessage());
            return new ArrayList<>();
        }
    }

    private List<EnergySource> getAllSources(Connection conn) throws SQLException {
        List<EnergySource> sources = new ArrayList<>();

        String sql = "SELECT id, source_type, source_name, "
                + "location, capacity_kw FROM energy_sources ORDER BY id";

        try (PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {

            while (rs.next()) {
                sources.add(createSource(
                        rs.getInt("id"),
                        rs.getString("source_type"),
                        rs.getString("source_name"),
                        rs.getString("location"),
                        rs.getDouble("capacity_kw")
                ));
            }
        }

        return sources;
    }

    private EnergySource findSourceById(int id) {
        String sql = "SELECT id, source_type, source_name, "
                + "location, capacity_kw FROM energy_sources WHERE id = ?";

        try (Connection conn = DatabaseConnection.openNewConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, id);

            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return createSource(
                            rs.getInt("id"),
                            rs.getString("source_type"),
                            rs.getString("source_name"),
                            rs.getString("location"),
                            rs.getDouble("capacity_kw")
                    );
                }
            }

        } catch (SQLException e) {
            System.err.println("Error finding source: " + e.getMessage());
        }

        return null;
    }

    // 2. GENERATION RECORDS

    public GenerationRecord addGeneration(EnergySource source,
                                          double rawKwh, LocalDate date)
            throws InvalidMeterReadingException {

        if (source == null) {
            throw new InvalidMeterReadingException(
                    "Please select an energy source.");
        }

        if (!Double.isFinite(rawKwh) || rawKwh <= 0) {
            throw new InvalidMeterReadingException(
                    "Generation reading must be positive.");
        }

        if (date == null) {
            throw new InvalidMeterReadingException("Date is required.");
        }

        double maximum = source.getCapacityKw() * 24.0;

        if (rawKwh > maximum) {
            throw new InvalidMeterReadingException(
                    String.format("Reading %.2f exceeds the daily capacity of %.2f kWh.",
                            rawKwh, maximum));
        }

        double netKwh = source.calculateEffectiveGeneration(rawKwh);

        String sql = "INSERT INTO generation_records "
                + "(source_id, energy_kwh, recorded_at) "
                + "VALUES (?, ?, ?) RETURNING id";

        try (Connection conn = DatabaseConnection.openNewConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, source.getId());
            pstmt.setDouble(2, rawKwh);
            pstmt.setTimestamp(3, toTimestamp(date));

            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    int id = rs.getInt("id");
                    return new GenerationRecord(id, source, rawKwh, date);
                }
            }

            throw new SQLException("Generation ID was not returned.");

        } catch (SQLException e) {
            throw new InvalidMeterReadingException(
                    "Error adding generation: " + e.getMessage());
        }
    }

    public void deleteGeneration(int id) {
        String sql = "DELETE FROM generation_records WHERE id = ?";

        try (Connection conn = DatabaseConnection.openNewConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, id);
            pstmt.executeUpdate();

        } catch (SQLException e) {
            System.err.println("Error deleting generation: " + e.getMessage());
        }
    }

    public List<GenerationRecord> getGenerationRecords() {
        try (Connection conn = DatabaseConnection.openNewConnection()) {
            return getGenerationRecords(conn);
        } catch (SQLException e) {
            System.err.println("Error fetching generation records: " + e.getMessage());
            return new ArrayList<>();
        }
    }

    private List<GenerationRecord> getGenerationRecords(Connection conn) throws SQLException {
        List<GenerationRecord> records = new ArrayList<>();

        String sql = "SELECT g.id, g.source_id, g.energy_kwh, "
                + "g.recorded_at, s.source_type, s.source_name, "
                + "s.location, s.capacity_kw "
                + "FROM generation_records g "
                + "JOIN energy_sources s ON g.source_id = s.id "
                + "ORDER BY g.recorded_at DESC";

        try (PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {

            while (rs.next()) {
                EnergySource source = createSource(
                        rs.getInt("source_id"),
                        rs.getString("source_type"),
                        rs.getString("source_name"),
                        rs.getString("location"),
                        rs.getDouble("capacity_kw")
                );

                records.add(new GenerationRecord(
                        rs.getInt("id"),
                        source,
                        rs.getDouble("energy_kwh"),
                        toLocalDate(rs.getTimestamp("recorded_at"))
                ));
            }
        }

        return records;
    }

    // 3. CONSUMPTION RECORDS

    public ConsumptionRecord addConsumption(double kwh, LocalDate date)
            throws InvalidMeterReadingException {
        return addConsumption("Main Building", kwh, date);
    }

    public ConsumptionRecord addConsumption(String buildingName,
                                            double kwh, LocalDate date)
            throws InvalidMeterReadingException {

        if (!Double.isFinite(kwh) || kwh <= 0 || kwh > 100000) {
            throw new InvalidMeterReadingException(
                    "Consumption must be between 0 and 100,000 kWh.");
        }

        if (buildingName == null || buildingName.isBlank()) {
            throw new InvalidMeterReadingException(
                    "Building name cannot be empty.");
        }

        if (date == null) {
            throw new InvalidMeterReadingException("Date is required.");
        }

        String sql = "INSERT INTO consumption_records "
                + "(building_name, energy_kwh, recorded_at) "
                + "VALUES (?, ?, ?) RETURNING id";

        try (Connection conn = DatabaseConnection.openNewConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, buildingName.trim());
            pstmt.setDouble(2, kwh);
            pstmt.setTimestamp(3, toTimestamp(date));

            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return new ConsumptionRecord(
                            rs.getInt("id"), kwh, date);
                }
            }

            throw new SQLException("Consumption ID was not returned.");

        } catch (SQLException e) {
            throw new InvalidMeterReadingException(
                    "Error adding consumption: " + e.getMessage());
        }
    }

    public void deleteConsumption(int id) {
        String sql = "DELETE FROM consumption_records WHERE id = ?";

        try (Connection conn = DatabaseConnection.openNewConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, id);
            pstmt.executeUpdate();

        } catch (SQLException e) {
            System.err.println("Error deleting consumption: " + e.getMessage());
        }
    }

    public List<ConsumptionRecord> getConsumptionRecords() {
        try (Connection conn = DatabaseConnection.openNewConnection()) {
            return getConsumptionRecords(conn);
        } catch (SQLException e) {
            System.err.println("Error fetching consumption: " + e.getMessage());
            return new ArrayList<>();
        }
    }

    private List<ConsumptionRecord> getConsumptionRecords(Connection conn) throws SQLException {
        List<ConsumptionRecord> records = new ArrayList<>();

        String sql = "SELECT id, energy_kwh, recorded_at "
                + "FROM consumption_records ORDER BY recorded_at DESC";

        try (PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {

            while (rs.next()) {
                records.add(new ConsumptionRecord(
                        rs.getInt("id"),
                        rs.getDouble("energy_kwh"),
                        toLocalDate(rs.getTimestamp("recorded_at"))
                ));
            }
        }

        return records;
    }

    // 4. MULTITHREADED DASHBOARD CALCULATIONS

    private double executeSumQuery(String sql) throws SQLException {
        try (Connection conn = DatabaseConnection.openNewConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {

            if (rs.next()) {
                return rs.getDouble("total");
            }
        }

        return 0.0;
    }

    public DashboardStats computeStatsConcurrently()
            throws ExecutionException, InterruptedException {

        String totalGenSql =
                "SELECT COALESCE(SUM("
                + "CASE "
                + "WHEN UPPER(s.source_type) = 'SOLAR' THEN g.energy_kwh * 0.92 "
                + "WHEN UPPER(s.source_type) = 'WIND' THEN g.energy_kwh * 0.88 "
                + "ELSE 0 END), 0) AS total "
                + "FROM generation_records g "
                + "JOIN energy_sources s ON g.source_id = s.id";

        String totalConSql =
                "SELECT COALESCE(SUM(energy_kwh), 0) AS total "
                + "FROM consumption_records";

        String solarSql =
                "SELECT COALESCE(SUM(g.energy_kwh * 0.92), 0) AS total "
                + "FROM generation_records g "
                + "JOIN energy_sources s ON g.source_id = s.id "
                + "WHERE UPPER(s.source_type) = 'SOLAR'";

        String windSql =
                "SELECT COALESCE(SUM(g.energy_kwh * 0.88), 0) AS total "
                + "FROM generation_records g "
                + "JOIN energy_sources s ON g.source_id = s.id "
                + "WHERE UPPER(s.source_type) = 'WIND'";

        Future<Double> fGen =
                executor.submit(() -> executeSumQuery(totalGenSql));

        Future<Double> fCon =
                executor.submit(() -> executeSumQuery(totalConSql));

        Future<Double> fSolar =
                executor.submit(() -> executeSumQuery(solarSql));

        Future<Double> fWind =
                executor.submit(() -> executeSumQuery(windSql));

        int sourceCount = getAllSources().size();

        return new DashboardStats(
                fGen.get(),
                fCon.get(),
                fSolar.get(),
                fWind.get(),
                sourceCount
        );
    }

    /** Fetches all GUI data over a single JDBC connection to minimize TLS handshakes. */
    public DashboardSnapshot loadDashboardSnapshot() throws SQLException {
        try (Connection conn = DatabaseConnection.openNewConnection()) {
            List<EnergySource> sources = getAllSources(conn);
            List<GenerationRecord> generations = getGenerationRecords(conn);
            List<ConsumptionRecord> consumptions = getConsumptionRecords(conn);

            double solarTotal = 0.0;
            double windTotal = 0.0;
            for (GenerationRecord g : generations) {
                if (g.getSource() instanceof SolarEnergy) {
                    solarTotal += g.getNetKwh();
                } else {
                    windTotal += g.getNetKwh();
                }
            }
            double totalConsumed = 0.0;
            for (ConsumptionRecord c : consumptions) {
                totalConsumed += c.getKwh();
            }

            DashboardStats stats = new DashboardStats(
                    solarTotal + windTotal,
                    totalConsumed,
                    solarTotal,
                    windTotal,
                    sources.size()
            );
            return new DashboardSnapshot(sources, generations, consumptions, stats);
        }
    }

    // 5. GROUPED GENERATION DATA

    public Map<String, Double> getGroupedGeneration(String period) {
        return groupGeneration(getGenerationRecords(), period);
    }

    public static Map<String, Double> groupGeneration(
            List<GenerationRecord> records, String period) {
        Map<String, Double> map = new TreeMap<>();
        if (records == null) return map;

        for (GenerationRecord record : records) {
            LocalDate date = record.getDate();
            String key;

            if ("Weekly".equals(period)) {
                int week = (date.getDayOfMonth() - 1) / 7 + 1;
                key = date.getMonth().toString().substring(0, 3)
                        + " W" + week;

            } else if ("Monthly".equals(period)) {
                key = YearMonth.from(date).toString();

            } else {
                key = date.toString().substring(5);
            }

            map.merge(key, record.getNetKwh(), Double::sum);
        }

        return map;
    }

    // 6. SHUTDOWN

    public void shutdown() {
        executor.shutdown();
        DatabaseConnection.closeConnection();
    }
}
