package org.baratinage.ui.bam;

import org.baratinage.jbam.PredictionConfig;
import org.baratinage.jbam.utils.PeriodLayout;

public interface IPredictionMaster {

  @Deprecated
  public PredExpSet getPredExps();

  public PredictionConfig[] getPredictionConfigs(PeriodLayout periodLayout);
}
