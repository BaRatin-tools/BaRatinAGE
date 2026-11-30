package org.baratinage.ui.bam.run;

import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JProgressBar;
import javax.swing.SwingWorker;
import org.baratinage.AppSetup;
import org.baratinage.jbam.run.BamGroupExecution;
import org.baratinage.jbam.run.BamGroupExecution.BamGroupProgress;
import org.baratinage.jbam.run.BamRunError;
import org.baratinage.translation.T;
import org.baratinage.ui.component.CommonDialog;
import org.baratinage.ui.component.ProgressBar;
import org.baratinage.ui.component.SimpleLogger;
import org.baratinage.ui.config.ConfigItem.SCOPE;
import org.baratinage.ui.container.SimpleFlowPanel;
import org.baratinage.utils.ConsoleLogger;

public class BamExecutionDialog extends JDialog {

  private final BamGroupExecution group;

  private final ProgressBar runProgressBar;
  private final JProgressBar overallProgressBar;
  private final JButton cancelButton;
  private final JButton closeButton;
  private final SimpleLogger logger;
  private final JCheckBox showHideLoggerButton;
  private final JCheckBox closeOnSuccessButton;

  public BamExecutionDialog(BamGroupExecution group) {
    super(AppSetup.MAIN_FRAME, true);
    this.group = group;

    runProgressBar = new ProgressBar();
    overallProgressBar = new JProgressBar(0, 1000);
    overallProgressBar.setStringPainted(true);
    overallProgressBar.setString("");

    cancelButton = new JButton(T.text("cancel"));
    cancelButton.addActionListener(e -> cancel());

    closeButton = new JButton(T.text("close"));
    closeButton.setEnabled(false);
    closeButton.addActionListener(e -> dispose());

    logger = new SimpleLogger();
    logger.setPreferredSize(new Dimension(700, 300));
    logger.setMinimumSize(new Dimension(700, 300));

    showHideLoggerButton = new JCheckBox(T.text("pref_hide_bam_console"));
    showHideLoggerButton.setSelected(AppSetup.CONFIG.HIDE_BAM_CONSOLE.get());
    showHideLoggerButton.addActionListener(e -> {
      resetContent();
      AppSetup.CONFIG.HIDE_BAM_CONSOLE.set(showHideLoggerButton.isSelected(), SCOPE.PROJECT);
    });

    closeOnSuccessButton = new JCheckBox(T.text("pref_close_bam_console_on_success"));
    closeOnSuccessButton.setSelected(AppSetup.CONFIG.CLOSE_BAM_DIALOG_ON_SUCCESS.get());
    closeOnSuccessButton.addActionListener(e ->
        AppSetup.CONFIG.CLOSE_BAM_DIALOG_ON_SUCCESS.set(
            closeOnSuccessButton.isSelected(), SCOPE.PROJECT));

    resetContent();
    setTitle(T.text("bam_running"));

    addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowClosing(WindowEvent e) {}
        });
  }

  private void resetContent() {
    SimpleFlowPanel pbPanel = new SimpleFlowPanel(true);
    pbPanel.setGap(5);
    pbPanel.addChild(runProgressBar, true);
    pbPanel.addChild(overallProgressBar, true);
    pbPanel.addChild(cancelButton, false);

    SimpleFlowPanel mainPanel = new SimpleFlowPanel(true);
    mainPanel.setPadding(5);
    mainPanel.setGap(5);
    mainPanel.addChild(pbPanel, false);
    if (!showHideLoggerButton.isSelected()) {
      mainPanel.addChild(logger, true);
    }
    mainPanel.addChild(showHideLoggerButton, false);
    mainPanel.addChild(closeOnSuccessButton, false);
    mainPanel.addChild(closeButton, false);

    setContentPane(mainPanel);
    pack();
  }

  private void cancel() {
    ConsoleLogger.log("Cancelling BaM group run...");
    cancelButton.setEnabled(false);
    group.cancel();
  }

  /**
   * Runs the group off the EDT. onDone is always called (on the EDT) when the run is over, whether
   * it succeeded, failed or was cancelled. onSuccess is only called on success.
   */
  public void executeGroup(Consumer<BamGroupExecution> onSuccess, Runnable onDone) {
    SwingWorker<Void, Object> worker =
        new SwingWorker<>() {
          private Exception exception = null;

          @Override
          protected Void doInBackground() {
            group.setOnLog(log -> publish(log));
            group.setOnProgress(progress -> publish(progress));
            try {
              group.run();
            } catch (BamRunError | IOException | InterruptedException e) {
              ConsoleLogger.error(e);
              exception = e;
            }
            return null;
          }

          @Override
          protected void process(List<Object> chunks) {
            List<String> logs = new ArrayList<>();
            for (Object chunk : chunks) {
              if (chunk instanceof String log) {
                logs.add(log);
              } else if (chunk instanceof BamGroupProgress p) {
                runProgressBar.update(
                    p.stepId(), p.stepProgress(), p.stepTotal(), p.currentStep(), p.totalSteps());
                overallProgressBar.setValue(Math.round(p.overallProgress() * 1000f));
                overallProgressBar.setString(String.format("%.0f %%", p.overallProgress() * 100f));
              }
            }
            if (!logs.isEmpty()) {
              logger.addLogs(logs.toArray(new String[0]));
            }
          }

          @Override
          protected void done() {
            cancelButton.setEnabled(false);
            closeButton.setEnabled(true);

            try {
              if (group.isCancelled()) {
                setTitle(T.text("bam_canceled"));
                runProgressBar.update("canceled", 0, 0, 0, 0);
                return;
              }
              if (exception != null) {
                setTitle(T.text("bam_error"));
                runProgressBar.update("error", 0, 0, 0, 0);
                errorMessageDialog(exception);
                return;
              }

              // List<BamExecution> runs = group.getExecutions();
              // if (runs.isEmpty()) {
              //   setTitle(T.text("bam_error"));
              //   showError(new Exception("No BaM run was executed."));
              //   return;
              // }

              // setTitle(T.text("bam_result_processing"));
              // runProgressBar.setString(T.text("bam_result_processing"));
              // BamExecution firstRun = runs.get(0);
              // RunConfigAndRes result =
              //     RunConfigAndRes.buildFromWorkspace(firstRun.id, firstRun.workspace);
              onSuccess.accept(group);

              setTitle(T.text("bam_done"));
              runProgressBar.update("done", 0, 0, 0, 0);
              overallProgressBar.setValue(1000);
              if (closeOnSuccessButton.isSelected()) {
                dispose();
              }
            } finally {
              onDone.run();
            }
          }
        };

    worker.execute();

    pack();
    setLocationRelativeTo(AppSetup.MAIN_FRAME);
    setVisible(true);
  }

  public void errorMessageDialog(Exception error) {
    String msg = "";
    if (error instanceof BamRunError bre) {
      if (bre.type == BamRunError.BamRunErrorType.UNKNOWN) {
        if (bre.originalErrorMessage == null) {
          msg = T.html("bam_run_error_unknown_error", "<no error message>");
        } else {
          msg =
              T.html("bam_run_error_unknown_error", bre.originalErrorMessage.replace("\n", "<br>"));
        }
      } else {
        // TODO: make a proper mapping with the appropriate key (see: class BamRunException)
        msg = T.html(bre.originalErrorMessage);
      }
    } else {
      msg = error.getLocalizedMessage();
    }
    CommonDialog.errorDialog(msg, T.text("bam_error"));
  }
}
