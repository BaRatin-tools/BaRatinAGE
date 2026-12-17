package org.baratinage.ui.bam.run;

import java.awt.Font;
import java.nio.file.Path;
import javax.swing.JButton;
import javax.swing.JOptionPane;
import org.baratinage.AppSetup;
import org.baratinage.jbam.CalibrationConfig;
import org.baratinage.jbam.PredictionConfig;
import org.baratinage.jbam.run.BamGroupExecution;
import org.baratinage.jbam.run.BamLegacyWorkspace;
import org.baratinage.translation.T;
import org.baratinage.ui.bam.BamConfig;
import org.baratinage.ui.bam.sync.ConfigSnapshot;
import org.baratinage.utils.ConsoleLogger;
import org.baratinage.utils.Misc;
import org.baratinage.utils.fs.DirUtils;
import org.json.JSONObject;

public class BamExecutionController {

  public final BamExeConfig config = new BamExeConfig();
  public final JButton runButton = new JButton();

  private Runnable onDone = () -> {};
  private boolean isRunning = false;
  private ConfigSnapshot lastRunSnapshot = null;
  private BamGroupExecution lastRunResults = null;

  public BamExecutionController() {
    runButton.setFont(runButton.getFont().deriveFont(Font.BOLD));
    runButton.addActionListener(e -> run());
  }

  public void setOnDone(Runnable onDone) {
    this.onDone = onDone == null ? () -> {} : onDone;
  }

  public ConfigSnapshot getLastRunSnapshot() {
    return lastRunSnapshot;
  }

  public BamGroupExecution getLastRunResults() {
    return lastRunResults;
  }

  private void run() {
    if (isRunning) {
      return;
    }
    if (!config.canRun()) {
      popupInvalidConfigurationError();
      return;
    }

    String id = Misc.getTimeStampedId();
    Path workspace = Path.of(AppSetup.PATH_BAM_WORKSPACE_DIR, id);

    CalibrationConfig calibConfig = config.buildCalibrationConfig(workspace.toString());
    PredictionConfig[] predConfig = config.buildPredictionConfigs(workspace.toString());
    ConfigSnapshot runSnapshot = ConfigSnapshot.from(calibConfig, predConfig);

    DirUtils.createDir(workspace.toString());

    BamGroupExecution group = new BamGroupExecution(id, workspace);
    group.configure(calibConfig, predConfig);

    isRunning = true;
    runButton.setEnabled(false);

    BamExecutionDialog dialog = new BamExecutionDialog(group);
    dialog.executeGroup(
        result -> {
          lastRunSnapshot = runSnapshot;
          lastRunResults = result;
          // onDone.accept(result);
          onDone.run();
        },
        () -> {
          isRunning = false;
          runButton.setEnabled(true);
        });
  }

  private void popupInvalidConfigurationError() {
    // FIXME: find a way to have more explicit error messages
    JOptionPane.showOptionDialog(
        AppSetup.MAIN_FRAME,
        T.text("cannot_run_invalid_configuration"),
        T.text("error"),
        JOptionPane.OK_OPTION,
        JOptionPane.ERROR_MESSAGE,
        null,
        new String[] {T.text("ok")},
        "");
  }

  public BamConfig toJSON() {
    BamConfig config = new BamConfig(0);
    if (lastRunSnapshot != null) {
      config.JSON.put("configSnapshot", lastRunSnapshot.toJson());
    }
    if (lastRunResults == null) {
      return config;
    }
    config.JSON.put("bamRunId", lastRunResults.id);
    String zipName = lastRunResults.id + ".zip";
    Path zipPath = Path.of(AppSetup.PATH_APP_TEMP_DIR, zipName);
    lastRunResults.zipRun(zipPath.toString());
    config.FILE_PATHS.add(zipPath.toString());
    return config;
  }

  public void fromJSON(BamConfig config) {
    if (config.JSON.has("configSnapshot")) {
      lastRunSnapshot = ConfigSnapshot.fromJson(config.JSON.getJSONObject("configSnapshot"));
    }
    if (config.JSON.has("bamRunId")) {
      String runId = config.JSON.getString("bamRunId");
      String zipName = runId + ".zip";
      Path zipPath = Path.of(AppSetup.PATH_APP_TEMP_DIR, zipName);
      lastRunResults = BamGroupExecution.buildFromZip(zipPath);
    }
  }

  public void fromJSON(JSONObject json) {
    String zipFileName = BamLegacyWorkspace.resolveRunZipFileName(json);
    if (zipFileName != null) {
      Path zipPath = Path.of(AppSetup.PATH_APP_TEMP_DIR, zipFileName);
      if (BamLegacyWorkspace.isLegacyZip(zipPath)) {
        lastRunResults = BamLegacyWorkspace.buildFromLegacyZip(zipPath);
      } else {
        lastRunResults = BamGroupExecution.buildFromZip(zipPath);
      }
    } else {
      ConsoleLogger.log("missing 'bamRunZipFileName'");
    }
    lastRunSnapshot = null;
    if (json.has("configSnapshot")) {
      ConfigSnapshot storedSnapshot = ConfigSnapshot.fromJson(json.optJSONObject("configSnapshot"));
      if (storedSnapshot != null) {
        lastRunSnapshot = storedSnapshot;
      } else {
        ConsoleLogger.log("ignoring outdated or invalid 'configSnapshot'");
      }
    }
  }
}
