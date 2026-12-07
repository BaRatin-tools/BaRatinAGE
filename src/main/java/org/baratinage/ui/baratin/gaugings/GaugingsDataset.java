package org.baratinage.ui.baratin.gaugings;

import java.awt.Color;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.baratinage.AppSetup;
import org.baratinage.ui.bam.IPlotDataProvider;
import org.baratinage.ui.commons.AbstractDataset;
import org.baratinage.ui.plot.PlotItem;
import org.baratinage.ui.plot.PlotPoints;
import org.baratinage.utils.Arr;
import org.baratinage.utils.ConsoleLogger;
import org.baratinage.utils.DateTime;
import org.baratinage.utils.Misc;
import org.baratinage.utils.perf.TimedActions;

public class GaugingsDataset extends AbstractDataset implements IPlotDataProvider {

  private static final String STAGE = "stage";
  private static final String DISCHARGE = "discharge";
  private static final String DISCHARGE_U = "dischargePercentUncertainty";
  private static final String DISCHARGE_STD = "dischargeStd";
  private static final String DISCHARGE_LOW = "dischargeLow";
  private static final String DISCHARGE_HIGH = "dischargeHigh";
  private static final String STAGE_U = "stageAbsoluteUncertainty";
  private static final String STAGE_STD = "stageStd";
  private static final String STAGE_LOW = "stageLow";
  private static final String STAGE_HIGH = "stageHigh";
  private static final String STATE = "active";
  private static final String DATETIME = "dateTime";
  private static final String PERIOD = "period_%s";

  private boolean[] state;
  private LocalDateTime[] datetime;
  private LinkedHashMap<String, int[]> periodSetIndices;

  private final Map<String, double[]> derived = new HashMap<>();
  private final Map<String, double[]> gaugingsTrue = new HashMap<>();
  private final Map<String, double[]> gaugingsFalse = new HashMap<>();

  public static GaugingsDataset buildGaugingsDataset(
      String name,
      double[] stage,
      double[] discharge,
      double[] dischargePercentUncertainty,
      boolean[] active,
      LocalDateTime[] datetime,
      double[] stageAbsoluteUncertainty) {
    return buildGaugingsDataset(
        name,
        stage,
        discharge,
        dischargePercentUncertainty,
        active,
        datetime,
        stageAbsoluteUncertainty,
        null);
  }

  public static GaugingsDataset buildGaugingsDataset(
      String name,
      double[] stage,
      double[] discharge,
      double[] dischargePercentUncertainty,
      boolean[] active,
      LocalDateTime[] datetime,
      double[] stageAbsoluteUncertainty,
      LinkedHashMap<String, int[]> periodSetIndices) {

    if (active == null) {
      active = new boolean[stage.length];
      for (int k = 0; k < stage.length; k++) {
        active[k] = true;
      }
    }

    List<String> headersList = new ArrayList<>();
    List<double[]> columnsList = new ArrayList<>();

    headersList.add(STAGE);
    columnsList.add(stage);

    headersList.add(DISCHARGE);
    columnsList.add(discharge);

    headersList.add(DISCHARGE_U);
    columnsList.add(dischargePercentUncertainty);

    headersList.add(STATE);
    columnsList.add(Arr.toDouble(active));

    if (datetime != null) {
      headersList.add(DATETIME);
      columnsList.add(DateTime.dateTimeToDoubleArray(datetime));
    }

    if (stageAbsoluteUncertainty != null) {
      headersList.add(STAGE_U);
      columnsList.add(stageAbsoluteUncertainty);
    }

    if (periodSetIndices != null) {
      for (Map.Entry<String, int[]> e : periodSetIndices.entrySet()) {
        headersList.add(PERIOD.formatted(e.getKey()));
        columnsList.add(periodIndicesToDoubles(e.getValue()));
      }
    }

    GaugingsDataset gds =
        new GaugingsDataset(
            name,
            active,
            datetime,
            periodSetIndices,
            headersList.toArray(String[]::new),
            columnsList.toArray(double[][]::new));

    return gds;
  }

  public static GaugingsDataset buildGaugingsDataset(String name, String hashString) {
    return new GaugingsDataset(name, hashString);
  }

  private GaugingsDataset(
      String name,
      boolean[] active,
      LocalDateTime[] datetime,
      LinkedHashMap<String, int[]> periodSetIndices,
      String[] headers,
      double[]... columns) {
    super(name, headers, columns);
    this.state = active;
    this.datetime = datetime;
    this.periodSetIndices = periodSetIndices;
    updateDerivedValues();
  }

  private GaugingsDataset(String name, String hashString) {
    super(name, hashString);

    double[] state = getColumn(STATE);
    this.state = Arr.toBoolean(state);
    double[] datetime = getColumn(DATETIME);
    this.datetime = datetime == null ? null : DateTime.doubleToDateTimeArray(datetime);

    String[] periodHeaders =
        Stream.of(getHeaders())
            .map(h -> Misc.getTemplateData(PERIOD, h))
            .filter(h -> h != null)
            .toArray(String[]::new);
    if (periodHeaders.length > 0) {
      periodSetIndices = new LinkedHashMap<>();
      for (String h : periodHeaders) {
        double[] dv = getColumn(PERIOD.formatted(h));
        periodSetIndices.put(h, periodDoublesToIndices(dv));
      }
    }

    // for back compatibility
    super.renameColumn("stagePercentUncertainty", STAGE_U);

    updateDerivedValues();
  }

  private void updateDerivedValues() {

    // build derived arrays
    double[] q = getColumn(DISCHARGE);
    double[] u = getColumn(DISCHARGE_U);
    double[] std = getStdRelative(q, u);
    double[][] env = getEnv(q, std);

    derived.clear();
    derived.put(DISCHARGE_STD, std);
    derived.put(DISCHARGE_LOW, env[0]);
    derived.put(DISCHARGE_HIGH, env[1]);

    double[] uh = getColumn(STAGE_U);
    if (uh != null) {
      double[] h = getColumn(STAGE);
      double[] stdh = getStdAbsolute(uh);
      double[][] envh = getEnv(h, stdh);
      derived.put(STAGE_STD, stdh);
      derived.put(STAGE_LOW, envh[0]);
      derived.put(STAGE_HIGH, envh[1]);
    }

    // build derived arrays depending on the true/false state
    gaugingsTrue.clear();
    gaugingsFalse.clear();

    int[] tfn = getTrueFalseLengths(this.state);

    for (String header : getHeaders()) {
      double[] v = getColumn(header);
      double[][] tf = getTrueFalse(this.state, v, tfn[0], tfn[1]);
      gaugingsTrue.put(header, tf[0]);
      gaugingsFalse.put(header, tf[1]);
    }

    for (String header : derived.keySet()) {
      double[] v = derived.get(header);
      double[][] tf = getTrueFalse(this.state, v, tfn[0], tfn[1]);
      gaugingsTrue.put(header, tf[0]);
      gaugingsFalse.put(header, tf[1]);
    }
  }

  private static double[] getStdAbsolute(double[] u) {
    double[] std = new double[u.length];
    for (int k = 0; k < u.length; k++) {
      std[k] = u[k] / 2;
    }
    return std;
  }

  private static double[] getStdRelative(double[] v, double[] u) {
    double[] std = new double[v.length];
    for (int k = 0; k < v.length; k++) {
      std[k] = v[k] * u[k] / 100 / 2;
    }
    return std;
  }

  private static double[][] getEnv(double[] v, double[] std) {
    double[][] env = new double[2][v.length];
    for (int k = 0; k < v.length; k++) {
      double halfUncertaintyInterval = std[k] * 2;
      env[0][k] = v[k] - halfUncertaintyInterval;
      env[1][k] = v[k] + halfUncertaintyInterval;
    }
    return env;
  }

  private static double[][] getTrueFalse(boolean[] state, double[] values, int nTrue, int nFalse) {
    double[] trueValues = new double[nTrue];
    double[] falseValues = new double[nFalse];
    for (int k = 0, kTrue = 0, kFalse = 0; k < state.length; k++) {
      if (state[k]) {
        trueValues[kTrue++] = values[k];
      } else {
        falseValues[kFalse++] = values[k];
      }
    }

    return new double[][] {trueValues, falseValues};
  }

  private static int[] getTrueFalseLengths(boolean[] state) {
    int n = state.length;
    int nTrue = 0;
    for (boolean a : state) if (a) nTrue++;
    int nFalse = n - nTrue;
    return new int[] {nTrue, nFalse};
  }

  // FIXME: the two following static method could be moved in utils.Arr ?

  private static double[] periodIndicesToDoubles(int[] indices) {
    double[] out = new double[indices.length];
    for (int k = 0; k < indices.length; k++) {
      out[k] = indices[k] == AppSetup.CONFIG.INT_MISSING_VALUE ? Double.NaN : indices[k];
    }
    return out;
  }

  private static int[] periodDoublesToIndices(double[] values) {
    int[] out = new int[values.length];
    for (int k = 0; k < values.length; k++) {
      out[k] = Double.isNaN(values[k]) ? AppSetup.CONFIG.INT_MISSING_VALUE : (int) values[k];
    }
    return out;
  }

  public boolean containsMissingValues() {
    // FIXME: I might need to filter the columns checked
    // since caller doesn't care about some of the columns
    // such as period indices columns
    for (String columnName : gaugingsTrue.keySet()) {
      double[] column = gaugingsTrue.get(columnName);
      for (int row = 0; row < column.length; row++) {
        if (Double.isNaN(column[row])) {
          return true;
        }
      }
    }
    return false;
  }

  public void updateActiveStateValues(Boolean[] newValues) {
    if (newValues.length != getNumberOfRows()) {
      ConsoleLogger.error(
          "Cannot update active state values because the numbers of rows don't match!");
      return;
    }
    double[] d = getColumn(STATE);
    for (int k = 0; k < getNumberOfRows(); k++) {
      d[k] = newValues[k] ? 1d : 0d;
      this.state[k] = newValues[k];
    }
    writeDataFile();
    updateDerivedValues();
  }

  public GaugingData getGauging(int index) {
    if (index < 0 || index >= getNumberOfRows()) {
      return null;
    }
    GaugingData g = new GaugingData();
    g.stage = getColumn(STAGE)[index];
    g.discharge = getColumn(DISCHARGE)[index];
    g.dischargeUncertainty = getColumn(DISCHARGE_U)[index];
    g.isActive = state[index];
    double[] stageUncertainty = getColumn(STAGE_U);
    if (stageUncertainty != null) {
      g.stageUncertainty = stageUncertainty[index];
    }
    if (datetime != null) {
      g.dataTime = datetime[index];
    }
    if (periodSetIndices != null) {
      g.periodSetIndices = new LinkedHashMap<>();
      for (Map.Entry<String, int[]> e : periodSetIndices.entrySet()) {
        int v = e.getValue()[index];
        // FIXME: should not be needed? missing value is not allowed.
        g.periodSetIndices.put(e.getKey(), v == AppSetup.CONFIG.INT_MISSING_VALUE ? null : v);
      }
    }
    return g;
  }

  public void deleteGaugings(List<Integer> indices) {
    // datetime
    double[] oldValues = getColumn(DATETIME);
    if (oldValues != null) {
      double[] newValues = Arr.removeElements(oldValues, indices);
      setColumn(DATETIME, newValues);
      datetime = Arr.removeElements(datetime, indices);
    }
    // stage
    double[] stage = getColumn(STAGE);
    double[] newStage = Arr.removeElements(stage, indices);
    setColumn(STAGE, newStage);
    // dicharge uncertainty
    double[] stageUncertainty = getColumn(STAGE_U);
    if (stageUncertainty != null) {
      double[] newStageUncertainty = Arr.removeElements(stageUncertainty, indices);
      setColumn(STAGE_U, newStageUncertainty);
    }
    // discharge
    double[] discharge = getColumn(DISCHARGE);
    double[] newDischarge = Arr.removeElements(discharge, indices);
    setColumn(DISCHARGE, newDischarge);
    // discharge uncertainty
    double[] dischargeUncertainty = getColumn(DISCHARGE_U);
    double[] newDischargeUncertainty = Arr.removeElements(dischargeUncertainty, indices);
    setColumn(DISCHARGE_U, newDischargeUncertainty);
    // state
    state = Arr.removeElements(state, indices);
    double[] stateDouble = getColumn(STATE);
    double[] newStateDouble = Arr.removeElements(stateDouble, indices);
    setColumn(STATE, newStateDouble);
    // period set indices
    if (periodSetIndices != null) {
      for (String name : periodSetIndices.keySet()) {
        double[] col = getColumn(PERIOD.formatted(name));
        if (col == null) continue; // FIXME: not needed, should not happen
        double[] newCol = Arr.removeElements(col, indices);
        setColumn(PERIOD.formatted(name), newCol);
        int[] intCol = periodSetIndices.get(name);
        int[] newIntCol = Arr.removeElements(intCol, indices);
        periodSetIndices.put(name, newIntCol);
      }
    }

    writeDataFile();
    updateDerivedValues();
    fireGaugingDeletedListeners(indices);
  }

  public void addGauging(GaugingData gauging) {
    // datetime
    double[] oldValues = getColumn(DATETIME);
    if (oldValues != null) {
      double[] newValues = Arr.push(oldValues, DateTime.dateTimeToDouble(gauging.dataTime));
      datetime = Arr.push(datetime, gauging.dataTime);
      setColumn(DATETIME, newValues);
    }
    // stage
    double[] stage = getColumn(STAGE);
    double[] newStage = Arr.push(stage, gauging.stage);
    setColumn(STAGE, newStage);
    // dicharge uncertainty
    double[] stageUncertainty = getColumn(STAGE_U);
    if (stageUncertainty != null) {
      double[] newStageUncertainty = Arr.push(stageUncertainty, gauging.stageUncertainty);
      setColumn(STAGE_U, newStageUncertainty);
    }
    // discharge
    double[] discharge = getColumn(DISCHARGE);
    double[] newDischarge = Arr.push(discharge, gauging.discharge);
    setColumn(DISCHARGE, newDischarge);
    // discharge uncertainty
    double[] dischargeUncertainty = getColumn(DISCHARGE_U);
    double[] newDischargeUncertainty = Arr.push(dischargeUncertainty, gauging.dischargeUncertainty);
    setColumn(DISCHARGE_U, newDischargeUncertainty);
    // state
    state = Arr.push(state, gauging.isActive);
    double[] stateDouble = getColumn(STATE);
    double[] newStateDouble = Arr.push(stateDouble, gauging.isActive ? 1 : 0);
    setColumn(STATE, newStateDouble);
    // period sets
    if (periodSetIndices != null) {
      for (String name : periodSetIndices.keySet()) {
        Integer v = gauging.periodSetIndices == null ? null : gauging.periodSetIndices.get(name);
        String header = PERIOD.formatted(name);
        double[] newDouble = Arr.push(getColumn(header), v == null ? Double.NaN : (double) v);
        int[] newInt =
            Arr.push(periodSetIndices.get(name), v == null ? AppSetup.CONFIG.INT_MISSING_VALUE : v);
        setColumn(header, newDouble);
        periodSetIndices.put(name, newInt);
      }
    }
    writeDataFile();
    updateDerivedValues();
    fireGaugingAddedListeners(gauging, newStage.length - 1);
  }

  public void updateGauging(int index, GaugingData gauging) {
    if (index < 0 || index >= getNumberOfRows()) {
      return;
    }
    if (gauging.dataTime != null) {
      double[] datetimeAsDouble = getDateTimeAsDouble();
      if (getDateTimeAsDouble() != null) {
        datetime[index] = gauging.dataTime;
        datetimeAsDouble[index] = DateTime.dateTimeToDouble(gauging.dataTime);
      }
    }
    if (gauging.stage != null) {
      double[] values = getStageValues();
      values[index] = gauging.stage;
    }
    if (gauging.stageUncertainty != null) {
      double[] values = getStageAbsoluteUncertainty();
      if (values != null) {
        values[index] = gauging.stageUncertainty;
      }
    }
    if (gauging.discharge != null) {
      double[] values = getDischargeValues();
      values[index] = gauging.discharge;
    }
    if (gauging.dischargeUncertainty != null) {
      double[] values = getDischargePercentUncertainty();
      values[index] = gauging.dischargeUncertainty;
    }
    if (gauging.isActive != null) {
      double[] stateAsDouble = getStateAsDouble();
      stateAsDouble[index] = gauging.isActive ? 1 : 0;
      state[index] = gauging.isActive;
    }
    if (gauging.periodSetIndices != null && periodSetIndices != null) {
      for (Map.Entry<String, Integer> e : gauging.periodSetIndices.entrySet()) {
        int[] intValues = periodSetIndices.get(e.getKey());
        double[] doubleValues = getColumn(PERIOD.formatted(e.getKey()));
        if (intValues != null && doubleValues != null && e.getValue() != null) {
          intValues[index] = e.getValue();
          doubleValues[index] = e.getValue();
        }
      }
    }
    writeDataFile();
    updateDerivedValues();
    fireGaugingModifiedListeners(gauging, index);
  }

  @Override
  protected void writeDataFile() {
    TimedActions.throttle(
        "gauging_dataset_write_filre",
        AppSetup.CONFIG.THROTTLED_DELAY_MS,
        () -> {
          super.writeDataFile();
        });
  }

  public static interface IGaugingDatasetChangeListener {
    public void onGaugingModified(int index, GaugingData g);

    public void onGaugingAdded(int index, GaugingData g);

    public void onGaugingsDeleted(List<Integer> indices);
  }

  private final List<IGaugingDatasetChangeListener> changeListeners = new ArrayList<>();

  public void addChangeListener(IGaugingDatasetChangeListener l) {
    changeListeners.add(l);
  }

  public void removeChangeListener(IGaugingDatasetChangeListener l) {
    changeListeners.remove(l);
  }

  private void fireGaugingAddedListeners(GaugingData g, int index) {
    for (IGaugingDatasetChangeListener l : changeListeners) {
      l.onGaugingAdded(index, g);
    }
  }

  private void fireGaugingDeletedListeners(List<Integer> indices) {
    for (IGaugingDatasetChangeListener l : changeListeners) {
      l.onGaugingsDeleted(indices);
    }
  }

  private void fireGaugingModifiedListeners(GaugingData g, int index) {
    for (IGaugingDatasetChangeListener l : changeListeners) {
      l.onGaugingModified(index, g);
    }
  }

  public double[] getStageValues() {
    return getColumn(STAGE);
  }

  public double[] getStageAbsoluteUncertainty() {
    return getColumn(STAGE_U);
  }

  public double[] getStageStdUncertainty() {
    return derived.containsKey(STAGE_STD) ? derived.get(STAGE_STD) : null;
  }

  public double[] getDischargeValues() {
    return getColumn(DISCHARGE);
  }

  public double[] getDischargePercentUncertainty() {
    return getColumn(DISCHARGE_U);
  }

  public double[] getDischargeStdUncertainty() {
    return derived.get(DISCHARGE_STD);
  }

  public double[] getStateAsDouble() {
    return getColumn(STATE);
  }

  public double[] getDateTimeAsDouble() {
    return getColumn(DATETIME);
  }

  public boolean[] getStateAsBoolean() {
    return state;
  }

  public LocalDateTime[] getDateTime() {
    return datetime;
  }

  public double[] getActiveStageValues() {
    return gaugingsTrue.get(STAGE);
  }

  public double[] getActiveStageStdUncertainty() {
    return gaugingsTrue.containsKey(STAGE_STD) ? gaugingsTrue.get(STAGE_STD) : null;
  }

  public double[] getActiveDischargeValues() {
    return gaugingsTrue.get(DISCHARGE);
  }

  public double[] getActiveDischargeStdUncertainty() {
    return gaugingsTrue.get(DISCHARGE_STD);
  }

  public double[] getActiveDateTimeAsDouble() {
    return gaugingsTrue.get(DATETIME);
  }

  public List<double[]> getStageUncertaintyInterval() {
    List<double[]> uncertaintyInterval = new ArrayList<>();
    uncertaintyInterval.add(derived.get(DISCHARGE_LOW));
    uncertaintyInterval.add(derived.get(DISCHARGE_HIGH));
    return uncertaintyInterval;
  }

  public List<double[]> getDischargeUncertaintyInterval() {
    List<double[]> uncertaintyInterval = new ArrayList<>();
    uncertaintyInterval.add(derived.get(DISCHARGE_LOW));
    uncertaintyInterval.add(derived.get(DISCHARGE_HIGH));
    return uncertaintyInterval;
  }

  public Map<String, int[]> getPeriodSetIndices() {
    return periodSetIndices;
  }

  public List<double[]> getPeriodSetIndicesAsDouble() {
    return getPeriodSetIndicesAsDouble(null);
  }

  public List<double[]> getPeriodSetIndicesAsDouble(List<String> periodSetNames) {
    List<double[]> indices = new ArrayList<>();
    if (periodSetIndices == null) {
      return indices;
    }
    if (periodSetNames == null) {
      periodSetNames = new ArrayList<>(periodSetIndices.keySet());
    } else {
      // avoid duplicates
      periodSetNames = new ArrayList<>(new LinkedHashSet<>(periodSetNames));
    }
    for (String name : periodSetNames) {
      if (!periodSetIndices.containsKey(name)) {
        ConsoleLogger.error("Unknown period set '%s'".formatted(name));
        continue;
      }
      double[] col = gaugingsTrue.get(PERIOD.formatted(name));
      if (col == null) {
        ConsoleLogger.error("Unknown period set column '%s'".formatted(name));
        continue;
      }
      indices.add(col);
    }
    return indices;
  }

  @Override
  @Deprecated
  public HashMap<String, PlotItem> getPlotItems() {

    PlotPoints activeGaugingsPoints =
        new PlotPoints(
            "active gaugings",
            gaugingsTrue.get(STAGE),
            gaugingsTrue.get(STAGE),
            gaugingsTrue.get(STAGE),
            gaugingsTrue.get(DISCHARGE),
            gaugingsTrue.get(DISCHARGE_LOW),
            gaugingsTrue.get(DISCHARGE_HIGH),
            AppSetup.COLORS.GAUGING);

    PlotPoints inactiveGaugingsPoints =
        new PlotPoints(
            "inactive gaugings",
            gaugingsFalse.get(STAGE),
            gaugingsFalse.get(STAGE),
            gaugingsFalse.get(STAGE),
            gaugingsFalse.get(DISCHARGE),
            gaugingsFalse.get(DISCHARGE_LOW),
            gaugingsFalse.get(DISCHARGE_HIGH),
            AppSetup.COLORS.DISCARDED_GAUGING);

    HashMap<String, PlotItem> results = new HashMap<>();
    results.put("active_gaugings", activeGaugingsPoints);
    results.put("inactive_gaugings", inactiveGaugingsPoints);
    return results;
  }

  public static enum PlotType {
    Qh,
    hQ,
    Qt,
    ht
  }

  public PlotPoints getPlotPoints(PlotType plotType) {
    return getPlotPoints(plotType, null);
  }

  public PlotPoints getPlotPoints(PlotType plotType, Boolean active) {

    boolean hasStageUncertainty = getColumn(STAGE_U) != null;

    double[] time = getColumn(DATETIME);
    double[] stage = getColumn(STAGE);
    double[] stageLow = hasStageUncertainty ? derived.get(STAGE_LOW) : stage;
    double[] stageHigh = hasStageUncertainty ? derived.get(STAGE_HIGH) : stage;
    double[] discharge = getColumn(DISCHARGE);
    double[] dischargeLow = derived.get(DISCHARGE_LOW);
    double[] dischargeHigh = derived.get(DISCHARGE_HIGH);
    String lgd = "gaugings";
    Color clr = AppSetup.COLORS.GAUGING;

    if (active != null) {
      Map<String, double[]> data = active ? gaugingsTrue : gaugingsFalse;
      clr = active ? AppSetup.COLORS.GAUGING : AppSetup.COLORS.DISCARDED_GAUGING;
      lgd = active ? "active gaugings" : "inactive gaugings";
      time = data.get(DATETIME);
      stage = data.get(STAGE);
      stageLow = hasStageUncertainty ? data.get(STAGE_LOW) : stage;
      stageHigh = hasStageUncertainty ? data.get(STAGE_HIGH) : stage;
      discharge = data.get(DISCHARGE);
      dischargeLow = data.get(DISCHARGE_LOW);
      dischargeHigh = data.get(DISCHARGE_HIGH);
    }

    double[] x = stage;
    double[] xL = stageLow;
    double[] xH = stageHigh;
    double[] y = discharge;
    double[] yL = dischargeLow;
    double[] yH = dischargeHigh;

    if (plotType.equals(PlotType.hQ)) {
      double[] z = x;
      double[] zL = xL;
      double[] zH = xH;
      x = y;
      xL = yL;
      xH = yH;
      y = z;
      yL = zL;
      yH = zH;
    } else if (plotType.equals(PlotType.Qt) || plotType.equals(PlotType.ht)) {
      x = DateTime.dateTimeDoubleToSecondsDouble(time);
      xL = x;
      xH = x;
      if (plotType.equals(PlotType.ht)) {
        y = stage;
        yL = stageLow;
        yH = stageHigh;
      }
    }

    return new PlotPoints(lgd, x, xL, xH, y, yL, yH, clr);
  }
}
