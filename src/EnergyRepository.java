import java.sql.*;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

/**
 * DashboardStats — A simple container that holds the 4 KPI numbers
 * computed concurrently by the multithreaded method below.
 */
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

/**
 * EnergyRepository — The DATA ACCESS LAYER (DAO).
 *
 * BEFORE (teammate's version):
 *   - Data was stored in ArrayList (in-memory, lost on restart).
 *
 * AFTER (your JDBC version):
 *   - Data is stored in Supabase PostgreSQL (persistent, survives restarts).
 *   - Every method uses PreparedStatement to run SQL queries.
 *
 * KEY JDBC CONCEPTS USED:
 *   1. Connection          — the open link to the database
 *   2. PreparedStatement   — a pre-compiled SQL query with ? placeholders
 *                            (prevents SQL injection attacks)
 *   3. ResultSet           — the rows returned by a SELECT query
 *   4. executeUpdate()     — for INSERT, UPDATE, DELETE (returns row count)
 *   5. executeQuery()      — for SELECT (returns a ResultSet)
 *   6. RETURN_GENERATED_KEYS — tells PostgreSQL to send back the auto-generated id
 *
 * MULTITHREADING:
 *   - ExecutorService with 4 threads runs dashboard calculations in parallel.
 *   - Each Callable submits its own SQL query concurrently.
 */
class EnergyRepository {

    // Thread pool for concurrent dashboard stat computation
    private final ExecutorService executor = Executors.newFixedThreadPool(4);

    public EnergyRepository() {
        // Verify the database connection works on startup
        try {
            DatabaseConnection.getConnection();
        } catch (SQLException e) {
            System.err.println("⚠ Could not connect to database: " + e.getMessage());
            System.err.println("  The app will keep trying when you perform operations.");
        }
    }

    // =====================================================================
    //  1. ENERGY SOURCE CRUD (Create, Read, Update, Delete)
    // =====================================================================

    /**
     * INSERT a new energy source into the database.
     *
     * SQL: INSERT INTO energy_sources (type, name, location, capacity_kw)
     *      VALUES (?, ?, ?, ?)
     *      RETURNING id;
     *
     * The ? marks are "parameter placeholders" — we fill them with
     * setString() and setDouble(). This is called a PreparedStatement
     * and it protects against SQL injection.
     *
     * RETURNING id tells PostgreSQL to send back the auto-generated id
     * so we can create the Java object with the correct id.
     */
    public EnergySource addSource(String type, String name, String location, double capacityKw)
            throws InvalidMeterReadingException {

        // ── Validation (same as before) ──
        if (name == null || name.isBlank() || location == null || location.isBlank()) {
            throw new InvalidMeterReadingException("Source name and location cannot be empty.");
        }
        if (capacityKw <= 0) {
            throw new InvalidMeterReadingException("Generation capacity must be greater than 0 kW.");
        }

        String sql = "INSERT INTO energy_sources (type, name, location, capacity_kw) "
                   + "VALUES (?, ?, ?, ?) RETURNING id";

        try {
            Connection conn = DatabaseConnection.getConnection();
            PreparedStatement pstmt = conn.prepareStatement(sql);

            // Fill in the ? placeholders (index starts at 1, not 0)
            pstmt.setString(1, type.equalsIgnoreCase("Solar") ? "Solar" : "Wind");
            pstmt.setString(2, name.trim());
            pstmt.setString(3, location.trim());
            pstmt.setDouble(4, capacityKw);

            // Execute and read back the generated id
            ResultSet rs = pstmt.executeQuery();
            rs.next();  // move cursor to the first (and only) row
            int generatedId = rs.getInt("id");

            // Create the Java object using inheritance (polymorphism)
            EnergySource src = type.equalsIgnoreCase("Solar")
                    ? new SolarEnergy(generatedId, name.trim(), location.trim(), capacityKw)
                    : new WindEnergy(generatedId, name.trim(), location.trim(), capacityKw);

            rs.close();
            pstmt.close();
            return src;

        } catch (SQLException e) {
            throw new InvalidMeterReadingException("Database error adding source: " + e.getMessage());
        }
    }

    /**
     * UPDATE an existing energy source by its id.
     *
     * SQL: UPDATE energy_sources
     *      SET type = ?, name = ?, location = ?, capacity_kw = ?
     *      WHERE id = ?
     */
    public void updateSource(int id, String type, String name, String location, double capacityKw)
            throws InvalidMeterReadingException {

        if (name == null || name.isBlank() || location == null || location.isBlank()) {
            throw new InvalidMeterReadingException("Source name and location cannot be empty.");
        }
        if (capacityKw <= 0) {
            throw new InvalidMeterReadingException("Capacity must be > 0 kW.");
        }

        String sql = "UPDATE energy_sources SET type = ?, name = ?, location = ?, capacity_kw = ? "
                   + "WHERE id = ?";

        try {
            Connection conn = DatabaseConnection.getConnection();
            PreparedStatement pstmt = conn.prepareStatement(sql);
            pstmt.setString(1, type.equalsIgnoreCase("Solar") ? "Solar" : "Wind");
            pstmt.setString(2, name.trim());
            pstmt.setString(3, location.trim());
            pstmt.setDouble(4, capacityKw);
            pstmt.setInt(5, id);  // the WHERE clause parameter

            pstmt.executeUpdate();  // executeUpdate for INSERT/UPDATE/DELETE
            pstmt.close();

        } catch (SQLException e) {
            throw new InvalidMeterReadingException("Database error updating source: " + e.getMessage());
        }
    }

    /**
     * DELETE a source by id.
     * Because of ON DELETE CASCADE in the schema, all related
     * generation_records are automatically deleted by PostgreSQL.
     */
    public void deleteSource(int id) {
        String sql = "DELETE FROM energy_sources WHERE id = ?";

        try {
            Connection conn = DatabaseConnection.getConnection();
            PreparedStatement pstmt = conn.prepareStatement(sql);
            pstmt.setInt(1, id);
            pstmt.executeUpdate();
            pstmt.close();
        } catch (SQLException e) {
            System.err.println("Error deleting source: " + e.getMessage());
        }
    }

    /**
     * SELECT all energy sources from the database.
     *
     * SQL: SELECT id, type, name, location, capacity_kw FROM energy_sources
     *      ORDER BY id
     *
     * ResultSet works like a cursor — you call rs.next() to move to each
     * row, then rs.getString("column"), rs.getDouble("column") etc.
     * to read the values.
     */
    public List<EnergySource> getAllSources() {
        List<EnergySource> sources = new ArrayList<>();
        String sql = "SELECT id, type, name, location, capacity_kw FROM energy_sources ORDER BY id";

        try {
            Connection conn = DatabaseConnection.getConnection();
            PreparedStatement pstmt = conn.prepareStatement(sql);
            ResultSet rs = pstmt.executeQuery();

            // Loop through every row in the result
            while (rs.next()) {
                int id = rs.getInt("id");
                String type = rs.getString("type");
                String name = rs.getString("name");
                String location = rs.getString("location");
                double capacityKw = rs.getDouble("capacity_kw");

                // Runtime polymorphism: create the right subclass based on type
                EnergySource src = type.equalsIgnoreCase("Solar")
                        ? new SolarEnergy(id, name, location, capacityKw)
                        : new WindEnergy(id, name, location, capacityKw);
                sources.add(src);
            }

            rs.close();
            pstmt.close();
        } catch (SQLException e) {
            System.err.println("Error fetching sources: " + e.getMessage());
        }
        return sources;
    }

    /**
     * Helper — find one source by id (used internally for generation records).
     */
    private EnergySource findSourceById(int id) {
        String sql = "SELECT id, type, name, location, capacity_kw FROM energy_sources WHERE id = ?";

        try {
            Connection conn = DatabaseConnection.getConnection();
            PreparedStatement pstmt = conn.prepareStatement(sql);
            pstmt.setInt(1, id);
            ResultSet rs = pstmt.executeQuery();

            if (rs.next()) {
                String type = rs.getString("type");
                EnergySource src = type.equalsIgnoreCase("Solar")
                        ? new SolarEnergy(rs.getInt("id"), rs.getString("name"),
                                          rs.getString("location"), rs.getDouble("capacity_kw"))
                        : new WindEnergy(rs.getInt("id"), rs.getString("name"),
                                         rs.getString("location"), rs.getDouble("capacity_kw"));
                rs.close();
                pstmt.close();
                return src;
            }
            rs.close();
            pstmt.close();
        } catch (SQLException e) {
            System.err.println("Error finding source: " + e.getMessage());
        }
        return null;
    }

    // =====================================================================
    //  2. GENERATION RECORDS
    // =====================================================================

    /**
     * INSERT a new generation record.
     *
     * The net_kwh is calculated using runtime polymorphism:
     *   - SolarEnergy.calculateEffectiveGeneration() applies 92% inverter efficiency
     *   - WindEnergy.calculateEffectiveGeneration()  applies 88% turbine efficiency
     * This is "Runtime Polymorphism" — the same method name behaves differently
     * based on the actual object type. The DB stores the RESULT of that calculation.
     */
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

        // Polymorphic call — SolarEnergy vs WindEnergy apply different efficiencies
        double netKwh = source.calculateEffectiveGeneration(rawKwh);

        String sql = "INSERT INTO generation_records (source_id, raw_kwh, net_kwh, record_date) "
                   + "VALUES (?, ?, ?, ?) RETURNING id";

        try {
            Connection conn = DatabaseConnection.getConnection();
            PreparedStatement pstmt = conn.prepareStatement(sql);
            pstmt.setInt(1, source.getId());
            pstmt.setDouble(2, rawKwh);
            pstmt.setDouble(3, netKwh);
            pstmt.setDate(4, Date.valueOf(date));  // Convert LocalDate → java.sql.Date

            ResultSet rs = pstmt.executeQuery();
            rs.next();
            int generatedId = rs.getInt("id");

            GenerationRecord rec = new GenerationRecord(generatedId, source, rawKwh, date);
            rs.close();
            pstmt.close();
            return rec;

        } catch (SQLException e) {
            throw new InvalidMeterReadingException("Database error: " + e.getMessage());
        }
    }

    /**
     * DELETE a generation record by id.
     */
    public void deleteGeneration(int id) {
        String sql = "DELETE FROM generation_records WHERE id = ?";

        try {
            Connection conn = DatabaseConnection.getConnection();
            PreparedStatement pstmt = conn.prepareStatement(sql);
            pstmt.setInt(1, id);
            pstmt.executeUpdate();
            pstmt.close();
        } catch (SQLException e) {
            System.err.println("Error deleting generation record: " + e.getMessage());
        }
    }

    /**
     * SELECT all generation records, joined with their energy source.
     *
     * SQL uses a JOIN — it combines data from two tables in one query:
     *   generation_records (g) + energy_sources (s)
     *   linked by g.source_id = s.id
     *
     * This avoids the "N+1 query problem" (fetching source separately
     * for each record would be very slow).
     */
    public List<GenerationRecord> getGenerationRecords() {
        List<GenerationRecord> records = new ArrayList<>();
        String sql = "SELECT g.id, g.source_id, g.raw_kwh, g.net_kwh, g.record_date, "
                   + "       s.type, s.name, s.location, s.capacity_kw "
                   + "FROM generation_records g "
                   + "JOIN energy_sources s ON g.source_id = s.id "
                   + "ORDER BY g.record_date DESC";

        try {
            Connection conn = DatabaseConnection.getConnection();
            PreparedStatement pstmt = conn.prepareStatement(sql);
            ResultSet rs = pstmt.executeQuery();

            while (rs.next()) {
                // Reconstruct the EnergySource object from the joined columns
                String type = rs.getString("type");
                EnergySource src = type.equalsIgnoreCase("Solar")
                        ? new SolarEnergy(rs.getInt("source_id"), rs.getString("name"),
                                          rs.getString("location"), rs.getDouble("capacity_kw"))
                        : new WindEnergy(rs.getInt("source_id"), rs.getString("name"),
                                         rs.getString("location"), rs.getDouble("capacity_kw"));

                GenerationRecord rec = new GenerationRecord(
                        rs.getInt("id"), src, rs.getDouble("raw_kwh"),
                        rs.getDate("record_date").toLocalDate());  // java.sql.Date → LocalDate
                records.add(rec);
            }

            rs.close();
            pstmt.close();
        } catch (SQLException e) {
            System.err.println("Error fetching generation records: " + e.getMessage());
        }
        return records;
    }

    // =====================================================================
    //  3. CONSUMPTION RECORDS
    // =====================================================================

    /**
     * INSERT a new consumption record.
     */
    public ConsumptionRecord addConsumption(double kwh, LocalDate date)
            throws InvalidMeterReadingException {

        if (kwh <= 0 || kwh > 100000) {
            throw new InvalidMeterReadingException("Consumption reading must be between 0.1 and 100,000 kWh.");
        }

        String sql = "INSERT INTO consumption_records (kwh, record_date) "
                   + "VALUES (?, ?) RETURNING id";

        try {
            Connection conn = DatabaseConnection.getConnection();
            PreparedStatement pstmt = conn.prepareStatement(sql);
            pstmt.setDouble(1, kwh);
            pstmt.setDate(2, Date.valueOf(date));

            ResultSet rs = pstmt.executeQuery();
            rs.next();
            int generatedId = rs.getInt("id");

            ConsumptionRecord rec = new ConsumptionRecord(generatedId, kwh, date);
            rs.close();
            pstmt.close();
            return rec;

        } catch (SQLException e) {
            throw new InvalidMeterReadingException("Database error: " + e.getMessage());
        }
    }

    /**
     * DELETE a consumption record by id.
     */
    public void deleteConsumption(int id) {
        String sql = "DELETE FROM consumption_records WHERE id = ?";

        try {
            Connection conn = DatabaseConnection.getConnection();
            PreparedStatement pstmt = conn.prepareStatement(sql);
            pstmt.setInt(1, id);
            pstmt.executeUpdate();
            pstmt.close();
        } catch (SQLException e) {
            System.err.println("Error deleting consumption record: " + e.getMessage());
        }
    }

    /**
     * SELECT all consumption records ordered by date descending.
     */
    public List<ConsumptionRecord> getConsumptionRecords() {
        List<ConsumptionRecord> records = new ArrayList<>();
        String sql = "SELECT id, kwh, record_date FROM consumption_records ORDER BY record_date DESC";

        try {
            Connection conn = DatabaseConnection.getConnection();
            PreparedStatement pstmt = conn.prepareStatement(sql);
            ResultSet rs = pstmt.executeQuery();

            while (rs.next()) {
                records.add(new ConsumptionRecord(
                        rs.getInt("id"),
                        rs.getDouble("kwh"),
                        rs.getDate("record_date").toLocalDate()));
            }

            rs.close();
            pstmt.close();
        } catch (SQLException e) {
            System.err.println("Error fetching consumption records: " + e.getMessage());
        }
        return records;
    }

    // =====================================================================
    //  4. MULTITHREADED CONCURRENT DASHBOARD STATS
    // =====================================================================

    /**
     * Computes 4 dashboard metrics IN PARALLEL using the ExecutorService.
     *
     * Each Callable runs its own SQL query on a separate thread:
     *   Thread 1: SUM of all generation net_kwh
     *   Thread 2: SUM of all consumption kwh
     *   Thread 3: SUM of generation WHERE type = 'Solar'
     *   Thread 4: SUM of generation WHERE type = 'Wind'
     *
     * Future.get() blocks until the thread finishes and returns its result.
     * This is faster than running 4 queries one after another (sequential).
     *
     * IMPORTANT: Each thread gets its own PreparedStatement.
     * They share the same Connection (which is thread-safe in JDBC).
     */
    public DashboardStats computeStatsConcurrently() throws ExecutionException, InterruptedException {

        // Task 1: Total generation (SUM of net_kwh from generation_records)
        Callable<Double> totalGenTask = () -> {
            String sql = "SELECT COALESCE(SUM(net_kwh), 0) AS total FROM generation_records";
            try {
                Connection conn = DatabaseConnection.getConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql);
                ResultSet rs = pstmt.executeQuery();
                rs.next();
                double result = rs.getDouble("total");
                rs.close();
                pstmt.close();
                return result;
            } catch (SQLException e) {
                return 0.0;
            }
        };

        // Task 2: Total consumption
        Callable<Double> totalConTask = () -> {
            String sql = "SELECT COALESCE(SUM(kwh), 0) AS total FROM consumption_records";
            try {
                Connection conn = DatabaseConnection.getConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql);
                ResultSet rs = pstmt.executeQuery();
                rs.next();
                double result = rs.getDouble("total");
                rs.close();
                pstmt.close();
                return result;
            } catch (SQLException e) {
                return 0.0;
            }
        };

        // Task 3: Solar-only generation (JOIN with energy_sources to filter by type)
        Callable<Double> solarTask = () -> {
            String sql = "SELECT COALESCE(SUM(g.net_kwh), 0) AS total "
                       + "FROM generation_records g "
                       + "JOIN energy_sources s ON g.source_id = s.id "
                       + "WHERE s.type = 'Solar'";
            try {
                Connection conn = DatabaseConnection.getConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql);
                ResultSet rs = pstmt.executeQuery();
                rs.next();
                double result = rs.getDouble("total");
                rs.close();
                pstmt.close();
                return result;
            } catch (SQLException e) {
                return 0.0;
            }
        };

        // Task 4: Wind-only generation
        Callable<Double> windTask = () -> {
            String sql = "SELECT COALESCE(SUM(g.net_kwh), 0) AS total "
                       + "FROM generation_records g "
                       + "JOIN energy_sources s ON g.source_id = s.id "
                       + "WHERE s.type = 'Wind'";
            try {
                Connection conn = DatabaseConnection.getConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql);
                ResultSet rs = pstmt.executeQuery();
                rs.next();
                double result = rs.getDouble("total");
                rs.close();
                pstmt.close();
                return result;
            } catch (SQLException e) {
                return 0.0;
            }
        };

        // Submit all 4 tasks to the thread pool (they run concurrently)
        Future<Double> fGen   = executor.submit(totalGenTask);
        Future<Double> fCon   = executor.submit(totalConTask);
        Future<Double> fSolar = executor.submit(solarTask);
        Future<Double> fWind  = executor.submit(windTask);

        // Count sources (simple query, run on main thread)
        int sourceCount = getAllSources().size();

        // .get() blocks until each Future has a result
        return new DashboardStats(fGen.get(), fCon.get(), fSolar.get(), fWind.get(), sourceCount);
    }

    // =====================================================================
    //  5. GROUPED GENERATION DATA (for bar charts)
    // =====================================================================

    /**
     * Groups generation data by Daily, Weekly, or Monthly for the trend chart.
     * Fetches from DB then groups in Java (same logic as before).
     */
    public Map<String, Double> getGroupedGeneration(String period) {
        Map<String, Double> map = new TreeMap<>();
        List<GenerationRecord> records = getGenerationRecords();

        for (GenerationRecord r : records) {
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

    // =====================================================================
    //  6. SHUTDOWN
    // =====================================================================

    /**
     * Shuts down the thread pool and closes the database connection.
     * Called when the application window is closed.
     */
    public void shutdown() {
        executor.shutdown();
        DatabaseConnection.closeConnection();
    }
}
