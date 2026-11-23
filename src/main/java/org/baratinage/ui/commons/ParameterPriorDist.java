package org.baratinage.ui.commons;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Supplier;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JLabel;
import javax.swing.JPopupMenu;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.baratinage.AppSetup;
import org.baratinage.jbam.AbstractParameter;
import org.baratinage.jbam.DistributionType;
import org.baratinage.jbam.Parameter;
import org.baratinage.jbam.VariableParameter;
import org.baratinage.translation.T;
import org.baratinage.ui.commons.variable_parameter.PeriodSetsPanel;
import org.baratinage.ui.commons.variable_parameter.SimplePeriodSetPanel;
import org.baratinage.ui.component.BorderlessButton;
import org.baratinage.ui.component.EquationLabel;
import org.baratinage.ui.component.SimpleComboBox;
import org.baratinage.ui.container.SimpleGridPanel;
import org.baratinage.utils.ConsoleLogger;
import org.json.JSONArray;
import org.json.JSONObject;

public class ParameterPriorDist {

  public final String bamName;

  // row factory, chosen by the parameterisation (distribution or mean/uncertainty)
  protected final Supplier<ParameterPriorRow> rowFactory;

  // constant parameter (the default)
  protected final ParameterPriorRow constantParameter;

  // variable parameter
  protected SimplePeriodSetPanel currentPeriodSet = null;
  private final List<SimplePeriodSetPanel> allPeriodSets = new ArrayList<>();

  protected PeriodSetsPanel periodSetsSource = null;
  protected final SimpleComboBox periodSetCombobox = new SimpleComboBox();
  protected final List<ParameterPriorRow> variableSubParameters;

  // supported distribution types, per mode: one list for a constant parameter,
  // another one for a variable (period-dependent) parameter
  private List<DistributionType> constantDistTypes = List.of(DistributionType.values());
  private List<DistributionType> varParDistTypes =
      Arrays.stream(DistributionType.values()).filter(dt -> dt != DistributionType.FIXED).toList();

  // menu
  protected final JButton menuButton = new BorderlessButton();
  protected final JPopupMenu contextMenu = new JPopupMenu();
  protected final JCheckBoxMenuItem variableParameterBtn = new JCheckBoxMenuItem();
  protected final JCheckBoxMenuItem lockAllValuesBtn = new JCheckBoxMenuItem();
  protected final JCheckBoxMenuItem autoInitialValueBtn = new JCheckBoxMenuItem();

  // state
  private boolean isVariable = false;
  private boolean isEnabled = true;
  private boolean isLocked = false;
  private boolean canBeVariable = false;

  public ParameterPriorDist(String bamName) {
    this(bamName, true, ParameterPriorRow::new);
  }

  protected ParameterPriorDist(String bamName, boolean withAutoInitialValue) {
    this(bamName, withAutoInitialValue, ParameterPriorRow::new);
  }

  protected ParameterPriorDist(
      String bamName, boolean withAutoInitialValue, Supplier<ParameterPriorRow> rowFactory) {
    this.bamName = bamName;

    this.rowFactory = rowFactory;

    constantParameter = rowFactory.get();

    constantParameter.addChangeListener(l -> fireChangeListeners());

    variableSubParameters = new ArrayList<>();

    menuButton.setIcon(AppSetup.ICONS.MORE_DOTS);
    menuButton.addActionListener(l -> {
      contextMenu.show(menuButton, 0, menuButton.getHeight());
    });
    if (canBeVariable) {
      contextMenu.add(variableParameterBtn);
    }
    contextMenu.add(lockAllValuesBtn);
    if (withAutoInitialValue) {
      contextMenu.add(autoInitialValueBtn);
    }

    constantParameter.field.distributionCombobox.addChangeListener(l -> {
      variableSubParameters.forEach(
          p -> p.field.setDistributionType(constantParameter.field.getDistributionType()));
    });

    variableParameterBtn.addItemListener(l -> {
      isVariable = variableParameterBtn.isSelected();
      applySupportedDistTypes();
      onPeriodSetChange();
    });

    lockAllValuesBtn.addItemListener(l -> {
      isLocked = lockAllValuesBtn.isSelected();
      updateChildrenEnabledStates();
    });
    autoInitialValueBtn.addItemListener(l -> {
      constantParameter.setAutoInitialGuess(autoInitialValueBtn.isSelected());
      variableSubParameters.forEach(p -> p.setAutoInitialGuess(autoInitialValueBtn.isSelected()));
      updateChildrenEnabledStates();
    });

    periodSetCombobox.addChangeListener(l -> {
      int index = periodSetCombobox.getSelectedIndex();
      if (index == -1) {
        setPeriodSet(null);
        return;
      }
      if (index >= allPeriodSets.size()) {
        setPeriodSet(null);
        return;
      }
      setPeriodSet(allPeriodSets.get(index));
    });

    T.t(
        this,
        () -> {
          variableParameterBtn.setText(T.text("variable_parameter"));
          lockAllValuesBtn.setText(T.text("parameter_dist_lock"));
          autoInitialValueBtn.setText(T.text("parameter_dist_auto_initial"));
        });

    autoInitialValueBtn.setSelected(true);
  }

  // ************************************************************************
  // rows

  protected ParameterPriorRow createRow() {
    ParameterPriorRow row = rowFactory.get();
    row.addChangeListener(l -> fireChangeListeners());
    row.field.setSupportedDistribution(supportedDistTypes());
    initRowFromConstant(row);
    row.setAutoInitialGuess(autoInitialValueBtn.isSelected());
    return row;
  }

  protected void initRowFromConstant(ParameterPriorRow row) {
    row.field.setDistributionType(constantParameter.field.getDistributionType());
    row.field.setParameters(constantParameter.field.getParameters());
  }

  // ************************************************************************
  // period management

  private static SimplePeriodSetPanel findById(List<SimplePeriodSetPanel> sets, String id) {
    if (id == null) return null;
    for (SimplePeriodSetPanel ps : sets) {
      if (id.equals(ps.id)) return ps;
    }
    return null;
  }

  protected int getPeriodSetIndex(SimplePeriodSetPanel ps) {
    if (ps == null) {
      return -1;
    }
    return allPeriodSets.indexOf(ps);
  }

  private void setPeriodSet(SimplePeriodSetPanel ps) {
    if (ps != null) {
      int periodSetIndex = getPeriodSetIndex(ps);
      if (periodSetIndex == -1) {
        ConsoleLogger.error("Cannot set an unregistered PeriodSet");
        return;
      }
    }
    if (ps == currentPeriodSet) {
      return;
    }
    currentPeriodSet = ps;
    onPeriodSetChange();
  }

  public SimplePeriodSetPanel getPeriodSet() {
    return currentPeriodSet;
  }

  private void onPeriodSetChange() {
    // Note: I could trim the existing array here when the number of period
    // int n = currentPeriodSet == null ? 0 : currentPeriodSet.getNumberOfPeriods();
    // while (variableSubParameters.size() > n) {
    // variableSubParameters.remove(variableSubParameters.size() - 1);
    // }
    lastKnownPeriodCount = currentPeriodSet == null ? 0 : currentPeriodSet.getNumberOfPeriods();
    if (!isVariable()) {
      fireLayoutChangeListeners();
      return; // no point modifying anything.
    }
    if (currentPeriodSet == null) {
      fireChangeListeners();
      fireLayoutChangeListeners();
      return;
    }
    for (int k = 0; k < currentPeriodSet.getNumberOfPeriods(); k++) {
      ParameterPriorRow row;
      if (k >= variableSubParameters.size()) {
        row = createRow();
        variableSubParameters.add(row);
      } else {
        row = variableSubParameters.get(k);
      }
      row.label.setText(T.text("period_n", k + 1));
    }
    updateChildrenEnabledStates();
    fireChangeListeners();
    fireLayoutChangeListeners();
  }

  private final ChangeListener onPeriodSetSourceChange = _ -> onPeriodSetsChange();
  private int lastKnownPeriodCount = 0;

  private void onPeriodSetsChange() {
    List<SimplePeriodSetPanel> sets = periodSetsSource.getPeriodSets();

    boolean structureChanged = sets.size() != allPeriodSets.size();
    for (int k = 0; !structureChanged && k < sets.size(); k++) {
      structureChanged = sets.get(k) != allPeriodSets.get(k); // identity: equals() not overridden
    }

    // resolve BEFORE the list is replaced; returns the *new* object when panels were recreated
    currentPeriodSet = currentPeriodSet == null ? null : findById(sets, currentPeriodSet.id);

    allPeriodSets.clear();
    allPeriodSets.addAll(sets);

    if (structureChanged) {
      String[] items = new String[allPeriodSets.size()];
      for (int k = 0; k < items.length; k++) {
        SimplePeriodSetPanel ps = allPeriodSets.get(k);
        items[k] = ps.getLabelName();
      }
      periodSetCombobox.setItems(items, true);
      int index = getPeriodSetIndex(currentPeriodSet);
      periodSetCombobox.setSelectedItem(index, true);
    } else {
      for (int k = 0; k < allPeriodSets.size(); k++) {
        periodSetCombobox.setText(k, allPeriodSets.get(k).getLabelName());
      }
    }

    int n = currentPeriodSet == null ? 0 : currentPeriodSet.getNumberOfPeriods();
    if (structureChanged || n != lastKnownPeriodCount) onPeriodSetChange();
  }

  public void setPeriodSetSource(PeriodSetsPanel src) {
    if (periodSetsSource != null)
      periodSetsSource.removePeriodSetListChangeListener(onPeriodSetSourceChange);
    periodSetsSource = src;
    if (src != null) {
      src.addPeriodSetListChangeListener(onPeriodSetSourceChange);
      onPeriodSetsChange();
    }
  }

  // ************************************************************************
  // icon and labels

  public void setIcon(Icon icon) {
    constantParameter.icon.setIcon(icon);
  }

  public void setIcon(String text) {
    constantParameter.icon.setText(text);
  }

  public JLabel getIconLabel() {
    return constantParameter.icon;
  }

  public void setSymbolUnitLabels(String symbol, String unit) {
    constantParameter.symbolAndUnit.setLatexEquation(
        "%s \\quad [%s]"
            .formatted(EquationLabel.convertToLatex(symbol), EquationLabel.convertToLatex(unit)));
  }

  public void setNameLabel(String name) {
    constantParameter.label.setText(name);
  }

  public String getNameLabel() {
    return constantParameter.label.getText();
  }

  public JLabel getSymbolAndUnitLabel() {
    return constantParameter.symbolAndUnit;
  }

  // ************************************************************************
  // component states

  public void setEnabled(boolean enabled) {
    isEnabled = enabled;
    updateChildrenEnabledStates();
  }

  public boolean isEnabled() {
    return isEnabled;
  }

  public void setLock(boolean locked) {
    isLocked = locked;
    lockAllValuesBtn.setSelected(locked);
    updateChildrenEnabledStates();
  }

  public boolean isLocked() {
    return isLocked;
  }

  public void setAsVariable(boolean variable) {
    if (variable && !canBeVariable) {
      return;
    }
    if (variableParameterBtn.isSelected() != variable) {
      variableParameterBtn.setSelected(variable);
    }
  }

  public boolean isVariable() {
    return isVariable;
  }

  public void setCanBeVariable(boolean canBeVariable) {
    if (this.canBeVariable == canBeVariable) {
      return;
    }
    this.canBeVariable = canBeVariable;
    if (canBeVariable) {
      if (contextMenu.getComponentIndex(variableParameterBtn) == -1) {
        contextMenu.insert(variableParameterBtn, 0);
      }
    } else {
      setAsVariable(false);
      contextMenu.remove(variableParameterBtn);
    }
    updateChildrenEnabledStates();
  }

  public boolean canBeVariable() {
    return canBeVariable;
  }

  private void updateChildrenEnabledStates() {
    boolean enabledState = !isLocked && isEnabled;

    menuButton.setEnabled(isEnabled);
    variableParameterBtn.setEnabled(canBeVariable && isEnabled && !isLocked);
    autoInitialValueBtn.setEnabled(isEnabled && !isLocked);

    constantParameter.setEnabled(enabledState);
    variableSubParameters.forEach(p -> p.setEnabled(enabledState));
    periodSetCombobox.setEnabled(enabledState);
  }

  // ************************************************************************
  // distribution

  // the distribution types supported by the current mode
  private List<DistributionType> supportedDistTypes() {
    return isVariable ? varParDistTypes : constantDistTypes;
  }

  // applies the supported distributions of the current mode to the constant
  // parameter and to the period rows
  private void applySupportedDistTypes() {
    List<DistributionType> distTypes = supportedDistTypes();
    constantParameter.field.setSupportedDistribution(distTypes);
    // the field always keeps a supported selection (falling back on the first
    // supported type) so the type can be propagated to the period rows
    DistributionType distType = constantParameter.field.getDistributionType();
    for (ParameterPriorRow row : variableSubParameters) {
      row.field.setSupportedDistribution(distTypes); // restrict first
      row.field.setDistributionType(distType); // then align the type
    }
  }

  private List<DistributionType> validatedTypes(DistributionType[] distributionTypes) {
    if (distributionTypes == null || distributionTypes.length == 0) {
      ConsoleLogger.error("Cannot set the supported distributions to an empty list");
      return null;
    }
    LinkedHashSet<DistributionType> uniqueTypes = new LinkedHashSet<>();
    for (DistributionType distType : distributionTypes) {
      if (distType != null) {
        uniqueTypes.add(distType);
      }
    }
    if (uniqueTypes.isEmpty()) {
      ConsoleLogger.error("Cannot set the supported distributions to a list of null values");
      return null;
    }
    return List.copyOf(uniqueTypes);
  }

  public void setVarParSupportedDistribution(DistributionType... distributionTypes) {
    List<DistributionType> validated = validatedTypes(distributionTypes);
    if (validated == null) {
      return;
    }
    varParDistTypes = validated;
    if (isVariable) {
      applySupportedDistTypes();
    }
  }

  public void setSupportedDistribution(DistributionType... distributionTypes) {
    List<DistributionType> validated = validatedTypes(distributionTypes);
    if (validated == null) {
      return;
    }
    constantDistTypes = validated;
    if (!isVariable) {
      applySupportedDistTypes();
    }
  }

  public void setSupportedDistribution(List<DistributionType> distributionTypes) {
    setSupportedDistribution(
        distributionTypes == null ? null : distributionTypes.toArray(new DistributionType[0]));
  }

  public List<DistributionType> getSupportedDistribution() {
    return constantDistTypes;
  }

  public List<DistributionType> getVarParSupportedDistribution() {
    return varParDistTypes;
  }

  public void setDistributionType(DistributionType distributionType) {
    constantParameter.field.setDistributionType(distributionType);
  }

  public DistributionType getDistributionType() {
    return constantParameter.field.getDistributionType();
  }

  // ************************************************************************
  // constant parameter

  public Double[] getDistributionParameters() {
    return constantParameter.field.getParameters();
  }

  public Double getInitialGuess() {
    return constantParameter.initialGuess.getDoubleValue();
  }

  public void setDistributionParameters(Double[] values) {
    constantParameter.field.setParameters(values);
  }

  public void setInitialGuess(Double value) {
    constantParameter.initialGuess.setValue(value);
  }

  public void fromGaussian(Double mean, Double std) {
    constantParameter.field.setDistributionType(DistributionType.GAUSSIAN);
    constantParameter.field.setParameters(new Double[] {mean, std});
    constantParameter.initialGuess.setValue(mean);
    setAsVariable(false);
  }

  // ************************************************************************
  // variable parameter

  public void fromGaussian(
      SimplePeriodSetPanel periodSet, Double[] meanValues, Double[] stdValues) {
    periodSet = periodSet == null ? null : findById(allPeriodSets, periodSet.id);
    int periodSetIndex = getPeriodSetIndex(periodSet);
    if (periodSetIndex == -1) {
      ConsoleLogger.error(
          "Cannot set a parameter prior panel with a period set not found in the period set"
              + " source");
      return;
    }
    periodSetCombobox.setSelectedItem(periodSetIndex, true);
    setPeriodSet(periodSet);
    int n = periodSet.getNumberOfPeriods();
    if (meanValues.length != n || stdValues.length != n) {
      ConsoleLogger.error(
          "Cannot set a parameter prior panel if the number of mean/std don't match the number of"
              + " periods");
      return;
    }
    setAsVariable(true);
    for (int k = 0; k < n; k++) {
      ParameterPriorRow row;
      if (k >= variableSubParameters.size()) {
        row = createRow();
        variableSubParameters.add(row);
      } else {
        row = variableSubParameters.get(k);
      }
      row.field.setDistributionType(DistributionType.GAUSSIAN);
      row.field.setParameters(new Double[] {meanValues[k], stdValues[k]});
      row.initialGuess.setValue(meanValues[k]);
    }
  }

  // ************************************************************************
  // reactivity

  private final List<ChangeListener> changeListeners = new ArrayList<>();

  public void addChangeListener(ChangeListener l) {
    changeListeners.add(l);
  }

  public void removeChangeListener(ChangeListener l) {
    changeListeners.remove(l);
  }

  protected void fireChangeListeners() {
    for (ChangeListener l : changeListeners) {
      l.stateChanged(new ChangeEvent(this));
    }
  }

  // layout change listener (to use when table layout has change)
  private final List<ChangeListener> layoutChangeListeners = new ArrayList<>();

  public void addLayoutChangeListener(ChangeListener l) {
    layoutChangeListeners.add(l);
  }

  public void removeLayoutChangeListener(ChangeListener l) {
    layoutChangeListeners.remove(l);
  }

  protected void fireLayoutChangeListeners() {
    for (ChangeListener l : layoutChangeListeners) {
      l.stateChanged(new ChangeEvent(this));
    }
  }

  // ************************************************************************
  // save / load

  public JSONObject toJSON() {
    JSONObject json = new JSONObject();

    DistributionType distributionType = getDistributionType();
    if (distributionType != null) {
      json.put("distributionBamName", distributionType.bamName);
    }

    json.put("initialGuess", getInitialGuess());

    if (distributionType != null) {
      Double[] parameterValues = getDistributionParameters();
      int nPars = parameterValues.length;
      JSONArray parameterValuesJSON = new JSONArray();
      for (int k = 0; k < nPars; k++) {
        parameterValuesJSON.put(k, parameterValues[k]);
      }
      json.put("distributionParameters", parameterValuesJSON);
    }

    json.put("isLocked", isLocked());
    json.put("autoInitialValue", autoInitialValueBtn.isSelected());

    addVariableFieldsToJSON(json);

    return json;
  }

  public void fromJSON(JSONObject json) {
    if (json.has("distributionBamName")) {
      DistributionType distributionType =
          DistributionType.getDistribFromBamName(json.getString("distributionBamName"));
      if (distributionType != null) {
        setDistributionType(distributionType);
      }
    }

    if (json.has("initialGuess")) {
      Double initialGuessValue = json.optDouble("initialGuess");
      if (initialGuessValue != null) {
        setInitialGuess(initialGuessValue);
      }
    }

    if (json.has("distributionParameters")) {
      JSONArray distParametersJSON = json.getJSONArray("distributionParameters");
      int nPars = distParametersJSON.length();
      Double[] distParameterValues = new Double[nPars];
      for (int k = 0; k < nPars; k++) {
        double d = distParametersJSON.optDouble(k);
        distParameterValues[k] = Double.isNaN(d) ? null : d;
      }
      setDistributionParameters(distParameterValues);
    }

    boolean locked = json.getBoolean("isLocked");
    setLock(locked);

    boolean autoInitialValue = json.optBoolean("autoInitialValue", false);
    autoInitialValueBtn.setSelected(autoInitialValue);

    loadVariableFieldsFromJSON(json);
  }

  protected void addVariableFieldsToJSON(JSONObject json) {
    json.put("isVariable", isVariable());
    if (!isVariable() || currentPeriodSet == null) {
      return;
    }

    json.put("periodSetId", currentPeriodSet.id);

    int nPeriods = currentPeriodSet.getNumberOfPeriods();
    JSONArray rowsJSON = new JSONArray();
    for (int k = 0; k < nPeriods && k < variableSubParameters.size(); k++) {
      rowsJSON.put(k, variableSubParameters.get(k).toJSON());
    }
    json.put("variableSubParameters", rowsJSON);
  }

  protected void loadVariableFieldsFromJSON(JSONObject json) {
    boolean variable = json.optBoolean("isVariable", false);
    if (!variable || !canBeVariable()) {
      setAsVariable(false);
      return;
    }

    String periodSetId = json.optString("periodSetId", null);
    if (periodSetId == null) {
      ConsoleLogger.warn(
          "Cannot restore variable parameter '%s': missing period set id".formatted(bamName));
      setAsVariable(false);
      return;
    }

    SimplePeriodSetPanel periodSet = findById(allPeriodSets, periodSetId);

    if (periodSet == null) {
      ConsoleLogger.warn(
          "Cannot restore variable parameter '%s': unknown period set id '%s'"
              .formatted(bamName, periodSetId));
      setAsVariable(false);
      return;
    }

    // enter variable mode first, then create the period rows, and only then
    // restore the rows. Restoring the rows last is important because entering
    // variable mode re-aligns their distributions on the constant parameter.
    setAsVariable(true);
    int periodSetIndex = getPeriodSetIndex(periodSet);
    periodSetCombobox.setSelectedItem(periodSetIndex, true);
    setPeriodSet(periodSet);

    JSONArray rowsJSON = json.optJSONArray("variableSubParameters");
    if (rowsJSON != null) {
      int nRows = Math.min(rowsJSON.length(), variableSubParameters.size());
      for (int k = 0; k < nRows; k++) {
        JSONObject rowJSON = rowsJSON.optJSONObject(k);
        if (rowJSON != null) {
          variableSubParameters.get(k).fromJSON(rowJSON);
        }
      }
    }
  }

  // ************************************************************************
  // parameter

  public AbstractParameter getParameter() {
    if (!isVariable()) {
      return constantParameter.toParameter(bamName);
    } else {
      if (currentPeriodSet == null || currentPeriodSet.getNumberOfPeriods() < 1) {
        return null;
      }
      ParameterPriorRow firstSubPar = variableSubParameters.get(0);
      List<Parameter> subParameters = new ArrayList<>();
      for (int k = 0; k < currentPeriodSet.getNumberOfPeriods(); k++) {
        Parameter subParameter = variableSubParameters.get(k).toParameter("");
        if (subParameter == null) {
          return null;
        }
        subParameters.add(subParameter);
      }
      int periodSetIndex = getPeriodSetIndex(currentPeriodSet);
      if (periodSetIndex < 0) {
        ConsoleLogger.error(
            "Cannot build variable parameter '%s': period set not found in the period set source"
                .formatted(bamName));
        return null;
      }
      return new VariableParameter(
          bamName,
          firstSubPar.initialGuess.getDoubleValue(),
          periodSetIndex + 1, // 1-based period column (period columns lead the data file)
          subParameters);
    }
  }

  /*
   * the grid is expecting 7 columns
   * - icon
   * - label
   * - symbol + unit
   * - distribution type
   * - distribution parameters
   * - initial guess field
   * - menu
   */
  public int addToGrid(SimpleGridPanel grid, int firstRow) {
    grid.add(constantParameter.icon, SimpleGridPanel.cell(0, firstRow));
    grid.add(constantParameter.label, SimpleGridPanel.cell(1, firstRow));
    grid.add(constantParameter.symbolAndUnit, SimpleGridPanel.cell(2, firstRow));
    grid.add(constantParameter.field.distributionCombobox, SimpleGridPanel.cell(3, firstRow));
    grid.add(menuButton, SimpleGridPanel.cell(6, firstRow));
    if (!isVariable()) {
      grid.add(constantParameter.field.parameterFieldsPanel, SimpleGridPanel.cell(4, firstRow));
      grid.add(constantParameter.initialGuess, SimpleGridPanel.cell(5, firstRow));
    } else {
      grid.add(periodSetCombobox, SimpleGridPanel.cell(4, firstRow).span(2, 1));
      if (currentPeriodSet != null) {
        for (int k = 0; k < currentPeriodSet.getNumberOfPeriods(); k++) {
          firstRow++;
          ParameterPriorRow row = variableSubParameters.get(k);
          grid.add(row.label, SimpleGridPanel.cell(3, firstRow));
          grid.add(row.field.parameterFieldsPanel, SimpleGridPanel.cell(4, firstRow));
          grid.add(row.initialGuess, SimpleGridPanel.cell(5, firstRow));
        }
      }
    }
    return firstRow + 1;
  }
}
