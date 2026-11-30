package org.baratinage.jbam;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.baratinage.jbam.utils.ConfigFile;
import org.baratinage.jbam.utils.PeriodLayout;
import org.baratinage.utils.ConsoleLogger;
import org.baratinage.utils.fs.WriteFile;

public class Model {
  public final String fileName;
  public final String modelId;
  public final int nInput;
  public final int nOutput;
  public final AbstractParameter[] parameters;
  public final String xTra;
  public final String xTraFileName;

  public Model(
      String fileName,
      String modelId,
      int nInput,
      int nOutput,
      AbstractParameter[] parameters,
      String xTra,
      String xTraFileName) {
    this.fileName = fileName;
    this.modelId = modelId;
    this.nInput = nInput;
    this.nOutput = nOutput;
    this.parameters = parameters;
    this.xTra = xTra;
    this.xTraFileName = xTraFileName;

    for (AbstractParameter p : parameters) {
      if (p.name.equals("LogPost")) {
        throw new IllegalArgumentException(
            "No parameters can be named LogPost, it is reserved by BaM!");
      }
    }
  }

  public void toFiles(String workspace, PeriodLayout periodLayout) {
    ConfigFile configFile = new ConfigFile();
    configFile.addItem(modelId, "Model ID", true);
    configFile.addItem(nInput, "nX: number of input variables");
    configFile.addItem(nOutput, "nY: number of output variables");
    configFile.addItem(parameters.length, "nPar: number of parameters theta");

    for (AbstractParameter p : parameters) {
      if (p instanceof VariableParameter vp) {
        vp.toFile(configFile, workspace, periodLayout.getPeriodSetIndex(vp) + 1);
      } else {
        p.toFile(configFile);
      }
    }

    configFile.writeToFile(workspace, fileName);

    try {
      WriteFile.writeLines(Path.of(workspace, xTraFileName), new String[] {xTra});
    } catch (IOException e) {
      ConsoleLogger.error(e);
    }
  }

  @Override
  public String toString() {

    List<String> str = new ArrayList<>();

    str.add(
        String.format(
            "Model '%s' with %d inputs and %d outputs and the following parameters:",
            modelId, nInput, nOutput));
    for (AbstractParameter p : parameters) {
      str.add(p.toString());
    }
    str.add("\nxTra content associated with the model is:");
    str.add("--- xTra content start ---");
    str.add(xTra);
    str.add("--- xTra content end ---");

    return String.join("\n", str);
  }

  public static Model readModel(String workspace, String modelConfigFileName, String xTraFileName) {
    ConfigFile configFile = ConfigFile.readConfigFile(workspace, modelConfigFileName);

    String modelId = configFile.getString(0);
    int nX = configFile.getInt(1);
    int nY = configFile.getInt(2);
    int nPar = configFile.getInt(3);

    AbstractParameter[] parameters = new AbstractParameter[nPar];
    for (int k = 0; k < nPar; k++) {
      parameters[k] = readParameter(configFile, 4 + k * 4, workspace);
    }

    String xTraString;
    try {
      xTraString = Files.readString(Path.of(workspace, xTraFileName));
      xTraString = xTraString.trim();
    } catch (IOException e) {
      ConsoleLogger.error(
          "Model Error: An error occured while reading xTra file'" + xTraFileName + "'!\n" + e);
      return null;
    }

    return new Model(modelConfigFileName, modelId, nX, nY, parameters, xTraString, xTraFileName);
  }

  // Reads one parameter block starting at item 'index'. A parameter always
  // occupies 4 consecutive items: name, initial guess, distribution name and
  // either the distribution parameters or, for a VAR parameter, the name of
  // its dedicated configuration file.
  private static AbstractParameter readParameter(
      ConfigFile configFile, int index, String workspace) {
    String name = configFile.getString(index);
    double initialGuess = configFile.getDouble(index + 1);
    String distribName = configFile.getString(index + 2);

    if (distribName.equals("VAR")) {
      String varParFileName = configFile.getString(index + 3);
      return readVariableParameter(workspace, name, initialGuess, varParFileName);
    }

    DistributionType distType = DistributionType.getDistribFromBamName(distribName);
    if (distType == null) {
      throw new UnsupportedOperationException("Unknown '%s' distribution".formatted(distribName));
    }
    double[] distribParams = configFile.getDoubleArray(index + 3);
    return new Parameter(name, initialGuess, new Distribution(distType, distribParams));
  }

  // A variable parameter configuration file holds 2 header items (nVal, col)
  // followed by nVal parameter blocks.
  private static VariableParameter readVariableParameter(
      String workspace, String name, double initialGuess, String varParFileName) {
    ConfigFile varConfigFile = ConfigFile.readConfigFile(workspace, varParFileName);
    if (varConfigFile == null) {
      throw new IllegalStateException(
          "Model Error: failed to read the variable parameter config file '%s'"
              .formatted(varParFileName));
    }

    int nVal = varConfigFile.getInt(0);
    Integer periodDataColIndex = varConfigFile.getInt(1);

    List<Parameter> subParameters = new ArrayList<>();
    for (int k = 0; k < nVal; k++) {
      AbstractParameter subParameter = readParameter(varConfigFile, 2 + k * 4, workspace);
      if (!(subParameter instanceof Parameter p)) {
        throw new IllegalStateException(
            "Model Error: nested variable parameters are not supported ('%s')".formatted(name));
      }
      subParameters.add(p);
    }

    // periodDataColIndex is used as a period set id, loosing possible previous link with UI
    return new VariableParameter(name, initialGuess, periodDataColIndex.toString(), subParameters);
  }
}
