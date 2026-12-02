import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.print.PrinterException;
import java.io.*;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;

public class EnergyMonitorGUI extends JFrame {
    private final EnergyRepository repo = new EnergyRepository();
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel contentPanel = new JPanel(cardLayout);

    // Theme Colors
    private static final Color SIDEBAR_BG = new Color(15, 23, 42);
    private static final Color ACCENT_GREEN = new Color(16, 185, 129);
    private static final Color ACCENT_AMBER = new Color(245, 158, 11);
    private static final Color ACCENT_BLUE = new Color(59, 130, 246);
    private static final Color BG_LIGHT = new Color(241, 245, 249);

    // Sidebar tariff label
    private JLabel lblSidebarTariff;

    // Dashboard components
    private JLabel lblTotalGen, lblTotalCon, lblExcess, lblSourceCount;
    private PieChartPanel solarWindPie;
    private BarChartPanel genTrendChart;
    private DefaultTableModel recentActivityModel;
    private String selectedPeriod = "Daily";

    // Sources components
    private DefaultTableModel sourceTableModel;
    private JTextField txtSrcName, txtSrcLoc, txtSrcCap;
    private JComboBox<String> cmbSrcType;
    private Integer editingSourceId = null;
    private JButton btnSaveSource;

    // Generation components
    private JComboBox<EnergySource> cmbGenSource;
    private JTextField txtGenKwh, txtGenDate;
    private DefaultTableModel genTableModel;
    private JLabel lblGenStats;

    // Consumption components
    private JTextField txtConKwh, txtConDate;
    private DefaultTableModel conTableModel;
    private JLabel lblConStats;

    // Analytics components
    private DualBarChartPanel genVsConChart;
    private DualBarChartPanel solarVsWindAnalyticsChart;
    private JLabel lblAnalyticsSummary;

    // Reports components
    private JTextField txtReportMonth;
    private JTextArea reportArea;

    public EnergyMonitorGUI() {
        setTitle("Renewable Energy Monitoring & Management System");
        setSize(1240, 790);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());

        add(buildSidebar(), BorderLayout.WEST);

        contentPanel.setBackground(BG_LIGHT);
        contentPanel.add(buildDashboardView(), "Dashboard");
        contentPanel.add(buildSourcesView(), "Sources");
        contentPanel.add(buildGenerationView(), "Generation");
        contentPanel.add(buildConsumptionView(), "Consumption");
        contentPanel.add(buildAnalyticsView(), "Analytics");
        contentPanel.add(buildReportsView(), "Reports");

        add(contentPanel, BorderLayout.CENTER);
        refreshAllViews();
    }

    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel();
        sidebar.setPreferredSize(new Dimension(240, 0));
        sidebar.setBackground(SIDEBAR_BG);
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
        sidebar.setBorder(new EmptyBorder(20, 15, 20, 15));

        JLabel title = new JLabel("Renewable EMS");
        title.setForeground(Color.WHITE);
        title.setFont(new Font("SansSerif", Font.BOLD, 20));
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        sidebar.add(title);
        sidebar.add(Box.createVerticalStrut(6));

        lblSidebarTariff = new JLabel("Tariff: ₹" + EnergySource.TARIFF_RATE + "/kWh");
        lblSidebarTariff.setForeground(ACCENT_GREEN);
        lblSidebarTariff.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblSidebarTariff.setAlignmentX(Component.LEFT_ALIGNMENT);
        sidebar.add(lblSidebarTariff);
        sidebar.add(Box.createVerticalStrut(8));

        // Live static tariff editor
        JPanel tariffBox = new JPanel(new BorderLayout(5, 0));
        tariffBox.setMaximumSize(new Dimension(210, 28));
        tariffBox.setAlignmentX(Component.LEFT_ALIGNMENT);
        tariffBox.setOpaque(false);
        JTextField txtTariff = new JTextField(String.valueOf(EnergySource.TARIFF_RATE));
        JButton btnSetTariff = new JButton("Set ₹");
        btnSetTariff.addActionListener(e -> {
            try {
                double rate = Double.parseDouble(txtTariff.getText().trim());
                if (rate <= 0) throw new NumberFormatException();
                EnergySource.TARIFF_RATE = rate;
                lblSidebarTariff.setText("Tariff: ₹" + EnergySource.TARIFF_RATE + "/kWh");
                refreshAllViews();
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "Enter a valid positive tariff rate.");
            }
        });
        tariffBox.add(txtTariff, BorderLayout.CENTER);
        tariffBox.add(btnSetTariff, BorderLayout.EAST);
        sidebar.add(tariffBox);
        sidebar.add(Box.createVerticalStrut(22));

        String[][] navItems = {
            {"Dashboard", "1. Dashboard"},
            {"Sources", "2. Energy Sources"},
            {"Generation", "3. Energy Generation"},
            {"Consumption", "4. Energy Consumption"},
            {"Analytics", "5. Energy Analytics"},
            {"Reports", "6. Monthly Reports"}
        };

        for (String[] item : navItems) {
            JButton btn = new JButton(item[1]);
            btn.setMaximumSize(new Dimension(210, 42));
            btn.setAlignmentX(Component.LEFT_ALIGNMENT);
            btn.setFocusPainted(false);
            btn.setHorizontalAlignment(SwingConstants.LEFT);
            btn.setBackground(new Color(30, 41, 59));
            btn.setForeground(Color.WHITE);
            btn.setFont(new Font("SansSerif", Font.BOLD, 13));
            btn.setBorder(new EmptyBorder(8, 14, 8, 14));
            btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
            btn.addActionListener(e -> {
                cardLayout.show(contentPanel, item[0]);
                refreshAllViews();
            });
            sidebar.add(btn);
            sidebar.add(Box.createVerticalStrut(8));
        }
        return sidebar;
    }

    // ==================== 1. DASHBOARD ====================
    private JPanel buildDashboardView() {
        JPanel panel = new JPanel(new BorderLayout(15, 15));
        panel.setBackground(BG_LIGHT);
        panel.setBorder(new EmptyBorder(20, 20, 20, 20));

        JPanel kpiGrid = new JPanel(new GridLayout(1, 4, 15, 0));
        kpiGrid.setOpaque(false);
        lblTotalGen = createKpiValueLabel(ACCENT_GREEN);
        lblTotalCon = createKpiValueLabel(ACCENT_AMBER);
        lblExcess = createKpiValueLabel(ACCENT_BLUE);
        lblSourceCount = createKpiValueLabel(new Color(139, 92, 246));

        kpiGrid.add(wrapKpiCard("Total Energy Generated", lblTotalGen));
        kpiGrid.add(wrapKpiCard("Total Energy Consumed", lblTotalCon));
        kpiGrid.add(wrapKpiCard("Energy Balance", lblExcess));
        kpiGrid.add(wrapKpiCard("Registered Sources", lblSourceCount));
        panel.add(kpiGrid, BorderLayout.NORTH);

        JPanel chartsRow = new JPanel(new GridLayout(1, 2, 15, 0));
        chartsRow.setOpaque(false);

        solarWindPie = new PieChartPanel();
        JPanel pieCard = wrapCard("Solar vs. Wind Energy Comparison", solarWindPie, null);

        genTrendChart = new BarChartPanel(ACCENT_GREEN);
        JPanel periodToolbar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
        periodToolbar.setOpaque(false);
        for (String p : new String[]{"Daily", "Weekly", "Monthly"}) {
            JButton b = new JButton(p);
            b.addActionListener(e -> {
                selectedPeriod = p;
                genTrendChart.setData(repo.getGroupedGeneration(selectedPeriod));
            });
            periodToolbar.add(b);
        }
        JPanel barCard = wrapCard("Energy Generation Trends", genTrendChart, periodToolbar);

        chartsRow.add(pieCard);
        chartsRow.add(barCard);
        panel.add(chartsRow, BorderLayout.CENTER);

        recentActivityModel = new DefaultTableModel(
                new String[]{"Date", "Activity Type", "Source / Detail", "Energy (kWh)"}, 0);
        JTable recentTable = new JTable(recentActivityModel);
        recentTable.setRowHeight(26);
        JScrollPane scroll = new JScrollPane(recentTable);
        scroll.setPreferredSize(new Dimension(0, 175));
        panel.add(wrapCard("Recent Energy Activity", scroll, null), BorderLayout.SOUTH);

        return panel;
    }

    // ==================== 2. ENERGY SOURCE MANAGEMENT ====================
    private JPanel buildSourcesView() {
        JPanel panel = new JPanel(new BorderLayout(15, 15));
        panel.setBackground(BG_LIGHT);
        panel.setBorder(new EmptyBorder(20, 20, 20, 20));

        JPanel form = new JPanel(new GridLayout(2, 5, 10, 8));
        form.setOpaque(false);
        cmbSrcType = new JComboBox<>(new String[]{"Solar", "Wind"});
        txtSrcName = new JTextField();
        txtSrcLoc = new JTextField();
        txtSrcCap = new JTextField();
        btnSaveSource = new JButton("Add Energy Source");
        btnSaveSource.setBackground(ACCENT_GREEN);
        btnSaveSource.setForeground(Color.WHITE);

        form.add(new JLabel("Source Type:"));
        form.add(new JLabel("Source Name:"));
        form.add(new JLabel("Location:"));
        form.add(new JLabel("Capacity (kW):"));
        form.add(new JLabel("Action:"));

        form.add(cmbSrcType);
        form.add(txtSrcName);
        form.add(txtSrcLoc);
        form.add(txtSrcCap);
        form.add(btnSaveSource);

        btnSaveSource.addActionListener(e -> handleSaveSource());
        panel.add(wrapCard("Add / Edit Energy Source", form, null), BorderLayout.NORTH);

        sourceTableModel = new DefaultTableModel(
                new String[]{"ID", "Type", "Name", "Location", "Capacity (kW)"}, 0) {
            @Override
            public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable table = new JTable(sourceTableModel);
        table.setRowHeight(28);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        actions.setOpaque(false);
        JButton btnEdit = new JButton("Edit Selected");
        JButton btnDelete = new JButton("Delete Selected");
        btnDelete.setForeground(Color.RED);

        btnEdit.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row == -1) {
                JOptionPane.showMessageDialog(this, "Select a source row first.");
                return;
            }
            editingSourceId = (int) sourceTableModel.getValueAt(row, 0);
            cmbSrcType.setSelectedItem(sourceTableModel.getValueAt(row, 1));
            txtSrcName.setText(sourceTableModel.getValueAt(row, 2).toString());
            txtSrcLoc.setText(sourceTableModel.getValueAt(row, 3).toString());
            txtSrcCap.setText(sourceTableModel.getValueAt(row, 4).toString());
            btnSaveSource.setText("Update Source #" + editingSourceId);
        });

        btnDelete.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row == -1) {
                JOptionPane.showMessageDialog(this, "Select a source row first.");
                return;
            }
            int id = (int) sourceTableModel.getValueAt(row, 0);
            repo.deleteSource(id);
            refreshAllViews();
        });

        actions.add(btnEdit);
        actions.add(btnDelete);
        panel.add(wrapCard("Registered Energy Sources", new JScrollPane(table), actions), BorderLayout.CENTER);
        return panel;
    }

    private void handleSaveSource() {
        try {
            String type = (String) cmbSrcType.getSelectedItem();
            String name = txtSrcName.getText();
            String loc = txtSrcLoc.getText();
            double cap = Double.parseDouble(txtSrcCap.getText().trim());

            if (editingSourceId == null) {
                repo.addSource(type, name, loc, cap);
            } else {
                repo.updateSource(editingSourceId, type, name, loc, cap);
                editingSourceId = null;
                btnSaveSource.setText("Add Energy Source");
            }
            txtSrcName.setText("");
            txtSrcLoc.setText("");
            txtSrcCap.setText("");
            refreshAllViews();
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Enter a valid numeric capacity.", "Input Error", JOptionPane.ERROR_MESSAGE);
        } catch (InvalidMeterReadingException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Validation Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    // ==================== 3. ENERGY GENERATION ====================
    private JPanel buildGenerationView() {
        JPanel panel = new JPanel(new BorderLayout(15, 15));
        panel.setBackground(BG_LIGHT);
        panel.setBorder(new EmptyBorder(20, 20, 20, 20));

        JPanel form = new JPanel(new GridLayout(2, 4, 10, 8));
        form.setOpaque(false);
        cmbGenSource = new JComboBox<>();
        txtGenKwh = new JTextField();
        txtGenDate = new JTextField(LocalDate.now().toString());
        JButton btnSubmit = new JButton("Submit Generation Record");
        btnSubmit.setBackground(ACCENT_GREEN);
        btnSubmit.setForeground(Color.WHITE);

        form.add(new JLabel("Select Energy Source:"));
        form.add(new JLabel("Raw Meter Reading (kWh):"));
        form.add(new JLabel("Generation Date (YYYY-MM-DD):"));
        form.add(new JLabel("Action:"));
        form.add(cmbGenSource);
        form.add(txtGenKwh);
        form.add(txtGenDate);
        form.add(btnSubmit);

        btnSubmit.addActionListener(e -> {
            try {
                EnergySource src = (EnergySource) cmbGenSource.getSelectedItem();
                double kwh = Double.parseDouble(txtGenKwh.getText().trim());
                LocalDate date = LocalDate.parse(txtGenDate.getText().trim());
                repo.addGeneration(src, kwh, date);
                txtGenKwh.setText("");
                refreshAllViews();
            } catch (InvalidMeterReadingException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Invalid Meter Reading", JOptionPane.ERROR_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Check kWh number and YYYY-MM-DD date format.", "Input Error", JOptionPane.ERROR_MESSAGE);
            }
        });

        panel.add(wrapCard("Log Energy Generation", form, null), BorderLayout.NORTH);

        genTableModel = new DefaultTableModel(
                new String[]{"ID", "Date", "Source Name", "Type", "Raw Meter (kWh)", "Net Grid Output (kWh)"}, 0) {
            @Override
            public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable table = new JTable(genTableModel);
        table.setRowHeight(26);

        lblGenStats = new JLabel("Stats loading...");
        lblGenStats.setFont(new Font("SansSerif", Font.BOLD, 12));
        JButton btnDeleteGen = new JButton("Delete Selected");
        btnDeleteGen.setForeground(Color.RED);
        btnDeleteGen.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row == -1) {
                JOptionPane.showMessageDialog(this, "Select a generation record first.");
                return;
            }
            repo.deleteGeneration((int) genTableModel.getValueAt(row, 0));
            refreshAllViews();
        });

        JPanel genHeaderRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        genHeaderRight.setOpaque(false);
        genHeaderRight.add(lblGenStats);
        genHeaderRight.add(btnDeleteGen);

        panel.add(wrapCard("Generation History & Polymorphic Output", new JScrollPane(table), genHeaderRight), BorderLayout.CENTER);
        return panel;
    }

    // ==================== 4. ENERGY CONSUMPTION ====================
    private JPanel buildConsumptionView() {
        JPanel panel = new JPanel(new BorderLayout(15, 15));
        panel.setBackground(BG_LIGHT);
        panel.setBorder(new EmptyBorder(20, 20, 20, 20));

        JPanel form = new JPanel(new GridLayout(2, 3, 12, 8));
        form.setOpaque(false);
        txtConDate = new JTextField(LocalDate.now().toString());
        txtConKwh = new JTextField();
        JButton btnSubmit = new JButton("Log Consumption");
        btnSubmit.setBackground(ACCENT_AMBER);
        btnSubmit.setForeground(Color.WHITE);

        form.add(new JLabel("Date (YYYY-MM-DD):"));
        form.add(new JLabel("Consumption Amount (kWh):"));
        form.add(new JLabel("Action:"));
        form.add(txtConDate);
        form.add(txtConKwh);
        form.add(btnSubmit);

        btnSubmit.addActionListener(e -> {
            try {
                LocalDate date = LocalDate.parse(txtConDate.getText().trim());
                double kwh = Double.parseDouble(txtConKwh.getText().trim());
                repo.addConsumption(kwh, date);
                txtConKwh.setText("");
                refreshAllViews();
            } catch (InvalidMeterReadingException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Invalid Reading", JOptionPane.ERROR_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Enter valid date (YYYY-MM-DD) and numeric kWh.", "Input Error", JOptionPane.ERROR_MESSAGE);
            }
        });

        panel.add(wrapCard("Record Electricity Consumption", form, null), BorderLayout.NORTH);

        conTableModel = new DefaultTableModel(
                new String[]{"ID", "Date", "Consumed (kWh)", "Grid Cost Equivalent (₹)"}, 0) {
            @Override
            public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable table = new JTable(conTableModel);
        table.setRowHeight(26);

        lblConStats = new JLabel("Stats loading...");
        lblConStats.setFont(new Font("SansSerif", Font.BOLD, 12));
        JButton btnDeleteCon = new JButton("Delete Selected");
        btnDeleteCon.setForeground(Color.RED);
        btnDeleteCon.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row == -1) {
                JOptionPane.showMessageDialog(this, "Select a consumption record first.");
                return;
            }
            repo.deleteConsumption((int) conTableModel.getValueAt(row, 0));
            refreshAllViews();
        });

        JPanel conHeaderRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        conHeaderRight.setOpaque(false);
        conHeaderRight.add(lblConStats);
        conHeaderRight.add(btnDeleteCon);

        panel.add(wrapCard("Consumption History", new JScrollPane(table), conHeaderRight), BorderLayout.CENTER);
        return panel;
    }

    // ==================== 5. ENERGY ANALYTICS ====================
    private JPanel buildAnalyticsView() {
        JPanel panel = new JPanel(new BorderLayout(15, 15));
        panel.setBackground(BG_LIGHT);
        panel.setBorder(new EmptyBorder(20, 20, 20, 20));

        lblAnalyticsSummary = new JLabel("Calculating analytics...");
        lblAnalyticsSummary.setFont(new Font("SansSerif", Font.BOLD, 15));
        panel.add(wrapCard("Daily / Monthly Statistics & Tariff Savings", lblAnalyticsSummary, null), BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridLayout(1, 2, 15, 0));
        grid.setOpaque(false);
        genVsConChart = new DualBarChartPanel("Generated", ACCENT_GREEN, "Consumed", ACCENT_AMBER);
        solarVsWindAnalyticsChart = new DualBarChartPanel("Solar", ACCENT_AMBER, "Wind", ACCENT_BLUE);

        grid.add(wrapCard("Energy Generated vs. Consumed (Daily)", genVsConChart, null));
        grid.add(wrapCard("Solar vs. Wind Production Trends", solarVsWindAnalyticsChart, null));
        panel.add(grid, BorderLayout.CENTER);
        return panel;
    }

    // ==================== 6. REPORTS ====================
    private JPanel buildReportsView() {
        JPanel panel = new JPanel(new BorderLayout(15, 15));
        panel.setBackground(BG_LIGHT);
        panel.setBorder(new EmptyBorder(20, 20, 20, 20));

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 5));
        controls.setOpaque(false);
        txtReportMonth = new JTextField(YearMonth.now().toString(), 10);
        JButton btnGenerate = new JButton("Generate Report");
        JButton btnExportCsv = new JButton("Export CSV");
        JButton btnPrint = new JButton("Print / Save PDF");

        btnGenerate.addActionListener(e -> generateMonthlyReport());
        btnExportCsv.addActionListener(e -> exportReportCsv());
        btnPrint.addActionListener(e -> {
            try {
                reportArea.print();
            } catch (PrinterException ex) {
                JOptionPane.showMessageDialog(this, "Print failed: " + ex.getMessage());
            }
        });

        controls.add(new JLabel("Select Month (YYYY-MM):"));
        controls.add(txtReportMonth);
        controls.add(btnGenerate);
        controls.add(btnExportCsv);
        controls.add(btnPrint);

        panel.add(wrapCard("Monthly Report Generator", controls, null), BorderLayout.NORTH);

        reportArea = new JTextArea();
        reportArea.setFont(new Font("Monospaced", Font.PLAIN, 13));
        reportArea.setEditable(false);
        reportArea.setBorder(new EmptyBorder(12, 12, 12, 12));
        panel.add(wrapCard("Executive Monthly Report Preview", new JScrollPane(reportArea), null), BorderLayout.CENTER);
        return panel;
    }

    private void generateMonthlyReport() {
        try {
            YearMonth ym = YearMonth.parse(txtReportMonth.getText().trim());

            List<GenerationRecord> gens = repo.getGenerationRecords().stream()
                    .filter(r -> r.getDate() != null && YearMonth.from(r.getDate()).equals(ym))
                    .collect(Collectors.toList());

            List<ConsumptionRecord> cons = repo.getConsumptionRecords().stream()
                    .filter(r -> r.getDate() != null && YearMonth.from(r.getDate()).equals(ym))
                    .collect(Collectors.toList());

            double totalGen = gens.stream()
                    .mapToDouble(GenerationRecord::getNetKwh).sum();
            double totalCon = cons.stream()
                    .mapToDouble(ConsumptionRecord::getKwh).sum();

            // Renewable energy can only create savings when it is actually consumed.
            double renewableUsed = Math.min(totalGen, totalCon);
            double gridRequired = Math.max(0.0, totalCon - totalGen);
            double excess = Math.max(0.0, totalGen - totalCon);
            double balance = totalGen - totalCon;
            double savings = renewableUsed * EnergySource.TARIFF_RATE;
            double gridCost = gridRequired * EnergySource.TARIFF_RATE;
            double gridDependency = totalCon > 0
                    ? (gridRequired / totalCon) * 100.0 : 0.0;

            String status;
            if (totalGen > totalCon) {
                status = "EXCESS GENERATION";
            } else if (totalGen < totalCon) {
                status = "GRID DEPENDENT";
            } else if (totalGen == 0.0) {
                status = "NO ENERGY RECORDS";
            } else {
                status = "ENERGY BALANCED";
            }

            StringBuilder sb = new StringBuilder();
            sb.append("====================================================================\n");
            sb.append("        RENEWABLE ENERGY MONTHLY REPORT - ").append(ym).append("\n");
            sb.append("====================================================================\n\n");
            sb.append(String.format("Performance Status       : %s%n", status));
            sb.append(String.format("Total Energy Generation  : %.2f kWh%n", totalGen));
            sb.append(String.format("Total Energy Consumption : %.2f kWh%n", totalCon));
            sb.append(String.format("Energy Balance           : %+.2f kWh%n", balance));
            sb.append(String.format("Renewable Energy Used    : %.2f kWh%n", renewableUsed));
            sb.append(String.format("Grid Energy Required     : %.2f kWh%n", gridRequired));
            sb.append(String.format("Excess Renewable Energy  : %.2f kWh%n", excess));
            sb.append(String.format("Cost Savings             : Rs. %.2f%n", savings));
            sb.append(String.format("Grid Electricity Cost    : Rs. %.2f%n", gridCost));
            sb.append(String.format("Grid Dependency          : %.2f%%%n", gridDependency));
            sb.append(String.format("Tariff Rate              : Rs. %.2f/kWh%n",
                    EnergySource.TARIFF_RATE));

            sb.append("\n--------------------------------------------------------------------\n");
            sb.append("GENERATION LOGS:\n");
            if (gens.isEmpty()) {
                sb.append("  No generation records for this month.\n");
            }
            for (GenerationRecord g : gens) {
                sb.append(String.format("  %s | %-22s | %-5s | Raw: %.2f | Net: %.2f kWh%n",
                        g.getDate(), g.getSource().getName(),
                        g.getSource().getSourceType(), g.getRawKwh(), g.getNetKwh()));
            }

            sb.append("\nCONSUMPTION LOGS:\n");
            if (cons.isEmpty()) {
                sb.append("  No consumption records for this month.\n");
            }
            for (ConsumptionRecord c : cons) {
                sb.append(String.format("  %s | Consumed: %.2f kWh%n",
                        c.getDate(), c.getKwh()));
            }

            sb.append("\n====================================================================\n");
            sb.append("                    END OF MONTHLY REPORT\n");
            sb.append("====================================================================\n");

            reportArea.setText(sb.toString());
            reportArea.setCaretPosition(0);

        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this,
                    "Enter month in YYYY-MM format (e.g., 2026-11).",
                    "Invalid Month", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void exportReportCsv() {
        final YearMonth selectedMonth;
        try {
            selectedMonth = YearMonth.parse(txtReportMonth.getText().trim());
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this,
                    "Enter month in YYYY-MM format before exporting.",
                    "Invalid Month", JOptionPane.ERROR_MESSAGE);
            return;
        }

        List<GenerationRecord> gens = repo.getGenerationRecords().stream()
                .filter(g -> g.getDate() != null
                        && YearMonth.from(g.getDate()).equals(selectedMonth))
                .collect(Collectors.toList());

        List<ConsumptionRecord> cons = repo.getConsumptionRecords().stream()
                .filter(c -> c.getDate() != null
                        && YearMonth.from(c.getDate()).equals(selectedMonth))
                .collect(Collectors.toList());

        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("energy-report-" + selectedMonth + ".csv"));

        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try (PrintWriter pw = new PrintWriter(chooser.getSelectedFile())) {
                pw.println("Type,Date,Source,Category,Energy_kWh,Reading_Type");

                for (GenerationRecord g : gens) {
                    pw.printf("Generation,%s,%s,%s,%.2f,Net%n",
                            g.getDate(), csvEscape(g.getSource().getName()),
                            g.getSource().getSourceType(), g.getNetKwh());
                }

                for (ConsumptionRecord c : cons) {
                    pw.printf("Consumption,%s,Facility Grid,Load,%.2f,Consumed%n",
                            c.getDate(), c.getKwh());
                }

                JOptionPane.showMessageDialog(this,
                        "CSV for " + selectedMonth + " exported successfully!");
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this,
                        "Export failed: " + ex.getMessage(),
                        "Export Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private String csvEscape(String value) {
        if (value == null) {
            return "";
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    // ==================== REFRESH ALL DATA (WITH SWINGWORKER) ====================
    private void refreshAllViews() {
        new SwingWorker<DashboardStats, Void>() {
            @Override
            protected DashboardStats doInBackground() throws Exception {
                return repo.computeStatsConcurrently();
            }

            @Override
            protected void done() {
                try {
                    DashboardStats st = get();
                    lblTotalGen.setText(String.format("%.1f kWh", st.totalGenerated));
                    lblTotalCon.setText(String.format("%.1f kWh", st.totalConsumed));
                    double excess = st.totalGenerated - st.totalConsumed;
                    lblExcess.setText(String.format("%+.1f kWh", excess));
                    lblExcess.setForeground(excess >= 0 ? ACCENT_GREEN : Color.RED);
                    lblSourceCount.setText(String.valueOf(st.sourceCount));

                    solarWindPie.setValues(st.solarTotal, st.windTotal);
                    genTrendChart.setData(repo.getGroupedGeneration(selectedPeriod));

                    double renewableUsed = Math.min(st.totalGenerated, st.totalConsumed);
                    double gridRequired = Math.max(0.0, st.totalConsumed - st.totalGenerated);
                    double savings = renewableUsed * EnergySource.TARIFF_RATE;
                    double dependency = st.totalConsumed > 0
                            ? (gridRequired / st.totalConsumed) * 100.0 : 0.0;
                    lblAnalyticsSummary.setText(String.format(
                            "Renewable Used: %.1f kWh  |  Grid Required: %.1f kWh  |  "
                                    + "Cost Savings: Rs. %.2f  |  Grid Dependency: %.1f%%",
                            renewableUsed, gridRequired, savings, dependency));
                } catch (Exception ignored) {}
            }
        }.execute();

        sourceTableModel.setRowCount(0);
        cmbGenSource.removeAllItems();
        for (EnergySource s : repo.getAllSources()) {
            sourceTableModel.addRow(new Object[]{s.getId(), s.getSourceType(), s.getName(), s.getLocation(), s.getCapacityKw()});
            cmbGenSource.addItem(s);
        }

        genTableModel.setRowCount(0);
        List<GenerationRecord> gens = repo.getGenerationRecords();
        double genSum = 0;
        for (GenerationRecord g : gens) {
            genSum += g.getNetKwh();
            genTableModel.addRow(new Object[]{
                    g.getId(), g.getDate(), g.getSource().getName(), g.getSource().getSourceType(), g.getRawKwh(), g.getNetKwh()
            });
        }
        lblGenStats.setText(String.format("Records: %d  |  Total Net: %.1f kWh  |  Avg: %.1f kWh",
                gens.size(), genSum, gens.isEmpty() ? 0 : genSum / gens.size()));

        conTableModel.setRowCount(0);
        List<ConsumptionRecord> cons = repo.getConsumptionRecords();
        double conSum = 0;
        for (ConsumptionRecord c : cons) {
            conSum += c.getKwh();
            conTableModel.addRow(new Object[]{
                    c.getId(), c.getDate(), c.getKwh(), String.format("₹%.2f", c.getKwh() * EnergySource.TARIFF_RATE)
            });
        }
        lblConStats.setText(String.format("Records: %d  |  Total: %.1f kWh  |  Avg: %.1f kWh",
                cons.size(), conSum, cons.isEmpty() ? 0 : conSum / cons.size()));

        recentActivityModel.setRowCount(0);
        gens.stream().limit(3).forEach(g -> recentActivityModel.addRow(
                new Object[]{g.getDate(), "Generation (" + g.getSource().getSourceType() + ")", g.getSource().getName(), "+" + g.getNetKwh()}));
        cons.stream().limit(2).forEach(c -> recentActivityModel.addRow(
                new Object[]{c.getDate(), "Consumption", "Facility Load", "-" + c.getKwh()}));

        Map<String, Double> dailyGen = new TreeMap<>();
        Map<String, Double> dailyCon = new TreeMap<>();
        Map<String, Double> dailySolar = new TreeMap<>();
        Map<String, Double> dailyWind = new TreeMap<>();
        for (GenerationRecord g : gens) {
            String d = g.getDate().toString().substring(5);
            dailyGen.merge(d, g.getNetKwh(), Double::sum);
            if (g.getSource() instanceof SolarEnergy) dailySolar.merge(d, g.getNetKwh(), Double::sum);
            else dailyWind.merge(d, g.getNetKwh(), Double::sum);
        }
        for (ConsumptionRecord c : cons) {
            dailyCon.merge(c.getDate().toString().substring(5), c.getKwh(), Double::sum);
        }
        genVsConChart.setData(dailyGen, dailyCon);
        solarVsWindAnalyticsChart.setData(dailySolar, dailyWind);

        generateMonthlyReport();
    }

    // ==================== UI HELPERS & CUSTOM JAVA2D CHARTS ====================
    private JLabel createKpiValueLabel(Color color) {
        JLabel l = new JLabel("0.0");
        l.setFont(new Font("SansSerif", Font.BOLD, 22));
        l.setForeground(color);
        return l;
    }

    private JPanel wrapKpiCard(String title, JLabel valLabel) {
        JPanel p = new JPanel(new BorderLayout(0, 6));
        p.setBackground(Color.WHITE);
        p.setBorder(new CompoundBorder(new LineBorder(new Color(226, 232, 240)), new EmptyBorder(14, 16, 14, 16)));
        JLabel t = new JLabel(title);
        t.setForeground(Color.GRAY);
        t.setFont(new Font("SansSerif", Font.PLAIN, 12));
        p.add(t, BorderLayout.NORTH);
        p.add(valLabel, BorderLayout.CENTER);
        return p;
    }

    private JPanel wrapCard(String title, JComponent center, JComponent footerOrHeaderRight) {
        JPanel card = new JPanel(new BorderLayout(0, 10));
        card.setBackground(Color.WHITE);
        card.setBorder(new CompoundBorder(new LineBorder(new Color(226, 232, 240)), new EmptyBorder(14, 16, 14, 16)));
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        JLabel lbl = new JLabel(title);
        lbl.setFont(new Font("SansSerif", Font.BOLD, 14));
        top.add(lbl, BorderLayout.WEST);
        if (footerOrHeaderRight != null) top.add(footerOrHeaderRight, BorderLayout.EAST);
        card.add(top, BorderLayout.NORTH);
        card.add(center, BorderLayout.CENTER);
        return card;
    }

    static class PieChartPanel extends JPanel {
        private double solar = 1, wind = 1;
        public PieChartPanel() { setBackground(Color.WHITE); }
        public void setValues(double s, double w) { this.solar = s; this.wind = w; repaint(); }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            double total = solar + wind;
            if (total <= 0) return;
            int size = Math.min(getWidth(), getHeight()) - 70;
            int x = 30, y = (getHeight() - size) / 2;
            int solarAngle = (int) Math.round((solar / total) * 360);

            g2.setColor(ACCENT_AMBER);
            g2.fillArc(x, y, size, size, 0, solarAngle);
            g2.setColor(ACCENT_BLUE);
            g2.fillArc(x, y, size, size, solarAngle, 360 - solarAngle);

            int lx = x + size + 25;
            g2.setColor(ACCENT_AMBER);
            g2.fillRect(lx, y + 30, 14, 14);
            g2.setColor(Color.DARK_GRAY);
            g2.drawString(String.format("Solar: %.1f kWh (%.0f%%)", solar, (solar / total) * 100), lx + 22, y + 42);

            g2.setColor(ACCENT_BLUE);
            g2.fillRect(lx, y + 60, 14, 14);
            g2.setColor(Color.DARK_GRAY);
            g2.drawString(String.format("Wind: %.1f kWh (%.0f%%)", wind, (wind / total) * 100), lx + 22, y + 72);
        }
    }

    static class BarChartPanel extends JPanel {
        private Map<String, Double> data = new LinkedHashMap<>();
        private final Color barColor;
        public BarChartPanel(Color c) { this.barColor = c; setBackground(Color.WHITE); }
        public void setData(Map<String, Double> d) { this.data = d; repaint(); }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (data.isEmpty()) return;
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            double max = data.values().stream().mapToDouble(v -> v).max().orElse(1);
            int pad = 35, w = getWidth() - 2 * pad, h = getHeight() - 2 * pad;
            int slot = w / data.size();
            int barW = Math.max(16, slot - 16);
            int i = 0;
            for (Map.Entry<String, Double> e : data.entrySet()) {
                int bh = (int) ((e.getValue() / max) * (h - 20));
                int bx = pad + i * slot + (slot - barW) / 2;
                int by = pad + h - bh;
                g2.setColor(barColor);
                g2.fillRoundRect(bx, by, barW, bh, 6, 6);
                g2.setColor(Color.DARK_GRAY);
                g2.setFont(new Font("SansSerif", Font.PLAIN, 10));
                g2.drawString(String.format("%.0f", e.getValue()), bx, by - 4);
                g2.drawString(e.getKey(), bx, pad + h + 14);
                i++;
            }
        }
    }

    static class DualBarChartPanel extends JPanel {
        private Map<String, Double> s1 = new TreeMap<>(), s2 = new TreeMap<>();
        private final String l1, l2;
        private final Color c1, c2;

        public DualBarChartPanel(String l1, Color c1, String l2, Color c2) {
            this.l1 = l1; this.c1 = c1; this.l2 = l2; this.c2 = c2;
            setBackground(Color.WHITE);
        }

        public void setData(Map<String, Double> a, Map<String, Double> b) {
            this.s1 = a; this.s2 = b; repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Set<String> keys = new TreeSet<>(s1.keySet());
            keys.addAll(s2.keySet());
            if (keys.isEmpty()) return;
            Graphics2D g2 = (Graphics2D) g;
            double max = 1;
            for (String k : keys) {
                max = Math.max(max, Math.max(s1.getOrDefault(k, 0.0), s2.getOrDefault(k, 0.0)));
            }
            int pad = 35, w = getWidth() - 2 * pad, h = getHeight() - 2 * pad;
            int slot = w / keys.size();
            int bw = Math.max(10, (slot - 14) / 2);
            int i = 0;
            for (String k : keys) {
                double v1 = s1.getOrDefault(k, 0.0), v2 = s2.getOrDefault(k, 0.0);
                int h1 = (int) ((v1 / max) * (h - 25));
                int h2 = (int) ((v2 / max) * (h - 25));
                int x = pad + i * slot + 6;
                g2.setColor(c1);
                g2.fillRect(x, pad + h - h1, bw, h1);
                g2.setColor(c2);
                g2.fillRect(x + bw + 2, pad + h - h2, bw, h2);
                g2.setColor(Color.DARK_GRAY);
                g2.setFont(new Font("SansSerif", Font.PLAIN, 10));
                g2.drawString(k, x, pad + h + 14);
                i++;
            }
            g2.setColor(c1); g2.fillRect(pad, 8, 10, 10);
            g2.setColor(Color.DARK_GRAY); g2.drawString(l1, pad + 14, 17);
            g2.setColor(c2); g2.fillRect(pad + 95, 8, 10, 10);
            g2.setColor(Color.DARK_GRAY); g2.drawString(l2, pad + 109, 17);
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (Exception ignored) {}
            new EnergyMonitorGUI().setVisible(true);
        });
    }
}