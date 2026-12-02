import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.print.PrinterException;
import java.io.*;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;

public class EnergyMonitorGUI extends JFrame {
    private final EnergyRepository repo = new EnergyRepository(false);
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel contentPanel = new JPanel(cardLayout);

    // Cached snapshot & async refresh state
    private List<EnergySource> cachedSources = Collections.emptyList();
    private List<GenerationRecord> cachedGenerations = Collections.emptyList();
    private List<ConsumptionRecord> cachedConsumptions = Collections.emptyList();
    private DashboardStats cachedStats = new DashboardStats(0, 0, 0, 0, 0);
    private boolean hasLoadedData = false;
    private boolean refreshInFlight = false;
    private boolean refreshQueued = false;
    private JLabel lblSyncStatus;

    // Theme state (defaults to sleek Dark Mode, toggleable to Light Mode)
    private boolean darkMode = true;
    private String activeView = "Dashboard";

    // Dynamic theme palette
    private Color bgCanvas;
    private Color bgSidebar;
    private Color bgTopBar;
    private Color bgCard;
    private Color bgSubCard;
    private Color bgInput;
    private Color borderSubtle;
    private Color textPrimary;
    private Color textMuted;

    // Signature pastel KPI card fills & semantic accents
    private static final Color KPI_BLUE_BG = new Color(208, 219, 230);
    private static final Color KPI_MINT_BG = new Color(214, 231, 215);
    private static final Color KPI_CREAM_BG = new Color(239, 233, 200);
    private static final Color KPI_LAVENDER_BG = new Color(224, 218, 239);
    private static final Color KPI_TEXT_DARK = new Color(22, 25, 30);
    private static final Color KPI_SUB_DARK = new Color(75, 83, 94);

    private static final Color ACCENT_EMERALD = new Color(34, 197, 94);
    private static final Color ACCENT_BLUE = new Color(59, 130, 246);
    private static final Color ACCENT_AMBER = new Color(245, 158, 11);
    private static final Color ACCENT_DANGER = new Color(239, 68, 68);

    // Navigation & Sidebar components
    private final Map<String, NavItemButton> navButtons = new LinkedHashMap<>();
    private JLabel lblSidebarTariff;
    private DarkModeSwitch darkModeSwitch;

    // Dashboard components
    private JLabel lblTotalGen, lblTotalCon, lblExcess, lblSourceCount;
    private DonutChartPanel solarWindPie;
    private BarChartPanel genTrendChart;
    private JPanel activeSourcesListPanel;
    private JPanel recentActivityListPanel;
    private String selectedPeriod = "Daily";
    private final List<JButton> periodButtons = new ArrayList<>();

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
        applyPaletteValues();
        setTitle("EcoPulse — Renewable Energy Command Center");
        setSize(1460, 920);
        setMinimumSize(new Dimension(1160, 740));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                repo.shutdown();
            }
        });

        rebuildShell();
        refreshAllViews();
    }

    private void applyPaletteValues() {
        if (darkMode) {
            bgCanvas = new Color(22, 23, 26);
            bgSidebar = new Color(32, 33, 37);
            bgTopBar = new Color(27, 28, 32);
            bgCard = new Color(33, 35, 40);
            bgSubCard = new Color(41, 43, 49);
            bgInput = new Color(43, 45, 52);
            borderSubtle = new Color(54, 57, 65);
            textPrimary = new Color(243, 244, 246);
            textMuted = new Color(152, 158, 170);
        } else {
            bgCanvas = new Color(244, 246, 249);
            bgSidebar = new Color(255, 255, 255);
            bgTopBar = new Color(255, 255, 255);
            bgCard = new Color(255, 255, 255);
            bgSubCard = new Color(247, 249, 252);
            bgInput = new Color(245, 247, 250);
            borderSubtle = new Color(224, 229, 236);
            textPrimary = new Color(23, 27, 34);
            textMuted = new Color(105, 114, 128);
        }
    }

    private void rebuildShell() {
        getContentPane().removeAll();
        contentPanel.removeAll();
        navButtons.clear();
        periodButtons.clear();

        getContentPane().setBackground(bgCanvas);
        add(buildSidebar(), BorderLayout.WEST);

        JPanel rightShell = new JPanel(new BorderLayout());
        rightShell.setBackground(bgCanvas);
        rightShell.add(buildTopBar(), BorderLayout.NORTH);

        contentPanel.setBackground(bgCanvas);
        contentPanel.add(wrapScrollablePage(buildDashboardView()), "Dashboard");
        contentPanel.add(wrapScrollablePage(buildSourcesView()), "Sources");
        contentPanel.add(wrapScrollablePage(buildGenerationView()), "Generation");
        contentPanel.add(wrapScrollablePage(buildConsumptionView()), "Consumption");
        contentPanel.add(wrapScrollablePage(buildAnalyticsView()), "Analytics");
        contentPanel.add(wrapScrollablePage(buildReportsView()), "Reports");

        rightShell.add(contentPanel, BorderLayout.CENTER);
        add(rightShell, BorderLayout.CENTER);

        cardLayout.show(contentPanel, activeView);
        updateNavSelection();
        revalidate();
        repaint();
    }

    private JScrollPane wrapScrollablePage(JPanel page) {
        JScrollPane scroll = new JScrollPane(page);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(bgCanvas);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        return scroll;
    }

    // ==================== SIDEBAR ====================
    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel();
        sidebar.setPreferredSize(new Dimension(252, 0));
        sidebar.setBackground(bgSidebar);
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
        sidebar.setBorder(new CompoundBorder(
                new MatteBorder(0, 0, 0, 1, borderSubtle),
                new EmptyBorder(20, 16, 18, 16)
        ));

        // Brand header
        JPanel brandRow = new JPanel(new BorderLayout(10, 0));
        brandRow.setOpaque(false);
        brandRow.setMaximumSize(new Dimension(220, 40));
        brandRow.setAlignmentX(Component.LEFT_ALIGNMENT);

        BrandLogoBadge logoBadge = new BrandLogoBadge();
        JPanel brandText = new JPanel();
        brandText.setOpaque(false);
        brandText.setLayout(new BoxLayout(brandText, BoxLayout.Y_AXIS));
        JLabel lblBrand = new JLabel("EcoPulse");
        lblBrand.setFont(new Font("SansSerif", Font.BOLD, 17));
        lblBrand.setForeground(textPrimary);
        JLabel lblSub = new JLabel("Clean Energy OS");
        lblSub.setFont(new Font("SansSerif", Font.PLAIN, 11));
        lblSub.setForeground(textMuted);
        brandText.add(lblBrand);
        brandText.add(lblSub);

        brandRow.add(logoBadge, BorderLayout.WEST);
        brandRow.add(brandText, BorderLayout.CENTER);
        sidebar.add(brandRow);
        sidebar.add(Box.createVerticalStrut(24));

        // Section: WORKSPACE
        sidebar.add(createSidebarSectionLabel("WORKSPACE"));
        sidebar.add(Box.createVerticalStrut(8));
        addNavButton(sidebar, "Dashboard", "Dashboard", "grid");
        addNavButton(sidebar, "Sources", "Energy Sources", "sun");
        addNavButton(sidebar, "Generation", "Generation", "bolt");
        addNavButton(sidebar, "Consumption", "Consumption", "plug");
        sidebar.add(Box.createVerticalStrut(18));

        // Section: INSIGHTS & EXPORT
        sidebar.add(createSidebarSectionLabel("INSIGHTS & EXPORT"));
        sidebar.add(Box.createVerticalStrut(8));
        addNavButton(sidebar, "Analytics", "Analytics", "chart");
        addNavButton(sidebar, "Reports", "Reports", "doc");
        sidebar.add(Box.createVerticalStrut(18));

        // Section: SETTINGS (with Dark Mode Switch)
        sidebar.add(createSidebarSectionLabel("SETTINGS"));
        sidebar.add(Box.createVerticalStrut(8));

        JPanel darkModeRow = new JPanel(new BorderLayout());
        darkModeRow.setOpaque(false);
        darkModeRow.setMaximumSize(new Dimension(220, 38));
        darkModeRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        darkModeRow.setBorder(new EmptyBorder(4, 10, 4, 8));

        JLabel lblDark = new JLabel("◐   Dark Mode");
        lblDark.setFont(new Font("SansSerif", Font.BOLD, 13));
        lblDark.setForeground(textMuted);

        darkModeSwitch = new DarkModeSwitch(darkMode);
        darkModeSwitch.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                darkMode = !darkMode;
                applyPaletteValues();
                rebuildShell();
                applyCachedDataToViews();
            }
        });

        darkModeRow.add(lblDark, BorderLayout.WEST);
        darkModeRow.add(darkModeSwitch, BorderLayout.EAST);
        sidebar.add(darkModeRow);

        sidebar.add(Box.createVerticalGlue());

        // Bottom Tariff Card
        RoundedPanel tariffCard = new RoundedPanel(14, bgSubCard, borderSubtle);
        tariffCard.setLayout(new BoxLayout(tariffCard, BoxLayout.Y_AXIS));
        tariffCard.setBorder(new EmptyBorder(12, 12, 12, 12));
        tariffCard.setMaximumSize(new Dimension(220, 126));
        tariffCard.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel tariffHeader = new JPanel(new BorderLayout(8, 0));
        tariffHeader.setOpaque(false);
        JLabel tariffBadge = new JLabel("⚡", SwingConstants.CENTER);
        tariffBadge.setOpaque(true);
        tariffBadge.setBackground(new Color(34, 197, 94, 40));
        tariffBadge.setForeground(ACCENT_EMERALD);
        tariffBadge.setFont(new Font("SansSerif", Font.BOLD, 14));
        tariffBadge.setPreferredSize(new Dimension(32, 32));

        JPanel tariffInfo = new JPanel();
        tariffInfo.setOpaque(false);
        tariffInfo.setLayout(new BoxLayout(tariffInfo, BoxLayout.Y_AXIS));
        JLabel tariffTitle = new JLabel("Grid Tariff Rate");
        tariffTitle.setFont(new Font("SansSerif", Font.BOLD, 11));
        tariffTitle.setForeground(textMuted);
        lblSidebarTariff = new JLabel("₹" + EnergySource.TARIFF_RATE + " / kWh");
        lblSidebarTariff.setFont(new Font("SansSerif", Font.BOLD, 15));
        lblSidebarTariff.setForeground(textPrimary);
        tariffInfo.add(tariffTitle);
        tariffInfo.add(lblSidebarTariff);

        tariffHeader.add(tariffBadge, BorderLayout.WEST);
        tariffHeader.add(tariffInfo, BorderLayout.CENTER);

        JPanel tariffEditRow = new JPanel(new BorderLayout(6, 0));
        tariffEditRow.setOpaque(false);
        tariffEditRow.setMaximumSize(new Dimension(196, 30));
        JTextField txtTariff = createStyledTextField(String.valueOf(EnergySource.TARIFF_RATE));
        JButton btnSetTariff = createPillButton("Set", ACCENT_EMERALD, Color.WHITE);
        btnSetTariff.setMargin(new Insets(4, 10, 4, 10));
        btnSetTariff.addActionListener(e -> {
            try {
                double rate = Double.parseDouble(txtTariff.getText().trim());
                if (rate <= 0) throw new NumberFormatException();
                EnergySource.TARIFF_RATE = rate;
                lblSidebarTariff.setText("₹" + rate + " / kWh");
                applyCachedDataToViews();
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "Enter a valid positive tariff rate.");
            }
        });
        tariffEditRow.add(txtTariff, BorderLayout.CENTER);
        tariffEditRow.add(btnSetTariff, BorderLayout.EAST);

        tariffCard.add(tariffHeader);
        tariffCard.add(Box.createVerticalStrut(10));
        tariffCard.add(tariffEditRow);
        sidebar.add(tariffCard);

        return sidebar;
    }

    private JLabel createSidebarSectionLabel(String text) {
        JLabel lbl = new JLabel(text);
        lbl.setFont(new Font("SansSerif", Font.BOLD, 10));
        lbl.setForeground(textMuted);
        lbl.setBorder(new EmptyBorder(0, 10, 0, 0));
        lbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        return lbl;
    }

    private void addNavButton(JPanel sidebar, String key, String label, String iconType) {
        NavItemButton btn = new NavItemButton(label, iconType);
        btn.setMaximumSize(new Dimension(220, 40));
        btn.setPreferredSize(new Dimension(220, 40));
        btn.setAlignmentX(Component.LEFT_ALIGNMENT);
        btn.addActionListener(e -> {
            activeView = key;
            cardLayout.show(contentPanel, key);
            updateNavSelection();
        });
        navButtons.put(key, btn);
        sidebar.add(btn);
        sidebar.add(Box.createVerticalStrut(4));
    }

    private void updateNavSelection() {
        for (Map.Entry<String, NavItemButton> entry : navButtons.entrySet()) {
            entry.getValue().setActive(entry.getKey().equals(activeView));
        }
    }

    // ==================== TOP BAR ====================
    private JPanel buildTopBar() {
        JPanel top = new JPanel(new BorderLayout(16, 0));
        top.setBackground(bgTopBar);
        top.setBorder(new CompoundBorder(
                new MatteBorder(0, 0, 1, 0, borderSubtle),
                new EmptyBorder(12, 24, 12, 24)
        ));

        // Right: Sync status, Refresh, Date & Quick Log pill
        JPanel rightWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        rightWrap.setOpaque(false);

        lblSyncStatus = new JLabel(refreshInFlight ? "Syncing..." : (hasLoadedData ? "Synced" : "Connecting..."));
        lblSyncStatus.setFont(new Font("SansSerif", Font.BOLD, 11));
        lblSyncStatus.setForeground(refreshInFlight ? ACCENT_AMBER : ACCENT_EMERALD);

        JButton btnRefresh = createPillButton("↻  Refresh", bgSubCard, textPrimary);
        btnRefresh.addActionListener(e -> refreshAllViews());

        JLabel datePill = new JLabel("  " + LocalDate.now() + "  ");
        datePill.setFont(new Font("SansSerif", Font.BOLD, 11));
        datePill.setForeground(textMuted);

        JButton quickLogPill = createPillButton("✦  Log Reading", bgSubCard, textPrimary);
        quickLogPill.addActionListener(e -> {
            activeView = "Generation";
            cardLayout.show(contentPanel, "Generation");
            updateNavSelection();
        });

        rightWrap.add(lblSyncStatus);
        rightWrap.add(btnRefresh);
        rightWrap.add(datePill);
        rightWrap.add(quickLogPill);

        top.add(rightWrap, BorderLayout.EAST);
        return top;
    }

    // ==================== 1. DASHBOARD ====================
    private JPanel buildDashboardView() {
        JPanel page = new JPanel();
        page.setBackground(bgCanvas);
        page.setLayout(new BoxLayout(page, BoxLayout.Y_AXIS));
        page.setBorder(new EmptyBorder(22, 24, 28, 24));

        // 1. "Quick Stats" Header + 4 Pastel Rounded KPI Cards
        JLabel quickStatsHeading = new JLabel("Quick Stats");
        quickStatsHeading.setFont(new Font("SansSerif", Font.BOLD, 18));
        quickStatsHeading.setForeground(textPrimary);
        quickStatsHeading.setAlignmentX(Component.LEFT_ALIGNMENT);
        page.add(quickStatsHeading);
        page.add(Box.createVerticalStrut(12));

        JPanel kpiGrid = new JPanel(new GridLayout(1, 4, 16, 0));
        kpiGrid.setOpaque(false);
        kpiGrid.setMaximumSize(new Dimension(Integer.MAX_VALUE, 146));
        kpiGrid.setPreferredSize(new Dimension(1100, 146));
        kpiGrid.setAlignmentX(Component.LEFT_ALIGNMENT);

        lblTotalGen = createPastelKpiValueLabel();
        lblTotalCon = createPastelKpiValueLabel();
        lblExcess = createPastelKpiValueLabel();
        lblSourceCount = createPastelKpiValueLabel();

        kpiGrid.add(createPastelKpiCard("Total Energy Generated", lblTotalGen, KPI_BLUE_BG, "⚡"));
        kpiGrid.add(createPastelKpiCard("Total Energy Consumed", lblTotalCon, KPI_MINT_BG, "🔌"));
        kpiGrid.add(createPastelKpiCard("Available / Excess Energy", lblExcess, KPI_CREAM_BG, "🔋"));
        kpiGrid.add(createPastelKpiCard("Registered Sources", lblSourceCount, KPI_LAVENDER_BG, "☀"));

        page.add(kpiGrid);
        page.add(Box.createVerticalStrut(22));

        // 2. Charts Row (Donut Comparison + Generation Trends)
        JPanel chartsRow = new JPanel(new GridLayout(1, 2, 16, 0));
        chartsRow.setOpaque(false);
        chartsRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 285));
        chartsRow.setPreferredSize(new Dimension(1100, 285));
        chartsRow.setAlignmentX(Component.LEFT_ALIGNMENT);

        solarWindPie = new DonutChartPanel();
        JPanel pieCard = wrapCard("Solar vs. Wind Energy Mix", solarWindPie, null);

        genTrendChart = new BarChartPanel(ACCENT_EMERALD);
        JPanel periodToolbar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        periodToolbar.setOpaque(false);
        for (String p : new String[]{"Daily", "Weekly", "Monthly"}) {
            JButton b = createPillButton(p, p.equals(selectedPeriod) ? ACCENT_EMERALD : bgSubCard,
                    p.equals(selectedPeriod) ? Color.WHITE : textMuted);
            b.setFont(new Font("SansSerif", Font.BOLD, 11));
            b.setMargin(new Insets(4, 10, 4, 10));
            b.addActionListener(e -> {
                selectedPeriod = p;
                for (JButton pb : periodButtons) {
                    boolean active = pb.getText().equals(selectedPeriod);
                    pb.setBackground(active ? ACCENT_EMERALD : bgSubCard);
                    pb.setForeground(active ? Color.WHITE : textMuted);
                }
                genTrendChart.setData(EnergyRepository.groupGeneration(cachedGenerations, selectedPeriod));
            });
            periodButtons.add(b);
            periodToolbar.add(b);
        }
        JPanel barCard = wrapCard("Energy Generation Trends", genTrendChart, periodToolbar);

        chartsRow.add(pieCard);
        chartsRow.add(barCard);
        page.add(chartsRow);
        page.add(Box.createVerticalStrut(22));

        // 3. Bottom 2-Column Stacked Cards ("Active Energy Sources" & "Recent Activity")
        JPanel bottomRow = new JPanel(new GridLayout(1, 2, 16, 0));
        bottomRow.setOpaque(false);
        bottomRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 310));
        bottomRow.setPreferredSize(new Dimension(1100, 310));
        bottomRow.setAlignmentX(Component.LEFT_ALIGNMENT);

        activeSourcesListPanel = new JPanel();
        activeSourcesListPanel.setOpaque(false);
        activeSourcesListPanel.setLayout(new BoxLayout(activeSourcesListPanel, BoxLayout.Y_AXIS));

        recentActivityListPanel = new JPanel();
        recentActivityListPanel.setOpaque(false);
        recentActivityListPanel.setLayout(new BoxLayout(recentActivityListPanel, BoxLayout.Y_AXIS));

        JButton btnManageSources = createPillButton("Manage →", bgSubCard, textMuted);
        btnManageSources.setFont(new Font("SansSerif", Font.BOLD, 11));
        btnManageSources.addActionListener(e -> {
            activeView = "Sources";
            cardLayout.show(contentPanel, "Sources");
            updateNavSelection();
        });

        bottomRow.add(wrapCard("Active Energy Sources", activeSourcesListPanel, btnManageSources));
        bottomRow.add(wrapCard("Recent Activity", recentActivityListPanel, null));

        page.add(bottomRow);
        return page;
    }

    // ==================== 2. ENERGY SOURCE MANAGEMENT ====================
    private JPanel buildSourcesView() {
        JPanel panel = new JPanel(new BorderLayout(16, 16));
        panel.setBackground(bgCanvas);
        panel.setBorder(new EmptyBorder(22, 24, 24, 24));

        JPanel form = new JPanel(new GridLayout(2, 5, 12, 8));
        form.setOpaque(false);
        cmbSrcType = createStyledComboBox(new String[]{"Solar", "Wind"});
        txtSrcName = createStyledTextField("");
        txtSrcLoc = createStyledTextField("");
        txtSrcCap = createStyledTextField("");
        btnSaveSource = createPillButton("+ Add Energy Source", ACCENT_EMERALD, Color.WHITE);

        form.add(createFieldLabel("Source Type"));
        form.add(createFieldLabel("Source Name"));
        form.add(createFieldLabel("Facility Location"));
        form.add(createFieldLabel("Capacity (kW)"));
        form.add(createFieldLabel("Action"));

        form.add(cmbSrcType);
        form.add(txtSrcName);
        form.add(txtSrcLoc);
        form.add(txtSrcCap);
        form.add(btnSaveSource);

        btnSaveSource.addActionListener(e -> handleSaveSource());
        panel.add(wrapCard("Register / Edit Energy Source", form, null), BorderLayout.NORTH);

        sourceTableModel = new DefaultTableModel(
                new String[]{"ID", "Type", "Name", "Location", "Capacity (kW)"}, 0) {
            @Override
            public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable table = createModernTable(sourceTableModel);
        table.setAutoCreateRowSorter(true);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        JButton btnEdit = createPillButton("Edit Selected", bgSubCard, textPrimary);
        JButton btnDelete = createPillButton("Delete Selected", new Color(239, 68, 68, 30), ACCENT_DANGER);

        btnEdit.addActionListener(e -> {
            int viewRow = table.getSelectedRow();
            if (viewRow == -1) {
                JOptionPane.showMessageDialog(this, "Select a source row first.");
                return;
            }
            int row = table.convertRowIndexToModel(viewRow);
            editingSourceId = (int) sourceTableModel.getValueAt(row, 0);
            cmbSrcType.setSelectedItem(sourceTableModel.getValueAt(row, 1));
            txtSrcName.setText(sourceTableModel.getValueAt(row, 2).toString());
            txtSrcLoc.setText(sourceTableModel.getValueAt(row, 3).toString());
            txtSrcCap.setText(sourceTableModel.getValueAt(row, 4).toString());
            btnSaveSource.setText("Update Source #" + editingSourceId);
        });

        btnDelete.addActionListener(e -> {
            int viewRow = table.getSelectedRow();
            if (viewRow == -1) {
                JOptionPane.showMessageDialog(this, "Select a source row first.");
                return;
            }
            int row = table.convertRowIndexToModel(viewRow);
            int id = (int) sourceTableModel.getValueAt(row, 0);
            runAsyncMutation(btnDelete, () -> repo.deleteSource(id), null);
        });

        actions.add(btnEdit);
        actions.add(btnDelete);
        panel.add(wrapCard("Registered Energy Sources", createModernScrollPane(table), actions), BorderLayout.CENTER);
        return panel;
    }

    private void handleSaveSource() {
        try {
            String type = (String) cmbSrcType.getSelectedItem();
            String name = txtSrcName.getText();
            String loc = txtSrcLoc.getText();
            double cap = Double.parseDouble(txtSrcCap.getText().trim());
            Integer targetEditId = editingSourceId;

            runAsyncMutation(btnSaveSource, () -> {
                if (targetEditId == null) {
                    repo.addSource(type, name, loc, cap);
                } else {
                    repo.updateSource(targetEditId, type, name, loc, cap);
                }
            }, () -> {
                if (targetEditId != null) {
                    editingSourceId = null;
                    btnSaveSource.setText("+ Add Energy Source");
                }
                txtSrcName.setText("");
                txtSrcLoc.setText("");
                txtSrcCap.setText("");
            });
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Enter a valid numeric capacity.", "Input Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    // ==================== 3. ENERGY GENERATION ====================
    private JPanel buildGenerationView() {
        JPanel panel = new JPanel(new BorderLayout(16, 16));
        panel.setBackground(bgCanvas);
        panel.setBorder(new EmptyBorder(22, 24, 24, 24));

        JPanel form = new JPanel(new GridLayout(2, 4, 12, 8));
        form.setOpaque(false);
        cmbGenSource = createStyledComboBox(new EnergySource[0]);
        txtGenKwh = createStyledTextField("");
        txtGenDate = createStyledTextField(LocalDate.now().toString());
        JButton btnSubmit = createPillButton("Submit Generation Record", ACCENT_EMERALD, Color.WHITE);

        form.add(createFieldLabel("Select Energy Source"));
        form.add(createFieldLabel("Raw Meter Reading (kWh)"));
        form.add(createFieldLabel("Generation Date (YYYY-MM-DD)"));
        form.add(createFieldLabel("Action"));
        form.add(cmbGenSource);
        form.add(txtGenKwh);
        form.add(txtGenDate);
        form.add(btnSubmit);

        btnSubmit.addActionListener(e -> {
            try {
                EnergySource src = (EnergySource) cmbGenSource.getSelectedItem();
                double kwh = Double.parseDouble(txtGenKwh.getText().trim());
                LocalDate date = LocalDate.parse(txtGenDate.getText().trim());
                runAsyncMutation(btnSubmit, () -> repo.addGeneration(src, kwh, date),
                        () -> txtGenKwh.setText(""));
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
        JTable table = createModernTable(genTableModel);
        table.setAutoCreateRowSorter(true);

        lblGenStats = new JLabel("Stats loading...");
        lblGenStats.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblGenStats.setForeground(textMuted);
        JButton btnDeleteGen = createPillButton("Delete Selected", new Color(239, 68, 68, 30), ACCENT_DANGER);
        btnDeleteGen.addActionListener(e -> {
            int viewRow = table.getSelectedRow();
            if (viewRow == -1) {
                JOptionPane.showMessageDialog(this, "Select a generation record first.");
                return;
            }
            int row = table.convertRowIndexToModel(viewRow);
            int id = (int) genTableModel.getValueAt(row, 0);
            runAsyncMutation(btnDeleteGen, () -> repo.deleteGeneration(id), null);
        });

        JPanel genHeaderRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        genHeaderRight.setOpaque(false);
        genHeaderRight.add(lblGenStats);
        genHeaderRight.add(btnDeleteGen);

        panel.add(wrapCard("Generation History & Polymorphic Output", createModernScrollPane(table), genHeaderRight), BorderLayout.CENTER);
        return panel;
    }

    // ==================== 4. ENERGY CONSUMPTION ====================
    private JPanel buildConsumptionView() {
        JPanel panel = new JPanel(new BorderLayout(16, 16));
        panel.setBackground(bgCanvas);
        panel.setBorder(new EmptyBorder(22, 24, 24, 24));

        JPanel form = new JPanel(new GridLayout(2, 3, 14, 8));
        form.setOpaque(false);
        txtConDate = createStyledTextField(LocalDate.now().toString());
        txtConKwh = createStyledTextField("");
        JButton btnSubmit = createPillButton("Log Consumption", ACCENT_AMBER, Color.WHITE);

        form.add(createFieldLabel("Date (YYYY-MM-DD)"));
        form.add(createFieldLabel("Consumption Amount (kWh)"));
        form.add(createFieldLabel("Action"));
        form.add(txtConDate);
        form.add(txtConKwh);
        form.add(btnSubmit);

        btnSubmit.addActionListener(e -> {
            try {
                LocalDate date = LocalDate.parse(txtConDate.getText().trim());
                double kwh = Double.parseDouble(txtConKwh.getText().trim());
                runAsyncMutation(btnSubmit, () -> repo.addConsumption(kwh, date),
                        () -> txtConKwh.setText(""));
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
        JTable table = createModernTable(conTableModel);
        table.setAutoCreateRowSorter(true);

        lblConStats = new JLabel("Stats loading...");
        lblConStats.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblConStats.setForeground(textMuted);
        JButton btnDeleteCon = createPillButton("Delete Selected", new Color(239, 68, 68, 30), ACCENT_DANGER);
        btnDeleteCon.addActionListener(e -> {
            int viewRow = table.getSelectedRow();
            if (viewRow == -1) {
                JOptionPane.showMessageDialog(this, "Select a consumption record first.");
                return;
            }
            int row = table.convertRowIndexToModel(viewRow);
            int id = (int) conTableModel.getValueAt(row, 0);
            runAsyncMutation(btnDeleteCon, () -> repo.deleteConsumption(id), null);
        });

        JPanel conHeaderRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        conHeaderRight.setOpaque(false);
        conHeaderRight.add(lblConStats);
        conHeaderRight.add(btnDeleteCon);

        panel.add(wrapCard("Consumption History", createModernScrollPane(table), conHeaderRight), BorderLayout.CENTER);
        return panel;
    }

    // ==================== 5. ENERGY ANALYTICS ====================
    private JPanel buildAnalyticsView() {
        JPanel panel = new JPanel(new BorderLayout(16, 16));
        panel.setBackground(bgCanvas);
        panel.setBorder(new EmptyBorder(22, 24, 24, 24));

        lblAnalyticsSummary = new JLabel("Calculating analytics...");
        lblAnalyticsSummary.setFont(new Font("SansSerif", Font.BOLD, 15));
        lblAnalyticsSummary.setForeground(ACCENT_EMERALD);
        panel.add(wrapCard("Daily / Monthly Statistics & Tariff Savings", lblAnalyticsSummary, null), BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridLayout(1, 2, 16, 0));
        grid.setOpaque(false);
        genVsConChart = new DualBarChartPanel("Generated", ACCENT_EMERALD, "Consumed", ACCENT_AMBER);
        solarVsWindAnalyticsChart = new DualBarChartPanel("Solar", ACCENT_AMBER, "Wind", ACCENT_BLUE);

        grid.add(wrapCard("Energy Generated vs. Consumed (Daily)", genVsConChart, null));
        grid.add(wrapCard("Solar vs. Wind Production Trends", solarVsWindAnalyticsChart, null));
        panel.add(grid, BorderLayout.CENTER);
        return panel;
    }

    // ==================== 6. REPORTS ====================
    private JPanel buildReportsView() {
        JPanel panel = new JPanel(new BorderLayout(16, 16));
        panel.setBackground(bgCanvas);
        panel.setBorder(new EmptyBorder(22, 24, 24, 24));

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 4));
        controls.setOpaque(false);
        txtReportMonth = createStyledTextField(YearMonth.now().toString());
        txtReportMonth.setPreferredSize(new Dimension(130, 34));
        JButton btnGenerate = createPillButton("Generate Report", ACCENT_EMERALD, Color.WHITE);
        JButton btnExportCsv = createPillButton("Export CSV", ACCENT_BLUE, Color.WHITE);
        JButton btnPrint = createPillButton("Print / Save PDF", bgSubCard, textPrimary);

        btnGenerate.addActionListener(e -> generateMonthlyReport());
        btnExportCsv.addActionListener(e -> exportReportCsv());
        btnPrint.addActionListener(e -> {
            try {
                reportArea.print();
            } catch (PrinterException ex) {
                JOptionPane.showMessageDialog(this, "Print failed: " + ex.getMessage());
            }
        });

        controls.add(createFieldLabel("Select Month (YYYY-MM):"));
        controls.add(txtReportMonth);
        controls.add(btnGenerate);
        controls.add(btnExportCsv);
        controls.add(btnPrint);

        panel.add(wrapCard("Monthly Report Generator", controls, null), BorderLayout.NORTH);

        reportArea = new JTextArea();
        reportArea.setFont(new Font("Monospaced", Font.PLAIN, 13));
        reportArea.setEditable(false);
        reportArea.setBackground(bgSubCard);
        reportArea.setForeground(textPrimary);
        reportArea.setCaretColor(ACCENT_EMERALD);
        reportArea.setBorder(new EmptyBorder(16, 16, 16, 16));
        panel.add(wrapCard("Executive Monthly Report Preview", createModernScrollPane(reportArea), null), BorderLayout.CENTER);
        return panel;
    }

    private void generateMonthlyReport() {
        String ymStr = txtReportMonth.getText().trim();
        try {
            YearMonth ym = YearMonth.parse(ymStr);
            List<GenerationRecord> gens = cachedGenerations.stream()
                    .filter(r -> YearMonth.from(r.getDate()).equals(ym)).collect(Collectors.toList());
            List<ConsumptionRecord> cons = cachedConsumptions.stream()
                    .filter(r -> YearMonth.from(r.getDate()).equals(ym)).collect(Collectors.toList());

            double totalGen = gens.stream().mapToDouble(GenerationRecord::getNetKwh).sum();
            double totalCon = cons.stream().mapToDouble(ConsumptionRecord::getKwh).sum();
            double excess = totalGen - totalCon;
            double savings = totalGen * EnergySource.TARIFF_RATE;

            StringBuilder sb = new StringBuilder();
            sb.append("====================================================================\n");
            sb.append("        RENEWABLE ENERGY MONTHLY REPORT — ").append(ym).append("\n");
            sb.append("====================================================================\n\n");
            sb.append(String.format("Total Energy Generation  : %.2f kWh\n", totalGen));
            sb.append(String.format("Total Energy Consumption : %.2f kWh\n", totalCon));
            sb.append(String.format("Net Excess / Deficit     : %+.2f kWh (%s)\n", excess, excess >= 0 ? "SURPLUS" : "DEFICIT"));
            sb.append(String.format("Estimated Cost Savings   : ₹%.2f (@ ₹%.2f/kWh static tariff)\n\n", savings, EnergySource.TARIFF_RATE));
            sb.append("--------------------------------------------------------------------\n");
            sb.append("GENERATION LOGS:\n");
            for (GenerationRecord g : gens) {
                sb.append(String.format("  %s | %-22s | %-5s | Net: %.2f kWh\n",
                        g.getDate(), g.getSource().getName(), g.getSource().getSourceType(), g.getNetKwh()));
            }
            sb.append("\nCONSUMPTION LOGS:\n");
            for (ConsumptionRecord c : cons) {
                sb.append(String.format("  %s | Consumed: %.2f kWh\n", c.getDate(), c.getKwh()));
            }
            reportArea.setText(sb.toString());
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Enter month in YYYY-MM format (e.g., 2026-11).");
        }
    }

    private void exportReportCsv() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("energy-report-" + txtReportMonth.getText().trim() + ".csv"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try (PrintWriter pw = new PrintWriter(chooser.getSelectedFile())) {
                pw.println("Type,Date,Source,Category,Net_kWh");
                for (GenerationRecord g : cachedGenerations) {
                    pw.printf("Generation,%s,%s,%s,%.2f%n",
                            g.getDate(), g.getSource().getName(), g.getSource().getSourceType(), g.getNetKwh());
                }
                for (ConsumptionRecord c : cachedConsumptions) {
                    pw.printf("Consumption,%s,Facility Grid,Load,%.2f%n", c.getDate(), c.getKwh());
                }
                JOptionPane.showMessageDialog(this, "CSV exported successfully!");
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this, "Export failed: " + ex.getMessage());
            }
        }
    }

    @FunctionalInterface
    private interface DbTask {
        void run() throws Exception;
    }

    private void setSyncStatus(String text, Color color) {
        if (lblSyncStatus != null) {
            lblSyncStatus.setText(text);
            lblSyncStatus.setForeground(color);
        }
    }

    private void runAsyncMutation(JButton triggerButton, DbTask task, Runnable onSuccessUi) {
        if (triggerButton != null) triggerButton.setEnabled(false);
        setSyncStatus("Saving...", ACCENT_AMBER);
        new SwingWorker<Void, Void>() {
            private Exception error;

            @Override
            protected Void doInBackground() {
                try {
                    task.run();
                } catch (Exception ex) {
                    error = ex;
                }
                return null;
            }

            @Override
            protected void done() {
                if (triggerButton != null) triggerButton.setEnabled(true);
                if (error != null) {
                    setSyncStatus("Error", ACCENT_DANGER);
                    JOptionPane.showMessageDialog(EnergyMonitorGUI.this, error.getMessage(),
                            "Operation Error", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                if (onSuccessUi != null) onSuccessUi.run();
                refreshAllViews();
            }
        }.execute();
    }

    // ==================== REFRESH ALL DATA (SINGLE ASYNC SNAPSHOT + CACHE) ====================
    private void refreshAllViews() {
        if (refreshInFlight) {
            refreshQueued = true;
            return;
        }
        refreshInFlight = true;
        setSyncStatus("Syncing...", ACCENT_AMBER);

        new SwingWorker<DashboardSnapshot, Void>() {
            @Override
            protected DashboardSnapshot doInBackground() throws Exception {
                return repo.loadDashboardSnapshot();
            }

            @Override
            protected void done() {
                refreshInFlight = false;
                try {
                    DashboardSnapshot snap = get();
                    cachedSources = snap.sources;
                    cachedGenerations = snap.generations;
                    cachedConsumptions = snap.consumptions;
                    cachedStats = snap.stats;
                    hasLoadedData = true;
                    setSyncStatus("Synced", ACCENT_EMERALD);
                    applyCachedDataToViews();
                } catch (Exception ex) {
                    setSyncStatus("Sync failed", ACCENT_DANGER);
                }
                if (refreshQueued) {
                    refreshQueued = false;
                    refreshAllViews();
                }
            }
        }.execute();
    }

    private void applyCachedDataToViews() {
        DashboardStats st = cachedStats;
        lblTotalGen.setText(String.format("%.1f kWh", st.totalGenerated));
        lblTotalCon.setText(String.format("%.1f kWh", st.totalConsumed));
        double excess = st.totalGenerated - st.totalConsumed;
        lblExcess.setText(String.format("%+.1f kWh", excess));
        lblExcess.setForeground(excess >= 0 ? KPI_TEXT_DARK : new Color(185, 28, 28));
        lblSourceCount.setText(String.valueOf(st.sourceCount));

        solarWindPie.setValues(st.solarTotal, st.windTotal);
        genTrendChart.setData(EnergyRepository.groupGeneration(cachedGenerations, selectedPeriod));

        double savings = st.totalGenerated * EnergySource.TARIFF_RATE;
        lblAnalyticsSummary.setText(String.format(
                "Total Generated: %.1f kWh   •   Total Consumed: %.1f kWh   •   Estimated Tariff Savings: ₹%.2f",
                st.totalGenerated, st.totalConsumed, savings));

        List<EnergySource> allSources = cachedSources;
        sourceTableModel.setRowCount(0);
        cmbGenSource.removeAllItems();
        activeSourcesListPanel.removeAll();

        for (EnergySource s : allSources) {
            sourceTableModel.addRow(new Object[]{s.getId(), s.getSourceType(), s.getName(), s.getLocation(), s.getCapacityKw()});
            cmbGenSource.addItem(s);
        }

        if (allSources.isEmpty()) {
            JLabel empty = new JLabel(hasLoadedData ? "No energy sources registered yet." : "Loading energy sources...");
            empty.setForeground(textMuted);
            activeSourcesListPanel.add(empty);
        } else {
            for (EnergySource s : allSources.stream().limit(3).collect(Collectors.toList())) {
                activeSourcesListPanel.add(createStackedItemCard(
                        s.getSourceType().toUpperCase(Locale.ROOT) + "  •  " + s.getLocation(),
                        s.getName(),
                        "Rated capacity: " + s.getCapacityKw() + " kW",
                        "Active",
                        ACCENT_EMERALD
                ));
                activeSourcesListPanel.add(Box.createVerticalStrut(10));
            }
        }

        genTableModel.setRowCount(0);
        List<GenerationRecord> gens = cachedGenerations;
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
        List<ConsumptionRecord> cons = cachedConsumptions;
        double conSum = 0;
        for (ConsumptionRecord c : cons) {
            conSum += c.getKwh();
            conTableModel.addRow(new Object[]{
                    c.getId(), c.getDate(), c.getKwh(), String.format("₹%.2f", c.getKwh() * EnergySource.TARIFF_RATE)
            });
        }
        lblConStats.setText(String.format("Records: %d  |  Total: %.1f kWh  |  Avg: %.1f kWh",
                cons.size(), conSum, cons.isEmpty() ? 0 : conSum / cons.size()));

        // Rebuild stacked Recent Activity cards
        recentActivityListPanel.removeAll();
        int shown = 0;
        for (GenerationRecord g : gens.stream().limit(2).collect(Collectors.toList())) {
            recentActivityListPanel.add(createStackedItemCard(
                    g.getDate().toString(),
                    "Generation (" + g.getSource().getSourceType() + ") — " + g.getSource().getName(),
                    "Net grid output delivered after conversion efficiency",
                    String.format("+%.1f kWh", g.getNetKwh()),
                    ACCENT_BLUE
            ));
            recentActivityListPanel.add(Box.createVerticalStrut(10));
            shown++;
        }
        for (ConsumptionRecord c : cons.stream().limit(1).collect(Collectors.toList())) {
            recentActivityListPanel.add(createStackedItemCard(
                    c.getDate().toString(),
                    "Facility Load Consumption",
                    String.format("Grid cost equivalent: ₹%.2f", c.getKwh() * EnergySource.TARIFF_RATE),
                    String.format("-%.1f kWh", c.getKwh()),
                    ACCENT_AMBER
            ));
            shown++;
        }
        if (shown == 0) {
            JLabel empty = new JLabel("No generation or consumption activity recorded yet.");
            empty.setForeground(textMuted);
            recentActivityListPanel.add(empty);
        }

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
        revalidate();
        repaint();
    }

    // ==================== UI COMPONENT FACTORIES ====================
    private JLabel createPastelKpiValueLabel() {
        JLabel l = new JLabel("0.0");
        l.setFont(new Font("SansSerif", Font.BOLD, 29));
        l.setForeground(KPI_TEXT_DARK);
        return l;
    }

    private JPanel createPastelKpiCard(String title, JLabel valLabel, Color pastelFill, String symbol) {
        RoundedPanel card = new RoundedPanel(16, pastelFill, null);
        card.setLayout(new BorderLayout(0, 6));
        card.setBorder(new EmptyBorder(16, 18, 16, 18));

        JLabel iconLbl = new JLabel(symbol);
        iconLbl.setFont(new Font("SansSerif", Font.BOLD, 20));
        iconLbl.setForeground(KPI_TEXT_DARK);

        JPanel bottom = new JPanel();
        bottom.setOpaque(false);
        bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));
        JLabel sub = new JLabel(title);
        sub.setFont(new Font("SansSerif", Font.BOLD, 12));
        sub.setForeground(KPI_SUB_DARK);
        bottom.add(valLabel);
        bottom.add(Box.createVerticalStrut(3));
        bottom.add(sub);

        card.add(iconLbl, BorderLayout.NORTH);
        card.add(bottom, BorderLayout.SOUTH);
        return card;
    }

    private JPanel createStackedItemCard(String meta, String title, String desc, String badgeText, Color badgeColor) {
        RoundedPanel item = new RoundedPanel(12, bgSubCard, borderSubtle);
        item.setLayout(new BorderLayout(10, 4));
        item.setBorder(new EmptyBorder(11, 14, 11, 14));
        item.setMaximumSize(new Dimension(Integer.MAX_VALUE, 82));

        JPanel topLine = new JPanel(new BorderLayout());
        topLine.setOpaque(false);
        JLabel lblMeta = new JLabel(meta);
        lblMeta.setFont(new Font("SansSerif", Font.PLAIN, 11));
        lblMeta.setForeground(textMuted);

        JLabel badge = new JLabel("  " + badgeText + "  ");
        badge.setFont(new Font("SansSerif", Font.BOLD, 11));
        badge.setOpaque(true);
        badge.setBackground(new Color(badgeColor.getRed(), badgeColor.getGreen(), badgeColor.getBlue(), 42));
        badge.setForeground(badgeColor);

        topLine.add(lblMeta, BorderLayout.WEST);
        topLine.add(badge, BorderLayout.EAST);

        JLabel lblTitle = new JLabel(title);
        lblTitle.setFont(new Font("SansSerif", Font.BOLD, 14));
        lblTitle.setForeground(textPrimary);

        JLabel lblDesc = new JLabel(desc);
        lblDesc.setFont(new Font("SansSerif", Font.PLAIN, 11));
        lblDesc.setForeground(textMuted);

        item.add(topLine, BorderLayout.NORTH);
        item.add(lblTitle, BorderLayout.CENTER);
        item.add(lblDesc, BorderLayout.SOUTH);
        return item;
    }

    private JPanel wrapCard(String title, JComponent center, JComponent headerRight) {
        RoundedPanel card = new RoundedPanel(16, bgCard, borderSubtle);
        card.setLayout(new BorderLayout(0, 14));
        card.setBorder(new EmptyBorder(18, 20, 18, 20));

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        JLabel lbl = new JLabel(title);
        lbl.setForeground(textPrimary);
        lbl.setFont(new Font("SansSerif", Font.BOLD, 16));
        top.add(lbl, BorderLayout.WEST);
        if (headerRight != null) top.add(headerRight, BorderLayout.EAST);

        card.add(top, BorderLayout.NORTH);
        card.add(center, BorderLayout.CENTER);
        return card;
    }

    private JLabel createFieldLabel(String text) {
        JLabel lbl = new JLabel(text);
        lbl.setFont(new Font("SansSerif", Font.BOLD, 11));
        lbl.setForeground(textMuted);
        return lbl;
    }

    private JTextField createStyledTextField(String initial) {
        JTextField tf = new JTextField(initial);
        tf.setBackground(bgInput);
        tf.setForeground(textPrimary);
        tf.setCaretColor(ACCENT_EMERALD);
        tf.setFont(new Font("SansSerif", Font.PLAIN, 13));
        tf.setBorder(new CompoundBorder(new LineBorder(borderSubtle, 1, true), new EmptyBorder(6, 10, 6, 10)));
        return tf;
    }

    private <T> JComboBox<T> createStyledComboBox(T[] items) {
        JComboBox<T> cb = new JComboBox<>(items);
        cb.setBackground(bgInput);
        cb.setForeground(textPrimary);
        cb.setFont(new Font("SansSerif", Font.PLAIN, 13));
        cb.setBorder(new LineBorder(borderSubtle, 1, true));
        return cb;
    }

    private JButton createPillButton(String text, Color bg, Color fg) {
        JButton btn = new JButton(text) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getBackground());
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        btn.setContentAreaFilled(false);
        btn.setOpaque(false);
        btn.setFocusPainted(false);
        btn.setBackground(bg);
        btn.setForeground(fg);
        btn.setFont(new Font("SansSerif", Font.BOLD, 12));
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btn.setBorder(new EmptyBorder(8, 14, 8, 14));
        return btn;
    }

    private JTable createModernTable(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setBackground(bgCard);
        table.setForeground(textPrimary);
        table.setGridColor(borderSubtle);
        table.setShowVerticalLines(false);
        table.setRowHeight(38);
        table.setFont(new Font("SansSerif", Font.PLAIN, 13));
        table.setSelectionBackground(new Color(34, 197, 94, 45));
        table.setSelectionForeground(textPrimary);
        table.setFillsViewportHeight(true);

        JTableHeader header = table.getTableHeader();
        header.setBackground(bgSubCard);
        header.setForeground(textMuted);
        header.setFont(new Font("SansSerif", Font.BOLD, 12));
        header.setBorder(new MatteBorder(0, 0, 1, 0, borderSubtle));
        header.setPreferredSize(new Dimension(header.getPreferredSize().width, 40));
        return table;
    }

    private JScrollPane createModernScrollPane(Component view) {
        JScrollPane sp = new JScrollPane(view);
        sp.setBorder(new LineBorder(borderSubtle, 1, true));
        sp.getViewport().setBackground(bgCard);
        return sp;
    }

    // ==================== CUSTOM JAVA2D WIDGETS & CHARTS ====================
    static class RoundedPanel extends JPanel {
        private final int radius;
        private final Color fillColor;
        private final Color strokeColor;

        public RoundedPanel(int radius, Color fillColor, Color strokeColor) {
            this.radius = radius;
            this.fillColor = fillColor;
            this.strokeColor = strokeColor;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(fillColor);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            if (strokeColor != null) {
                g2.setColor(strokeColor);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    class NavItemButton extends JButton {
        private boolean active = false;
        private boolean hovered = false;
        private final String iconType;

        public NavItemButton(String text, String iconType) {
            super(text);
            this.iconType = iconType;
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setHorizontalAlignment(SwingConstants.LEFT);
            setFont(new Font("SansSerif", Font.BOLD, 13));
            setCursor(new Cursor(Cursor.HAND_CURSOR));
            setBorder(new EmptyBorder(8, 38, 8, 12));

            addMouseListener(new MouseAdapter() {
                public void mouseEntered(MouseEvent e) { hovered = true; repaint(); }
                public void mouseExited(MouseEvent e) { hovered = false; repaint(); }
            });
        }

        public void setActive(boolean active) {
            this.active = active;
            setForeground(active ? textPrimary : textMuted);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            if (active) {
                g2.setColor(darkMode ? new Color(50, 53, 61) : new Color(236, 240, 246));
                g2.fillRoundRect(0, 1, getWidth() - 1, getHeight() - 2, 11, 11);
                g2.setColor(borderSubtle);
                g2.drawRoundRect(0, 1, getWidth() - 1, getHeight() - 2, 11, 11);
            } else if (hovered) {
                g2.setColor(darkMode ? new Color(40, 42, 48) : new Color(244, 246, 250));
                g2.fillRoundRect(0, 1, getWidth() - 1, getHeight() - 2, 11, 11);
            }

            // Crisp vector icon on the left
            g2.setColor(active ? ACCENT_EMERALD : textMuted);
            g2.setStroke(new BasicStroke(1.6f));
            int ix = 14, iy = (getHeight() - 14) / 2;
            switch (iconType) {
                case "grid":
                    g2.drawRoundRect(ix, iy, 6, 6, 2, 2);
                    g2.drawRoundRect(ix + 8, iy, 6, 6, 2, 2);
                    g2.drawRoundRect(ix, iy + 8, 6, 6, 2, 2);
                    g2.drawRoundRect(ix + 8, iy + 8, 6, 6, 2, 2);
                    break;
                case "sun":
                    g2.drawOval(ix + 3, iy + 3, 8, 8);
                    g2.drawLine(ix + 7, iy, ix + 7, iy + 2);
                    g2.drawLine(ix + 7, iy + 12, ix + 7, iy + 14);
                    g2.drawLine(ix, iy + 7, ix + 2, iy + 7);
                    g2.drawLine(ix + 12, iy + 7, ix + 14, iy + 7);
                    break;
                case "bolt":
                    g2.drawPolyline(new int[]{ix + 9, ix + 3, ix + 8, ix + 5}, new int[]{iy + 1, iy + 8, iy + 8, iy + 14}, 4);
                    break;
                case "plug":
                    g2.drawRoundRect(ix + 3, iy + 4, 8, 7, 3, 3);
                    g2.drawLine(ix + 5, iy + 1, ix + 5, iy + 4);
                    g2.drawLine(ix + 9, iy + 1, ix + 9, iy + 4);
                    break;
                case "chart":
                    g2.drawLine(ix + 2, iy + 12, ix + 2, iy + 7);
                    g2.drawLine(ix + 7, iy + 12, ix + 7, iy + 3);
                    g2.drawLine(ix + 12, iy + 12, ix + 12, iy + 5);
                    break;
                default:
                    g2.drawRoundRect(ix + 2, iy + 1, 10, 12, 2, 2);
                    g2.drawLine(ix + 4, iy + 5, ix + 10, iy + 5);
                    g2.drawLine(ix + 4, iy + 9, ix + 8, iy + 9);
                    break;
            }

            g2.dispose();
            super.paintComponent(g);
        }
    }

    static class BrandLogoBadge extends JComponent {
        public BrandLogoBadge() {
            setPreferredSize(new Dimension(34, 34));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(ACCENT_EMERALD);
            g2.fillRoundRect(0, 0, 34, 34, 10, 10);
            g2.setColor(Color.WHITE);
            g2.setFont(new Font("SansSerif", Font.BOLD, 18));
            g2.drawString("✦", 9, 24);
            g2.dispose();
        }
    }

    static class DarkModeSwitch extends JComponent {
        private final boolean on;

        public DarkModeSwitch(boolean on) {
            this.on = on;
            setPreferredSize(new Dimension(40, 22));
            setCursor(new Cursor(Cursor.HAND_CURSOR));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(on ? ACCENT_EMERALD : new Color(180, 186, 196));
            g2.fillRoundRect(0, 1, 38, 20, 20, 20);
            g2.setColor(Color.WHITE);
            int knobX = on ? 20 : 3;
            g2.fillOval(knobX, 3, 16, 16);
            g2.dispose();
        }
    }

    class DonutChartPanel extends JPanel {
        private double solar = 1, wind = 1;

        public DonutChartPanel() { setOpaque(false); }

        public void setValues(double s, double w) { this.solar = s; this.wind = w; repaint(); }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            double total = solar + wind;
            if (total <= 0) {
                g2.setColor(textMuted);
                g2.drawString("No generation data available", 20, getHeight() / 2);
                g2.dispose();
                return;
            }

            int size = Math.min(getWidth() / 2, getHeight() - 24);
            size = Math.max(120, size);
            int x = 24, y = (getHeight() - size) / 2;
            int solarAngle = (int) Math.round((solar / total) * 360);

            g2.setColor(ACCENT_AMBER);
            g2.fillArc(x, y, size, size, 90, -solarAngle);
            g2.setColor(ACCENT_BLUE);
            g2.fillArc(x, y, size, size, 90 - solarAngle, -(360 - solarAngle));

            // Donut cutout matching card surface
            int inner = (int) (size * 0.58);
            int ix = x + (size - inner) / 2;
            int iy = y + (size - inner) / 2;
            g2.setColor(bgCard);
            g2.fillOval(ix, iy, inner, inner);

            // Center total readout
            g2.setColor(textPrimary);
            g2.setFont(new Font("SansSerif", Font.BOLD, 14));
            String centerTxt = String.format("%.0f kWh", total);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(centerTxt, x + (size - fm.stringWidth(centerTxt)) / 2, y + size / 2 + 5);

            // Legend on right
            int lx = x + size + 28;
            int ly = y + size / 2 - 26;

            g2.setColor(ACCENT_AMBER);
            g2.fillRoundRect(lx, ly, 12, 12, 4, 4);
            g2.setColor(textPrimary);
            g2.setFont(new Font("SansSerif", Font.BOLD, 13));
            g2.drawString(String.format("Solar  (%.0f%%)", (solar / total) * 100), lx + 20, ly + 11);
            g2.setColor(textMuted);
            g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
            g2.drawString(String.format("%.1f kWh", solar), lx + 20, ly + 28);

            g2.setColor(ACCENT_BLUE);
            g2.fillRoundRect(lx, ly + 48, 12, 12, 4, 4);
            g2.setColor(textPrimary);
            g2.setFont(new Font("SansSerif", Font.BOLD, 13));
            g2.drawString(String.format("Wind  (%.0f%%)", (wind / total) * 100), lx + 20, ly + 59);
            g2.setColor(textMuted);
            g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
            g2.drawString(String.format("%.1f kWh", wind), lx + 20, ly + 76);

            g2.dispose();
        }
    }

    class BarChartPanel extends JPanel {
        private Map<String, Double> data = new LinkedHashMap<>();
        private final Color barColor;

        public BarChartPanel(Color c) { this.barColor = c; setOpaque(false); }

        public void setData(Map<String, Double> d) { this.data = d; repaint(); }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (data.isEmpty()) return;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            double max = data.values().stream().mapToDouble(v -> v).max().orElse(1);
            int pad = 32, w = getWidth() - 2 * pad, h = getHeight() - 2 * pad;

            // Subtle horizontal gridlines
            g2.setColor(borderSubtle);
            for (int step = 0; step <= 3; step++) {
                int gy = pad + (h * step) / 3;
                g2.drawLine(pad, gy, pad + w, gy);
            }

            int slot = w / data.size();
            int barW = Math.min(34, Math.max(14, slot - 18));
            int i = 0;
            for (Map.Entry<String, Double> e : data.entrySet()) {
                int bh = (int) ((e.getValue() / max) * (h - 18));
                int bx = pad + i * slot + (slot - barW) / 2;
                int by = pad + h - bh;

                g2.setColor(barColor);
                g2.fillRoundRect(bx, by, barW, bh, 8, 8);

                g2.setColor(textMuted);
                g2.setFont(new Font("SansSerif", Font.BOLD, 10));
                g2.drawString(String.format("%.0f", e.getValue()), bx, by - 5);
                g2.drawString(e.getKey(), bx, pad + h + 15);
                i++;
            }
            g2.dispose();
        }
    }

    class DualBarChartPanel extends JPanel {
        private Map<String, Double> s1 = new TreeMap<>(), s2 = new TreeMap<>();
        private final String l1, l2;
        private final Color c1, c2;

        public DualBarChartPanel(String l1, Color c1, String l2, Color c2) {
            this.l1 = l1; this.c1 = c1; this.l2 = l2; this.c2 = c2;
            setOpaque(false);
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

            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            double max = 1;
            for (String k : keys) {
                max = Math.max(max, Math.max(s1.getOrDefault(k, 0.0), s2.getOrDefault(k, 0.0)));
            }
            int pad = 36, w = getWidth() - 2 * pad, h = getHeight() - 2 * pad;

            g2.setColor(borderSubtle);
            for (int step = 0; step <= 3; step++) {
                int gy = pad + (h * step) / 3;
                g2.drawLine(pad, gy, pad + w, gy);
            }

            int slot = w / keys.size();
            int bw = Math.min(20, Math.max(10, (slot - 14) / 2));
            int i = 0;
            for (String k : keys) {
                double v1 = s1.getOrDefault(k, 0.0), v2 = s2.getOrDefault(k, 0.0);
                int h1 = (int) ((v1 / max) * (h - 24));
                int h2 = (int) ((v2 / max) * (h - 24));
                int x = pad + i * slot + (slot - (bw * 2 + 3)) / 2;

                g2.setColor(c1);
                g2.fillRoundRect(x, pad + h - h1, bw, h1, 6, 6);
                g2.setColor(c2);
                g2.fillRoundRect(x + bw + 3, pad + h - h2, bw, h2, 6, 6);

                g2.setColor(textMuted);
                g2.setFont(new Font("SansSerif", Font.BOLD, 10));
                g2.drawString(k, x, pad + h + 15);
                i++;
            }

            g2.setColor(c1); g2.fillRoundRect(pad, 6, 11, 11, 4, 4);
            g2.setColor(textPrimary); g2.setFont(new Font("SansSerif", Font.BOLD, 11));
            g2.drawString(l1, pad + 16, 16);

            g2.setColor(c2); g2.fillRoundRect(pad + 100, 6, 11, 11, 4, 4);
            g2.setColor(textPrimary); g2.drawString(l2, pad + 116, 16);
            g2.dispose();
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {}
            new EnergyMonitorGUI().setVisible(true);
        });
    }
}