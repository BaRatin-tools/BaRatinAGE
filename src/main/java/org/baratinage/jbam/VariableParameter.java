package org.baratinage.jbam;

import java.util.ArrayList;
import java.util.List;
import org.baratinage.jbam.utils.BamFilesHelpers;
import org.baratinage.jbam.utils.ConfigFile;

public final class VariableParameter extends AbstractParameter {

  public final String periodSetId;
  public final List<Parameter> subParameters;

  public VariableParameter(
      String name, double initialGuess, String periodSetId, List<Parameter> subParameters) {
    super(name, initialGuess);
    this.periodSetId = periodSetId;
    List<Parameter> sp = new ArrayList<>();
    for (int k = 0; k < subParameters.size(); k++) {
      sp.add(subParameters.get(k).getRenamedClone("%s_%d".formatted(name, k + 1)));
    }
    this.subParameters = List.copyOf(sp); // make it immutable, do not tolerate null item
  }

  @Override
  public VariableParameter getRenamedClone(String name) {
    return new VariableParameter(name, initialGuess, periodSetId, subParameters);
  }

  public void toFile(ConfigFile modelConfigFile, String workspace, int periodColumnIndex) {
    toFile(modelConfigFile);

    if (periodColumnIndex == -1) {
      throw new IllegalArgumentException(
          "'periodColumnIndex' must >= 0, got %d".formatted(periodColumnIndex));
    }
    ConfigFile varParConfigFile = new ConfigFile();
    varParConfigFile.addItem(
        subParameters.size(), "nVal: number of distinct values that the parameter can take");

    varParConfigFile.addItem(periodColumnIndex, "col: column in data file giving the index series");
    for (Parameter p : subParameters) {
      p.toFile(varParConfigFile);
    }
    varParConfigFile.writeToFile(workspace, BamFilesHelpers.CONFIG_VAR_PAR.formatted(name));
  }

  @Override
  public void toFile(ConfigFile modelConfigFile) {

    modelConfigFile.addItem(name, "Parameter name -----", true);
    modelConfigFile.addItem(initialGuess, "Initial guess");
    modelConfigFile.addItem("VAR", "Prior distribution", true);
    modelConfigFile.addItem(
        BamFilesHelpers.CONFIG_VAR_PAR.formatted(name), "Prior parameters", true);
  }

  @Override
  public String toString() {
    return "%s - Variable Parameter with %d sub-parameters"
        .formatted(super.toString(), this.subParameters.size());
  }
}
