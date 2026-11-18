package org.baratinage.ui.baratin.rating_shifts_happens;

import javax.swing.ImageIcon;
import javax.swing.JLabel;
import org.baratinage.translation.T;
import org.baratinage.ui.baratin.rating_shifts_happens.gaugings.ShiftDetectionOverall;
import org.baratinage.ui.baratin.rating_shifts_happens.gaugings.ShiftDetectionResults;
import org.baratinage.ui.component.SimpleComboBox;
import org.baratinage.ui.container.SimpleFlowPanel;
import org.baratinage.ui.container.TabContainer;
import org.baratinage.ui.container.TitledPanel;
import org.baratinage.ui.plot.ColorPalette;
import org.json.JSONObject;

public class RatingShiftsHappensResults extends SimpleFlowPanel {

  public final SimpleComboBox colorPaletteSelector;

  public ShiftDetectionResults results = null;

  private TitledPanel mainResTab;
  private TitledPanel tableResTab;
  private TitledPanel gaugingsTab;
  private TitledPanel detailsTab;
  private JLabel colorPaletteLabel;

  public RatingShiftsHappensResults() {
    super(true);
    setGap(5);
    setPadding(5);

    colorPaletteSelector = new SimpleComboBox();
    colorPaletteSelector.setEmptyItem(null);
    ColorPalette[] palettes = ColorPalette.values();
    JLabel[] paletteLabels = new JLabel[palettes.length];
    for (int k = 0; k < palettes.length; k++) {
      paletteLabels[k] = new JLabel();
      paletteLabels[k].setText(palettes[k].name());
      paletteLabels[k].setIcon(new ImageIcon(palettes[k].buildIcon(50, 20)));
    }
    colorPaletteSelector.setItems(paletteLabels, true);
    colorPaletteSelector.setSelectedItem(4);
    colorPaletteSelector.addChangeListener(l -> {
      updateResults();
    });

    T.t(
        this,
        () -> {
          if (mainResTab != null) {
            mainResTab.setText(T.text("periods_and_shifts"));
          }
          if (tableResTab != null) {
            tableResTab.setText(T.text("parameter_summary_table"));
          }
          if (gaugingsTab != null) {
            gaugingsTab.setText(T.text("gaugings"));
          }
          if (detailsTab != null) {
            detailsTab.setText(T.text("intermediate_results"));
          }
          if (colorPaletteLabel != null) {
            colorPaletteLabel.setText(T.text("color_palette"));
          }
        });
  }

  public void updateResults() {
    if (results == null) {
      return;
    }
    String colorPaletteStr = colorPaletteSelector.getSelectedItemLabel().getText();
    ColorPalette palette = ColorPalette.getPaletteFromString(colorPaletteStr);
    results.setPalette(palette);
    results.updateResults();
  }

  public void setGaugingsBasedDetectionResults(ShiftDetectionOverall shiftDetectionOverall) {
    TabContainer tabContainer = new TabContainer();
    results = new ShiftDetectionResults(shiftDetectionOverall.getRootRatingShiftDetection(), false);

    // Q=f(t) or h=f(t) + shifts
    mainResTab = new TitledPanel(results.mainPlot);
    mainResTab.setText(T.text("periods_and_shifts"));
    tabContainer.addTab(mainResTab);

    tableResTab = new TitledPanel(results.table);
    tableResTab.setText(T.text("parameter_summary_table"));
    tabContainer.addTab(tableResTab);

    gaugingsTab = new TitledPanel(results.gaugings);
    gaugingsTab.setText(T.text("gaugings"));
    tabContainer.addTab(gaugingsTab);

    detailsTab = new TitledPanel(results.intermediateResults);
    detailsTab.setText(T.text("intermediate_results"));
    tabContainer.addTab(detailsTab);

    SimpleFlowPanel optionsPanel = new SimpleFlowPanel();
    optionsPanel.setGap(5);
    colorPaletteLabel = new JLabel();
    colorPaletteLabel.setText(T.text("color_palette"));

    optionsPanel.addChild(colorPaletteLabel, false);
    optionsPanel.addChild(colorPaletteSelector, false);

    removeAll();
    addChild(tabContainer, true);
    addChild(optionsPanel, false);

    updateResults();
  }

  public JSONObject toJSON() {
    JSONObject json = new JSONObject();
    if (results == null) {
      return json;
    }
    json.put("mainPlot", results.mainPlot.plotEditor.toJSON());
    json.put("gaugings", results.gaugings.plotEditor.toJSON());

    int colorPaletteIndex = colorPaletteSelector.getSelectedIndex();
    json.put("paletteIndex", colorPaletteIndex);

    return json;
  }

  public void fromJSON(JSONObject json) {
    if (results == null) {
      return;
    }
    if (json.has("mainPlot")) {
      results.mainPlot.plotEditor.fromJSON(json.getJSONObject("mainPlot"));
    }

    if (json.has("gaugings")) {
      results.gaugings.plotEditor.fromJSON(json.getJSONObject("gaugings"));
    }

    if (json.has("paletteIndex")) {
      int colorPaletteIndex = json.getInt("paletteIndex");
      colorPaletteSelector.setSelectedItem(colorPaletteIndex, true);
    }
  }
}
