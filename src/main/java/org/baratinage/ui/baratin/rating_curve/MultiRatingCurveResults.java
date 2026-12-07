package org.baratinage.ui.baratin.rating_curve;

import javax.swing.Icon;
import org.baratinage.AppSetup;
import org.baratinage.ui.container.TabContainer;
import org.baratinage.ui.container.TitledPanel;

public class MultiRatingCurveResults extends TabContainer {

  private static final Icon RC_ICON = AppSetup.ICONS.getCustomAppImageIcon("rating_curve.svg");

  public MultiRatingCurveResults() {
    super(SIDE.LEFT);
  }

  public void clearResults() {
    removeAll();
  }

  public void addResults(String label, RatingCurveResults results) {
    TitledPanel tp = new TitledPanel(results);
    tp.setText(label);
    tp.setIcon(RC_ICON);
    addTab(tp);
  }
}
