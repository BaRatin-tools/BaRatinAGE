package org.baratinage.ui.baratin.hydraulic_control;

import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.border.EmptyBorder;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.baratinage.AppSetup;
import org.baratinage.jbam.AbstractParameter;
import org.baratinage.translation.T;
import org.baratinage.ui.baratin.hydraulic_control.control_panel.ChannelParabola;
import org.baratinage.ui.baratin.hydraulic_control.control_panel.ChannelRect;
import org.baratinage.ui.baratin.hydraulic_control.control_panel.ChannelTriangle;
import org.baratinage.ui.baratin.hydraulic_control.control_panel.KBAC;
import org.baratinage.ui.baratin.hydraulic_control.control_panel.PhysicalPriorControlPanel;
import org.baratinage.ui.baratin.hydraulic_control.control_panel.WeirOrifice;
import org.baratinage.ui.baratin.hydraulic_control.control_panel.WeirParabola;
import org.baratinage.ui.baratin.hydraulic_control.control_panel.WeirRect;
import org.baratinage.ui.baratin.hydraulic_control.control_panel.WeirTriangle;
import org.baratinage.ui.commons.parameter.ParameterPriorDist;
import org.baratinage.ui.commons.parameter.ParameterPriorDistSimplified;
import org.baratinage.ui.commons.variable_parameter.PeriodSetsPanel;
import org.baratinage.ui.component.SimpleComboBox;
import org.baratinage.ui.component.SimpleTextField;
import org.baratinage.ui.container.GridPanel;
import org.baratinage.ui.container.SimpleFlowPanel;
import org.baratinage.utils.ConsoleLogger;
import org.json.JSONArray;
import org.json.JSONObject;

public class OneHydraulicControl extends JScrollPane {

  public static final Icon parabolaWeirIcon =
      AppSetup.ICONS.getCustomAppImageIcon("hc_parabola_weir.svg");

  public static final Icon triangleWeirIcon =
      AppSetup.ICONS.getCustomAppImageIcon("hc_triangle_weir.svg");

  public static final Icon rectWeirIcon = AppSetup.ICONS.getCustomAppImageIcon("hc_rect_weir.svg");

  public static final Icon orificeWeirIcon =
      AppSetup.ICONS.getCustomAppImageIcon("hc_orifice_weir.svg");

  public static final Icon rectChannelIcon =
      AppSetup.ICONS.getCustomAppImageIcon("hc_rect_channel.svg");

  public static final Icon triangleChannelIcon =
      AppSetup.ICONS.getCustomAppImageIcon("hc_triangle_channel.svg");

  public static final Icon parabolaChannelIcon =
      AppSetup.ICONS.getCustomAppImageIcon("hc_parabola_channel.svg");

  public final int controlNumber;
  private final SimpleFlowPanel mainPanel;
  private final SimpleFlowPanel physicalParametersPanel;
  private final SimpleFlowPanel hydraulicControlPanel;
  private final JButton switchModeButton;
  private final SimpleComboBox controlTypeComboBox;
  private final KBAC kbacControlPanel;

  private boolean bkacMode = false;
  private String toBKACmodeText = "to bkac";
  private String toPhysicalModeText = "to physical mode";

  private PhysicalPriorControlPanel currentPanel = null;
  private final ChangeListener onPanelChange = _ -> updateKACfromPhysicalControl();
  private PeriodSetsPanel periodSetSource = null;

  private class HCOpt {
    public final String lgKey;
    public final Icon icon;
    public final Supplier<PhysicalPriorControlPanel> supplier;
    public PhysicalPriorControlPanel panel;
    public JSONObject configObj;

    public HCOpt(String lgKey, Icon icon, Supplier<PhysicalPriorControlPanel> supplier) {
      this.lgKey = lgKey;
      this.icon = icon;
      this.supplier = supplier;
    }
  }

  private final List<HCOpt> allHCOpts;

  public final SimpleTextField descriptionField;

  public OneHydraulicControl(int controlNumber) {
    this(true, controlNumber);
  }

  public OneHydraulicControl(boolean kMode, int controlNumber) {
    super();

    setBorder(new EmptyBorder(0, 0, 0, 0));
    mainPanel = new SimpleFlowPanel(true);
    setViewportView(mainPanel);

    kbacControlPanel = new KBAC(kMode);
    kbacControlPanel.setPadding(5);
    kbacControlPanel.addChangeListener(chEvt -> {
      fireChangeListeners();
    });

    allHCOpts = new ArrayList<>();
    allHCOpts.add(new HCOpt("rectangular_weir", rectWeirIcon, () -> new WeirRect(kMode)));
    if (kMode) {
      allHCOpts.add(new HCOpt("triangular_weir", triangleWeirIcon, () -> new WeirTriangle()));
      allHCOpts.add(new HCOpt("parabola_weir", parabolaWeirIcon, () -> new WeirParabola()));
      allHCOpts.add(new HCOpt("orifice_ctrl", orificeWeirIcon, () -> new WeirOrifice()));
    }
    allHCOpts.add(new HCOpt("rectangular_channel", rectChannelIcon, () -> new ChannelRect(kMode)));
    if (kMode) {
      allHCOpts.add(
          new HCOpt("triangular_channel", triangleChannelIcon, () -> new ChannelTriangle()));
      allHCOpts.add(
          new HCOpt("parabola_channel", parabolaChannelIcon, () -> new ChannelParabola()));
    }

    this.controlNumber = controlNumber;

    physicalParametersPanel = new SimpleFlowPanel(true);
    physicalParametersPanel.setPadding(5);
    physicalParametersPanel.setGap(5);

    GridPanel physicalControlParametersLabelsPanel = new GridPanel();
    int gapAndPadding = 10;
    physicalControlParametersLabelsPanel.setGap(gapAndPadding);
    physicalControlParametersLabelsPanel.setPadding(gapAndPadding, 0, gapAndPadding, 0);
    JLabel arrowLeftUp = new JLabel(AppSetup.ICONS.LEFT_UP_ARROW);
    JLabel arrowRightUp = new JLabel(AppSetup.ICONS.RIGHT_UP_ARROW);
    JLabel physicalParLabel = new JLabel();
    JLabel arrowLeftDown = new JLabel(AppSetup.ICONS.LEFT_DOWN_ARROW);
    JLabel arrowRightDown = new JLabel(AppSetup.ICONS.RIGHT_DOWN_ARROW);
    JLabel controlParLabel = new JLabel();
    physicalControlParametersLabelsPanel.insertChild(arrowLeftUp, 0, 0);
    physicalControlParametersLabelsPanel.insertChild(
        physicalParLabel, 1, 0, GridPanel.ANCHOR.C, GridPanel.FILL.NONE);
    physicalControlParametersLabelsPanel.insertChild(arrowRightUp, 2, 0);
    physicalControlParametersLabelsPanel.insertChild(arrowLeftDown, 0, 1);
    physicalControlParametersLabelsPanel.insertChild(
        controlParLabel, 1, 1, GridPanel.ANCHOR.C, GridPanel.FILL.NONE);
    physicalControlParametersLabelsPanel.insertChild(arrowRightDown, 2, 1);

    Font f = physicalParLabel.getFont().deriveFont(Font.BOLD);
    physicalParLabel.setFont(f);
    controlParLabel.setFont(f);

    hydraulicControlPanel = new SimpleFlowPanel(true);

    controlTypeComboBox = new SimpleComboBox();
    controlTypeComboBox.addChangeListener(chEvt -> updatePhysicalControl());
    setControlTypeCombobox();

    physicalParametersPanel.addChild(controlTypeComboBox, false);
    physicalParametersPanel.addChild(hydraulicControlPanel, false);
    physicalParametersPanel.addChild(physicalControlParametersLabelsPanel, false);

    switchModeButton = new JButton("Switch to BKAC");
    switchModeButton.addActionListener(e -> {
      boolean proceed = true;
      if (bkacMode) {
        proceed = false;
        int response =
            JOptionPane.showOptionDialog(
                this,
                T.text(
                        kMode
                            ? "kac_to_physical_parameters_warning"
                            : "bac_to_physical_parameters_warning")
                    + "\n"
                    + T.text("proceed_question"),
                T.text("warning"),
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE,
                null,
                new String[] {T.text("continue"), T.text("cancel")},
                null);
        if (response == JOptionPane.YES_OPTION) {
          proceed = true;
        }
      }
      if (proceed) {
        bkacMode = !bkacMode;
        updateMode();
      }
    });

    descriptionField = new SimpleTextField();
    T.t(
        this,
        () -> {
          descriptionField.setPlaceholder(T.text("description"));
        });

    controlTypeComboBox.setSelectedItem(-1);
    updatePhysicalControl();

    updateMode();

    T.updateHierarchy(this, kbacControlPanel);
    T.t(this, physicalParLabel, false, "physical_parameters");
    T.t(this, controlParLabel, false, "resulting_control_parameters");
    T.t(
        this,
        () -> {
          setControlTypeCombobox();
          toBKACmodeText = T.text(kMode ? "switch_to_kac_mode" : "switch_to_bac_mode");
          toPhysicalModeText = T.text("switch_to_physical_mode");
          switchModeButton.setText(bkacMode ? toPhysicalModeText : toBKACmodeText);
        });
  }

  private void setControlTypeCombobox() {
    int nOption = allHCOpts.size();
    JLabel[] options = new JLabel[nOption];
    for (int k = 0; k < nOption; k++) {
      options[k] = new JLabel();
      options[k].setText(T.text(allHCOpts.get(k).lgKey));
      options[k].setIcon(allHCOpts.get(k).icon);
      options[k].setBorder(new EmptyBorder(5, 5, 5, 5));
    }
    int index = controlTypeComboBox.getSelectedIndex();
    controlTypeComboBox.setItems(options, true);
    if (index != -1) {
      controlTypeComboBox.setSelectedItem(index, true);
    }
  }

  private void updatePhysicalControl() {
    int index = controlTypeComboBox.getSelectedIndex();

    if (index >= 0) {
      hydraulicControlPanel.removeAll();

      HCOpt opt = allHCOpts.get(index);
      if (opt.panel == null) {
        opt.panel = opt.supplier.get();
        for (ParameterPriorDist p : opt.panel.parameters) {
          p.setPeriodSetSource(periodSetSource);
        }
        if (opt.configObj != null) {
          opt.panel.fromJSON(opt.configObj);
        }
        T.updateHierarchy(this, currentPanel);
      }

      if (currentPanel != null) {
        currentPanel.removeChangeListener(onPanelChange);
      }
      currentPanel = opt.panel;
      currentPanel.addChangeListener(onPanelChange);

      hydraulicControlPanel.addChild(currentPanel, false);
      updateKACfromPhysicalControl();
      hydraulicControlPanel.setVisible(true);
      kbacControlPanel.setVisible(true);
    } else {
      hydraulicControlPanel.setVisible(false);
      kbacControlPanel.setVisible(false);
    }
    updateUI();
  }

  private void updateKACfromPhysicalControl() {
    int index = controlTypeComboBox.getSelectedIndex();
    if (index < 0 || currentPanel == null) {
      return;
    }
    kbacControlPanel.setFromPhysicalParameter(currentPanel);
  }

  private void updateMode() {
    switchModeButton.setText(bkacMode ? toPhysicalModeText : toBKACmodeText);
    kbacControlPanel.setGlobalLock(!bkacMode);

    mainPanel.removeAll();
    mainPanel.addChild(descriptionField, 0, 5);
    if (!bkacMode) {
      mainPanel.addChild(physicalParametersPanel, false);
    }
    mainPanel.addChild(kbacControlPanel, false);
    mainPanel.addChild(switchModeButton, false);
    if (!bkacMode) {
      updateKACfromPhysicalControl();
    }
  }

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

  public void setPeriodSetSource(PeriodSetsPanel periodSetsPanel) {
    kbacControlPanel.kb.setPeriodSetSource(periodSetsPanel);
    kbacControlPanel.a.setPeriodSetSource(periodSetsPanel);
    kbacControlPanel.c.setPeriodSetSource(periodSetsPanel);
    periodSetSource = periodSetsPanel;
    for (HCOpt opt : allHCOpts) {
      if (opt.panel != null) {
        for (ParameterPriorDist p : opt.panel.parameters) {
          p.setPeriodSetSource(periodSetsPanel);
        }
      }
    }
  }

  public AbstractParameter[] getParameters() {
    return kbacControlPanel.getParameters();
  }

  public String getPhysicalControlTypeKey() {
    int index = controlTypeComboBox.getSelectedIndex();
    if (index < 0) {
      return "";
    }
    HCOpt option = allHCOpts.get(index);
    return option.lgKey;
  }

  public List<ParameterPriorDistSimplified> getPhysicalParPriorDist() {
    if (bkacMode) {
      return null;
    }
    if (currentPanel == null) {
      return null;
    }
    int index = controlTypeComboBox.getSelectedIndex();
    if (index < 0) {
      return null;
    }
    List<ParameterPriorDistSimplified> parameters = new ArrayList<>();
    for (ParameterPriorDist par : currentPanel.parameters) {
      if (par instanceof ParameterPriorDistSimplified) {
        parameters.add((ParameterPriorDistSimplified) par);
      }
    }
    return parameters;
  }

  public List<ParameterPriorDist> getBKACParPriorDist() {
    List<ParameterPriorDist> parameters = new ArrayList<>();
    for (ParameterPriorDist par : kbacControlPanel.parameters) {
      parameters.add(par);
    }
    return parameters;
  }

  public void fromJSON(JSONObject json) {

    JSONArray allControlOptionsJSON = json.getJSONArray("allControlOptions");
    int nOptions = allControlOptionsJSON.length();
    for (int k = 0; k < nOptions; k++) {
      JSONObject obj = allControlOptionsJSON.optJSONObject(k);
      JSONArray arr = allControlOptionsJSON.optJSONArray(k);
      if (obj == null && arr != null) {
        obj = new JSONObject();
        obj.put("parameters", arr);
      }
      if (obj != null) {
        allHCOpts.get(k).configObj = obj;
      }
    }
    controlTypeComboBox.setSelectedItem(json.getInt("controlTypeIndex"));
    JSONObject obj = json.optJSONObject("kacControl");
    JSONArray arr = json.optJSONArray("kacControl");
    if (obj == null && arr == null) {
      ConsoleLogger.error("Failed to load configuration!");
    } else if (obj == null) {
      obj = new JSONObject();
      obj.put("parameters", arr);
    }
    if (obj != null) {
      kbacControlPanel.fromJSON(obj);
    }
    bkacMode = json.getBoolean("isKACmode");
    if (json.has("description")) {
      descriptionField.setText(json.getString("description"));
    }
    updateMode();
  }

  public JSONObject toJSON() {
    JSONObject json = new JSONObject();

    json.put("isKACmode", bkacMode);
    json.put("controlTypeIndex", controlTypeComboBox.getSelectedIndex());
    JSONArray allControlOptionsJSON = new JSONArray();
    int nOptions = allHCOpts.size();
    for (int k = 0; k < nOptions; k++) {
      HCOpt opt = allHCOpts.get(k);
      JSONObject cfg = opt.panel != null ? opt.panel.toJSON() : opt.configObj;
      allControlOptionsJSON.put(k, cfg);
    }

    json.put("allControlOptions", allControlOptionsJSON);
    json.put("kacControl", kbacControlPanel.toJSON());
    json.put("description", descriptionField.getText());

    return json;
  }
}
