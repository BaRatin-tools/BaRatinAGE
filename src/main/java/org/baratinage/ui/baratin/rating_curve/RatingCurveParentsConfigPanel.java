package org.baratinage.ui.baratin.rating_curve;

import java.util.ArrayList;
import java.util.List;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.baratinage.translation.T;
import org.baratinage.ui.bam.BamItem;
import org.baratinage.ui.bam.BamItemParent;
import org.baratinage.ui.bam.BamItemType;
import org.baratinage.ui.bam.ICalibrationData;
import org.baratinage.ui.bam.IModelDefinition;
import org.baratinage.ui.bam.IPriors;
import org.baratinage.ui.bam.IStructuralErrorModels;
import org.baratinage.ui.baratin.Gaugings;
import org.baratinage.ui.baratin.HydraulicConfiguration;
import org.baratinage.ui.commons.PeriodSetFields;
import org.baratinage.ui.commons.StructuralErrorModelBamItem;
import org.baratinage.ui.commons.variable_parameter.PeriodSetsPanel;
import org.baratinage.ui.component.SimpleSep;
import org.baratinage.ui.container.SimpleFlowPanel;
import org.baratinage.utils.ConsoleLogger;

public class RatingCurveParentsConfigPanel extends SimpleFlowPanel {
  public final BamItemParent hydrauConfParent;
  public final BamItemParent gaugingsParent;
  public final BamItemParent structErrorParent;

  public final PeriodSetFields periodSetFields;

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
    gaugingsParent.addChangeListener(e -> {
      Gaugings bamItem = (Gaugings) gaugingsParent.getCurrentBamItem();
      calibrationData = (ICalibrationData) bamItem;
      updatePeriodSetFields();
      fireChangeListeners();
    });

    // **********************************************************
    // Structural error
    // **********************************************************

    structErrorParent = new BamItemParent(child, BamItemType.STRUCTURAL_ERROR);
    structErrorParent.addChangeListener(e -> {
      StructuralErrorModelBamItem bamItem =
          (StructuralErrorModelBamItem) structErrorParent.getCurrentBamItem();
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
