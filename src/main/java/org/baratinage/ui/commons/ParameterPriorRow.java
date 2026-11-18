package org.baratinage.ui.commons;

import java.util.ArrayList;
import java.util.List;
import javax.swing.JLabel;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.baratinage.jbam.Distribution;
import org.baratinage.ui.component.EquationLabel;
import org.baratinage.ui.component.SimpleNumberField;

public class ParameterPriorRow {

  public final JLabel icon = new JLabel();
  public final EquationLabel symbolAndUnit =
      new EquationLabel(); // FIXME: I should split symbol and unit
  public final JLabel label = new JLabel();
  public final DistributionField field = new DistributionField();
  public final SimpleNumberField initialGuess = new SimpleNumberField();

  private boolean autoInitialGuess = false;
  private boolean isEnabled = false;

  public ParameterPriorRow() {
    field.addChangeListener(l -> updateInitialGuessField());
    field.addChangeListener(l -> fireChangeListeners());
    initialGuess.addChangeListener(l -> fireChangeListeners());
  }

  public void setAutoInitialGuess(boolean auto) {
    autoInitialGuess = auto;
    updateInitialGuessField();
    updateEnableState();
  }

  public void setEnabled(boolean enabled) {
    isEnabled = enabled;
    updateEnableState();
  }

  protected void updateEnableState() {
    field.setEnabled(isEnabled);
    initialGuess.setEnabled(isEnabled && !autoInitialGuess);
  }

  protected void updateInitialGuessField() {
    if (!autoInitialGuess) {
      return;
    }
    Distribution dist = field.getDistribution();
    if (dist != null) {
      Double median = dist.getMedian();
      if (median != null) {
        initialGuess.setValue(median);
      }
    } else {
      initialGuess.setValue(Double.NaN);
    }
  }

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
}
