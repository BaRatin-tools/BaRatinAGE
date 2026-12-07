package org.baratinage.ui.bam.run;

import java.awt.Font;
import java.nio.file.Path;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JOptionPane;
import org.baratinage.AppSetup;
import org.baratinage.jbam.CalibrationConfig;
import org.baratinage.jbam.PredictionConfig;
import org.baratinage.jbam.run.BamGroupExecution;
import org.baratinage.translation.T;
import org.baratinage.utils.Misc;
import org.baratinage.utils.fs.DirUtils;

public class BamExecutionController {

  public final BamExeConfig config = new BamExeConfig();
  public final JButton runButton = new JButton();

  private Consumer<BamGroupExecution> onDone = _ -> {};
  private boolean isRunning = false;

  public BamExecutionController() {
    runButton.setFont(runButton.getFont().deriveFont(Font.BOLD));
    runButton.addActionListener(e -> run());
  }

  public void setOnDone(Consumer<BamGroupExecution> onDone) {
    this.onDone = onDone == null ? _ -> {} : onDone;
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

    DirUtils.createDir(workspace.toString());

    BamGroupExecution group = new BamGroupExecution(id, workspace);
    group.configure(calibConfig, predConfig);

    isRunning = true;
    runButton.setEnabled(false);

    BamExecutionDialog dialog = new BamExecutionDialog(group);
    dialog.executeGroup(
        result -> onDone.accept(result),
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
}
