package org.baratinage.ui.commons.parameter;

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
import org.baratinage.translation.T;
import org.baratinage.ui.commons.variable_parameter.PeriodSetsPanel;
import org.baratinage.ui.commons.variable_parameter.SimplePeriodSetPanel;
import org.baratinage.ui.component.BorderlessButton;
import org.baratinage.ui.component.EquationLabel;
import org.baratinage.ui.component.SimpleComboBox;
import org.baratinage.ui.container.SimpleGridPanel;
import org.baratinage.utils.ConsoleLogger;
import org.json.JSONObject;

public class ParameterPriorDist {

  public final String bamName;

  // non-visual state (values, mode and period information)
  protected final ParameterPriorState state;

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
  public final JCheckBoxMenuItem autoInitialValueBtn = new JCheckBoxMenuItem();

  // when true the menu/combobox listeners must not push their state into the state
  private boolean suppressUiEvents = false;

  public ParameterPriorDist(String bamName) {
    this(bamName, true, ParameterPriorRow::new, ParameterPriorValues::new);
  }

  protected ParameterPriorDist(String bamName, boolean withAutoInitialValue) {
    this(bamName, withAutoInitialValue, ParameterPriorRow::new, ParameterPriorValues::new);
  }

  protected ParameterPriorDist(
      String bamName, boolean withAutoInitialValue, Supplier<ParameterPriorRow> rowFactory) {
    this(bamName, withAutoInitialValue, rowFactory, ParameterPriorValues::new);
  }

  protected ParameterPriorDist(
      String bamName,
      boolean withAutoInitialValue,
      Supplier<ParameterPriorRow> rowFactory,
      Supplier<ParameterPriorValues> valueFactory) {
    this.bamName = bamName;

    this.rowFactory = rowFactory;
    this.state = new ParameterPriorState(valueFactory);

    constantParameter = rowFactory.get();
    constantParameter.setValues(state.getConstant());
    // seed the state with the widget defaults so both stay consistent from the start
    constantParameter.pullValuesFromWidgets();
    constantParameter.addChangeListener(l -> fireChangeListeners());

    variableSubParameters = new ArrayList<>();

    menuButton.setIcon(AppSetup.ICONS.MORE_DOTS);
    menuButton.addActionListener(l -> {
      contextMenu.show(menuButton, 0, menuButton.getHeight());
    });
    if (state.canBeVariable()) {
      contextMenu.add(variableParameterBtn);
    }
    contextMenu.add(lockAllValuesBtn);
    if (withAutoInitialValue) {
      contextMenu.add(autoInitialValueBtn);
    }

    constantParameter.field.distributionCombobox.addChangeListener(l -> {
      DistributionType distType = constantParameter.field.getDistributionType();
      variableSubParameters.forEach(p -> p.field.setDistributionType(distType));
    });

    variableParameterBtn.addItemListener(l -> {
      if (suppressUiEvents) return;
      state.setVariable(variableParameterBtn.isSelected());
      applySupportedDistTypes();
      onPeriodSetChange();
    });

    lockAllValuesBtn.addItemListener(l -> {
      if (suppressUiEvents) return;
      state.setLock(lockAllValuesBtn.isSelected());
      updateChildrenEnabledStates();
    });
    autoInitialValueBtn.addItemListener(l -> {
      if (suppressUiEvents) return;
      boolean auto = autoInitialValueBtn.isSelected();
      state.setAutoInitialValue(auto);
      constantParameter.setAutoInitialGuess(auto);
      variableSubParameters.forEach(p -> p.setAutoInitialGuess(auto));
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

  protected ParameterPriorRow createRow(ParameterPriorValues values) {
    boolean initializeFromConstant = !values.isDefined();
    ParameterPriorRow row = rowFactory.get();
    // The row is not bound yet: prevent transient widget changes from overwriting the state values.
    row.setValueSyncEnabled(false);
    row.field.setSupportedDistribution(supportedDistTypes());
    row.setAutoInitialGuess(state.isAutoInitialValue());
    row.setValues(values);
    if (initializeFromConstant) {
      initRowFromConstant(row);
    }
    row.setValueSyncEnabled(true);
    if (initializeFromConstant) {
      // Only a freshly seeded row lets the auto-initial-guess mode compute the median.
      row.setAutoInitialGuess(state.isAutoInitialValue());
    }
    row.addChangeListener(l -> fireChangeListeners());
    return row;
  }

  protected void initRowFromConstant(ParameterPriorRow row) {
    row.field.setDistributionType(constantParameter.field.getDistributionType());
    Double[] parameters = constantParameter.field.getParameters();
    if (parameters != null) {
      row.field.setParameters(parameters);
    }
    row.pullValuesFromWidgets();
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
    int nPeriods = currentPeriodSet == null ? 0 : currentPeriodSet.getNumberOfPeriods();
    lastKnownPeriodCount = nPeriods;
    state.setCurrentPeriodSetId(currentPeriodSet == null ? null : currentPeriodSet.id);
    state.setNumberOfPeriods(nPeriods);

    if (!isVariable()) {
      fireLayoutChangeListeners();
      return; // no point modifying anything.
    }
    if (currentPeriodSet == null) {
      fireChangeListeners();
      fireLayoutChangeListeners();
      return;
    }

    state.ensureVariableRows(nPeriods);
    while (variableSubParameters.size() < nPeriods) {
      ParameterPriorValues values = state.getVariableRow(variableSubParameters.size());
      variableSubParameters.add(createRow(values));
    }
    for (int k = 0; k < nPeriods; k++) {
      variableSubParameters.get(k).label.setText(T.text("period_n", k + 1));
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
    state.setPeriodSetIds(allPeriodSets.stream().map(ps -> ps.id).toList());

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
    state.setEnabled(enabled);
    updateChildrenEnabledStates();
  }

  public boolean isEnabled() {
    return state.isEnabled();
  }

  public void setLock(boolean locked) {
    state.setLock(locked);
    if (lockAllValuesBtn.isSelected() != locked) {
      lockAllValuesBtn.setSelected(locked);
    }
    updateChildrenEnabledStates();
  }

  public boolean isLocked() {
    return state.isLocked();
  }

  public void setAsVariable(boolean variable) {
    if (variable && !state.canBeVariable()) {
      return;
    }
    if (variableParameterBtn.isSelected() != variable) {
      variableParameterBtn.setSelected(variable);
    }
  }

  public boolean isVariable() {
    return state.isVariable();
  }

  public void setCanBeVariable(boolean canBeVariable) {
    if (state.canBeVariable() == canBeVariable) {
      return;
    }
    state.setCanBeVariable(canBeVariable);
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
    return state.canBeVariable();
  }

  private void updateChildrenEnabledStates() {
    boolean enabledState = !state.isLocked() && state.isEnabled();

    menuButton.setEnabled(state.isEnabled());
    variableParameterBtn.setEnabled(
        state.canBeVariable() && state.isEnabled() && !state.isLocked());
    autoInitialValueBtn.setEnabled(state.isEnabled() && !state.isLocked());

    constantParameter.setEnabled(enabledState);
    variableSubParameters.forEach(p -> p.setEnabled(enabledState));
    periodSetCombobox.setEnabled(enabledState);
  }

  // ************************************************************************
  // distribution

  // the distribution types supported by the current mode
  private List<DistributionType> supportedDistTypes() {
    return isVariable() ? varParDistTypes : constantDistTypes;
  }

  // applies the supported distributions of the current mode to the constant
  // parameter and to the period rows
  private void applySupportedDistTypes() {
    List<DistributionType> distTypes = supportedDistTypes();
    constantParameter.field.setSupportedDistribution(distTypes);
    constantParameter.pullValuesFromWidgets();
    // the field always keeps a supported selection (falling back on the first
    // supported type) so the type can be propagated to the period rows
    DistributionType distType = constantParameter.field.getDistributionType();
    for (ParameterPriorRow row : variableSubParameters) {
      row.field.setSupportedDistribution(distTypes); // restrict first
      row.field.setDistributionType(distType); // then align the type
      row.pullValuesFromWidgets();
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
    if (isVariable()) {
      applySupportedDistTypes();
    }
  }

  public void setSupportedDistribution(DistributionType... distributionTypes) {
    List<DistributionType> validated = validatedTypes(distributionTypes);
    if (validated == null) {
      return;
    }
    constantDistTypes = validated;
    if (!isVariable()) {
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
    return state.getConstant().getDistributionParameters();
  }

  public Double getInitialGuess() {
    return state.getConstant().getInitialGuess();
  }

  public void setDistributionParameters(Double[] values) {
    constantParameter.field.setParameters(values);
    constantParameter.pullValuesFromWidgets();
  }

  public void setInitialGuess(Double value) {
    constantParameter.initialGuess.setValue(value);
    constantParameter.pullValuesFromWidgets();
  }

  public void fromGaussian(Double mean, Double std) {
    setAsVariable(false);
    state.setConstantFromGaussian(mean, std);
    constantParameter.setValues(state.getConstant());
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
    state.setVariableFromGaussian(n, meanValues, stdValues);
    syncVariableRowsFromModel();
  }

  private void syncVariableRowsFromModel() {
    int n = Math.min(variableSubParameters.size(), state.getNumberOfVariableRows());
    for (int k = 0; k < n; k++) {
      variableSubParameters.get(k).setValues(state.getVariableRow(k));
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
    return state.toJSON();
  }

  public void fromJSON(JSONObject json) {
    state.fromJSON(bamName, json);
    applyModelToView();
  }

  private void applyModelToView() {
    suppressUiEvents = true;
    try {
      autoInitialValueBtn.setSelected(state.isAutoInitialValue());
      lockAllValuesBtn.setSelected(state.isLocked());
      variableParameterBtn.setSelected(state.isVariable());
    } finally {
      suppressUiEvents = false;
    }

    constantParameter.setValues(state.getConstant());
    // align the state with what the widgets accepted (an unsupported type falls back)
    constantParameter.pullValuesFromWidgets();
    constantParameter.setAutoInitialGuess(state.isAutoInitialValue());
    variableSubParameters.forEach(p -> p.setAutoInitialGuess(state.isAutoInitialValue()));

    if (state.isVariable()) {
      // restrict the constant field before the period rows are (re)created
      applySupportedDistTypes();
    }

    SimplePeriodSetPanel periodSet =
        state.getCurrentPeriodSetId() == null
            ? null
            : findById(allPeriodSets, state.getCurrentPeriodSetId());
    if (periodSet != null) {
      int index = getPeriodSetIndex(periodSet);
      periodSetCombobox.setSelectedItem(index, true);
      setPeriodSet(periodSet);
    } else if (state.isVariable()) {
      state.setVariable(false);
    }

    if (state.isVariable()) {
      onPeriodSetChange();
      syncVariableRowsFromModel();
    }

    updateChildrenEnabledStates();
    fireChangeListeners();
    fireLayoutChangeListeners();
  }

  // ************************************************************************
  // parameter

  public AbstractParameter getParameter() {
    return state.getParameter(bamName);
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
