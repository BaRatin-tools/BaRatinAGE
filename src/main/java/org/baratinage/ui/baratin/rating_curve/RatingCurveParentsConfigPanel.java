package org.baratinage.ui.baratin.rating_curve;

import java.util.ArrayList;
import java.util.List;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.baratinage.translation.T;
import org.baratinage.ui.bam.BamConfig;
import org.baratinage.ui.bam.BamItem;
import org.baratinage.ui.bam.BamItemParent;
import org.baratinage.ui.bam.BamItemType;
import org.baratinage.ui.bam.ICalibrationData;
import org.baratinage.ui.bam.IModelDefinition;
import org.baratinage.ui.bam.IPriors;
import org.baratinage.ui.bam.IStructuralErrorModels;
import org.baratinage.ui.baratin.Gaugings;
import org.baratinage.ui.baratin.HydraulicConfiguration;
import org.baratinage.ui.commons.MsgPanel;
import org.baratinage.ui.commons.PeriodSetFields;
import org.baratinage.ui.commons.StructuralErrorModelBamItem;
import org.baratinage.ui.commons.variable_parameter.PeriodSetsPanel;
import org.baratinage.ui.component.SimpleSep;
import org.baratinage.ui.container.SimpleFlowPanel;
import org.baratinage.utils.ConsoleLogger;
import org.baratinage.utils.json.JSONCompare;
import org.baratinage.utils.json.JSONCompareResult;
import org.baratinage.utils.json.JSONFilter;
import org.json.JSONObject;

public class RatingCurveParentsConfigPanel extends SimpleFlowPanel {
  public final BamItemParent hydrauConfParent;
  public final BamItemParent gaugingsParent;
  public final BamItemParent structErrorParent;

  private final PeriodSetFields periodSetFields;

  private IModelDefinition modelDefinition;
  private IPriors priors;
  private IStructuralErrorModels structuralErrorModel;
  private ICalibrationData calibrationData;

  public RatingCurveParentsConfigPanel(BamItem child) {
    super(true);
    setGap(5);

    // **********************************************************
    // Hydraulic configuration
    // **********************************************************
    hydrauConfParent =
        new BamItemParent(
            child,
            BamItemType.HYDRAULIC_CONFIG,
            BamItemType.HYDRAULIC_CONFIG_BAC,
            BamItemType.HYDRAULIC_CONFIG_QFH);

    String[] hydraulicConfigFilterKeys =
        new String[] {
          "ui",
          "bamRunId",
          "backup",
          "jsonStringBackup",
          "priorRatingCurve",
          "stageGridConfig",
          "allControlOptions",
          "controlTypeIndex",
          "isKACmode",
          "isLocked",
          "isReversed",
          "description",
          "autoInitialValue",
          "eqConfigsAndPriors"
        };
    hydrauConfParent.setComparisonJSONfilter(
        BamItemType.HYDRAULIC_CONFIG, new JSONFilter(true, true, hydraulicConfigFilterKeys));
    hydrauConfParent.setComparisonJSONfilter(
        BamItemType.HYDRAULIC_CONFIG_BAC, new JSONFilter(true, true, hydraulicConfigFilterKeys));
    hydrauConfParent.setComparisonJSONfilter(
        BamItemType.HYDRAULIC_CONFIG_QFH, new JSONFilter(true, true, hydraulicConfigFilterKeys));

    hydrauConfParent.addChangeListener(e -> {
      BamItem bamItem = hydrauConfParent.getCurrentBamItem();
      modelDefinition = (IModelDefinition) bamItem;
      priors = (IPriors) bamItem;
      updatePeriodSetFields();
      fireChangeListeners();
    });

    // **********************************************************
    // Gaugings
    // **********************************************************
    gaugingsParent = new BamItemParent(child, BamItemType.GAUGINGS);
    gaugingsParent.setCanBeEmpty(true);
    gaugingsParent.setComparisonJSONfilter(
        new JSONFilter(true, true, "name", "headers", "filePath", "nested", "plotEditor"));
    gaugingsParent.addChangeListener(e -> {
      Gaugings bamItem = (Gaugings) gaugingsParent.getCurrentBamItem();

      // runBam.setCalibrationData(bamItem);
      calibrationData = (ICalibrationData) bamItem;
      updatePeriodSetFields();
      fireChangeListeners();
    });

    // **********************************************************
    // Structural error
    // **********************************************************
    structErrorParent = new BamItemParent(child, BamItemType.STRUCTURAL_ERROR);
    structErrorParent.setComparisonJSONfilter(
        new JSONFilter(true, true, "isLocked", "autoInitialValue"));
    structErrorParent.addChangeListener(e -> {
      StructuralErrorModelBamItem bamItem =
          (StructuralErrorModelBamItem) structErrorParent.getCurrentBamItem();

      // runBam.setStructuralErrorModel(bamItem);

      structuralErrorModel = bamItem;

      fireChangeListeners();
    });

    // **********************************************************
    // Structural error
    // **********************************************************

    periodSetFields = new PeriodSetFields();

    // **********************************************************
    // layout, i18n and init
    // **********************************************************

    SimpleFlowPanel mainPanel = new SimpleFlowPanel();
    mainPanel.setGap(5);
    mainPanel.addChild(hydrauConfParent, true);
    mainPanel.addChild(new SimpleSep(true), false);
    mainPanel.addChild(gaugingsParent, true);
    mainPanel.addChild(new SimpleSep(true), false);
    mainPanel.addChild(structErrorParent, true);

    addChild(mainPanel, true);
    addChild(periodSetFields, false);

    hydrauConfParent.selectDefaultBamItem();
    gaugingsParent.selectDefaultBamItem();
    structErrorParent.selectDefaultBamItem();

    T.updateHierarchy(this, hydrauConfParent);
    T.updateHierarchy(this, gaugingsParent);
    T.updateHierarchy(this, structErrorParent);
  }

  public void updateBackup() {
    hydrauConfParent.updateBackup();
    gaugingsParent.updateBackup();
    structErrorParent.updateBackup();
  }

  // **************************************************************************
  // period set

  private void updatePeriodSetFields() {
    PeriodSetsPanel periodSetsPanel = null;
    BamItem bi = hydrauConfParent.getCurrentBamItem();
    if (bi instanceof HydraulicConfiguration hc) {
      periodSetsPanel = hc.periodSetsPanel;
    } else {
      ConsoleLogger.warn("period set is only supported by KAC HydraulicConfig");
    }
    periodSetFields.configure(periodSetsPanel, priors, calibrationData);
  }

  // **************************************************************************
  // accessors

  public IModelDefinition getModelDefinition() {
    return modelDefinition;
  }

  public IPriors getPriors() {
    return priors;
  }

  public IStructuralErrorModels getStructuralErrorModels() {
    return structuralErrorModel;
  }

  public ICalibrationData getCalibrationData() {
    return periodSetFields;
  }

  // **************************************************************************
  // sync checking and messages

  public List<MsgPanel> getParentMessages() {
    List<MsgPanel> warnings = new ArrayList<>();
    warnings.add(hydrauConfParent.getMessagePanel());
    warnings.add(gaugingsParent.getMessagePanel());
    warnings.add(structErrorParent.getMessagePanel());
    return warnings;
  }

  public boolean isReady() {
    return hydrauConfParent.isConfigValid()
        && gaugingsParent.isConfigValid()
        && structErrorParent.isConfigValid();
  }

  public boolean isSynced() {

    return hydrauConfParent.getSyncStatus()
        && gaugingsParent.getSyncStatus()
        && structErrorParent.getSyncStatus();
  }

  public void checkSync() {
    checkHydraulicConfigSync();
    checkGaugingAndStructErrorSync();
  }

  private void checkHydraulicConfigSync() {

    BamItem bamItemCurrent = hydrauConfParent.getCurrentBamItem();
    BamItem bamItemBackup = hydrauConfParent.getBamItemBackup();
    JSONObject jsonBackup = new JSONObject();
    JSONObject jsonCurrent = new JSONObject();
    if (bamItemCurrent == null && bamItemBackup == null) {
      hydrauConfParent.setSyncStatus(true);
      hydrauConfParent.updateValidityView();
      return;
    }
    if (bamItemCurrent == null) {
      hydrauConfParent.setSyncStatus(false);
    } else if (bamItemBackup == null) {
      hydrauConfParent.setSyncStatus(true);
    } else {
      try {
        jsonBackup.put("modelDefinition", BamConfig.getConfig((IModelDefinition) bamItemBackup));
        jsonBackup.put("priors", BamConfig.getConfig((IPriors) bamItemBackup));
        jsonCurrent.put("modelDefinition", BamConfig.getConfig((IModelDefinition) bamItemCurrent));
        jsonCurrent.put("priors", BamConfig.getConfig((IPriors) bamItemCurrent));
      } catch (Exception e) {
        ConsoleLogger.error(e);
        return;
      }
      JSONCompareResult comparison = JSONCompare.compare(jsonBackup, jsonCurrent);

      hydrauConfParent.setSyncStatus(comparison.matching());
    }
    hydrauConfParent.updateValidityView();
  }

  private void checkGaugingAndStructErrorSync() {

    // hydrauConfParent.updateSyncStatus(); // this is done in the function above
    gaugingsParent.updateSyncStatus();
    structErrorParent.updateSyncStatus();

    // hydrauConfParent.updateValidityView();
    gaugingsParent.updateValidityView();
    structErrorParent.updateValidityView();
  }

  // **************************************************************************
  // change reactivity

  private final List<ChangeListener> changeListeners = new ArrayList<>();

  public void addChangeListener(ChangeListener l) {
    changeListeners.add(l);
  }

  public void removeChangeListener(ChangeListener l) {
    changeListeners.remove(l);
  }

  public void fireChangeListeners() {
    for (ChangeListener l : changeListeners) {
      l.stateChanged(new ChangeEvent(this));
    }
  }
}
