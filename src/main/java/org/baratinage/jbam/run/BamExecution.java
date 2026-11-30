package org.baratinage.jbam.run;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.baratinage.AppSetup;
import org.baratinage.jbam.BaM;
import org.baratinage.jbam.PredictionResult;
import org.baratinage.jbam.PredictionResult.PredictionOutputResult;
import org.baratinage.jbam.utils.BamFilesHelpers;
import org.baratinage.jbam.utils.Monitoring;
import org.baratinage.utils.ConsoleLogger;
import org.baratinage.utils.fs.ReadWriteZip;

public class BamExecution {

  public final BaM bam;
  public final String id;
  public final Path workspace;
  public final Monitoring monitoring;

  private volatile boolean isRunning = false;
  private volatile Process bamExecutionProcess = null;
  private final AtomicBoolean cancelRequested = new AtomicBoolean(false);

  public BamExecution(String id, Path workspace, BaM bam) {
    this.id = id;
    this.workspace = workspace;
    this.bam = bam;
    monitoring = new Monitoring(bam, workspace.toString());
  }

  public BaM executeSync(Consumer<String> onConsoleLog)
      throws BamRunError, IOException, InterruptedException {
    isRunning = true;
    try {
      run(onConsoleLog, false);
      Path mainConfigFilePath = Path.of(workspace.toString(), BamFilesHelpers.CONFIG_BAM);
      return BaM.buildFromWorkspace(mainConfigFilePath.toString(), workspace.toString());
    } finally {
      isRunning = false;
    }
  }

  public boolean isRunning() {
    return isRunning;
  }

  // ****************************************************************
  // cancellation

  public boolean isCancelled() {
    return cancelRequested.get();
  }

  public void cancel() {
    if (!cancelRequested.compareAndSet(false, true)) {
      return;
    }
    final Process process = bamExecutionProcess;

    if (process == null) {
      return;
    }

    // for linux/MacOS, use a thread to actually kill the process
    // if process.destroy() hasn't actually closed it.
    process.destroy();
    Thread escalation =
        new Thread(
            () -> {
              try {
                if (!process.waitFor(2, TimeUnit.SECONDS)) {
                  process.destroyForcibly();
                }
              } catch (InterruptedException e) {
                process.destroyForcibly();
                Thread.currentThread().interrupt();
              }
            },
            "bam-cancel-" + id);
    escalation.setDaemon(true);
    escalation.start();
  }

  private BamRunError cancelledException() {
    return new BamRunError(
        BamRunError.BamRunErrorType.CANCELLED, "BaM run '" + id + "' was cancelled.");
  }

  // ****************************************************************
  // zip and copy

  public String zipRun(boolean writeToFile) {
    if (!workspace.toFile().exists()) {
      bam.toFiles(workspace.toString());
    }
    String zipName = id + ".zip";
    Path zipPath = Path.of(AppSetup.PATH_APP_TEMP_DIR, zipName);
    if (writeToFile) {
      // each run being unique, if the zip file exist, there is no need
      // to recreate it; no modification could have occured
      List<String> filesToZip = new ArrayList<>();
      for (File f : workspace.toFile().listFiles()) {
        filesToZip.add(f.getName());
      }
      List<String> filesToIgnore = new ArrayList<>();
      PredictionResult[] predictionResults = bam.getPredictionResults();
      if (predictionResults != null) {
        for (PredictionResult p : predictionResults) {
          for (int k = 0; k < p.outputResults.size(); k++) {
            PredictionOutputResult r = p.outputResults.get(k);
            if (r.spag() != null && r.spag().size() > 1) {
              String s = p.predictionConfig.outputs[k].spagFileName;
              filesToIgnore.add(s);
              if (filesToZip.contains(s)) {
                filesToZip.remove(s);
              }
            }
          }
        }
      }
      String baseDir = workspace.toString();
      String[] filesToZipFullPath =
          filesToZip.stream().map(f -> Path.of(baseDir, f).toString()).toArray(String[]::new);
      ReadWriteZip.flatZip(zipPath.toString(), filesToZipFullPath);
    }
    return zipPath.toString();
  }

  public BamExecution createCopy(String id) {
    return new BamExecution(id, this.workspace, bam);
  }

  // ****************************************************************
  // run

  public static final String EXE_COMMAND =
      BamFilesHelpers.OS.startsWith("windows")
          ? Path.of(BamFilesHelpers.EXE_DIR, String.format("%s.exe", BamFilesHelpers.EXE_NAME))
              .toString()
          : String.format("./%s", BamFilesHelpers.EXE_NAME);

  private void run(Consumer<String> onConsoleLog, boolean verbose)
      throws BamRunError, IOException, InterruptedException {
    if (cancelRequested.get()) {
      throw cancelledException();
    }

    // Delete workspace content
    File workspaceDirFile = new File(workspace.toString());
    if (workspaceDirFile.exists()) {
      ConsoleLogger.log("Deleting workspace content...");
      for (File f : workspaceDirFile.listFiles()) {
        if (!f.isDirectory()) {
          f.delete();
        }
      }
    } else {
      workspaceDirFile.mkdirs();
    }

    bam.toFiles(workspace.toString());

    if (cancelRequested.get()) {
      throw cancelledException();
    }

    String mainConfigFilePath =
        Path.of(workspace.toString(), BamFilesHelpers.CONFIG_BAM).toAbsolutePath().toString();

    String[] cmd = {EXE_COMMAND, "-cf", mainConfigFilePath};
    String cmdString = String.join(" ", cmd);
    ConsoleLogger.log("BaM run command is '" + cmdString + "'.");

    File exeDirectory = new File(BamFilesHelpers.EXE_DIR);
    bamExecutionProcess = Runtime.getRuntime().exec(cmd, null, exeDirectory);

    InputStream inputStream = bamExecutionProcess.getInputStream();
    OutputStream ouputStream = bamExecutionProcess.getOutputStream();
    InputStreamReader inputStreamReader = new InputStreamReader(inputStream);
    BufferedReader bufferReader = new BufferedReader(inputStreamReader);
    List<String> consoleLines = new ArrayList<String>();
    String currentLine = null;

    try {
      while ((currentLine = bufferReader.readLine()) != null) {
        consoleLines.add(currentLine);
        onConsoleLog.accept(currentLine);
        if (verbose) {
          ConsoleLogger.log(currentLine);
        }
      }
    } catch (IOException e) {
      if (!cancelRequested.get()) {
        throw e;
      }
    } finally {
      bufferReader.close();
      inputStreamReader.close();
    }

    if (cancelRequested.get()) {
      throw cancelledException();
    }

    // FIXME: all cases except default have message that should be captured!
    List<String> errMsg = new ArrayList<>();
    boolean inErrMsg = false;
    for (String l : consoleLines) {
      if (l.contains("FATAL ERROR")) {
        inErrMsg = true;
      }
      if (inErrMsg) {
        errMsg.add(l);
      }
      if (l.contains("Press [enter]")) {
        PrintWriter writer = new PrintWriter(ouputStream);
        writer.println();
        writer.flush();
        writer.close();
      }
    }

    bufferReader.close();
    inputStreamReader.close();

    if (inErrMsg) {
      throw new BamRunError(String.join("\n", errMsg));
    }

    if (bamExecutionProcess.waitFor(2, TimeUnit.SECONDS)) {
      if (bamExecutionProcess.exitValue() != 0) {
        throw new BamRunError("BaM encountered an uncaugth Fatal Error!");
      }
    }

    bamExecutionProcess = null;
  }

  // ****************************************************************
  // static constructors

  public static BamExecution buildFromWorkspace(String id, Path workspacePath) {
    File mainConfigFile = Path.of(workspacePath.toString(), BamFilesHelpers.CONFIG_BAM).toFile();
    BaM bam = BaM.buildFromWorkspace(mainConfigFile.getAbsolutePath(), workspacePath.toString());
    return new BamExecution(id, workspacePath, bam);
  }

  public static BamExecution buildFromTempZipArchive(String id) {
    String zipName = id + ".zip";
    Path zipPath = Path.of(AppSetup.PATH_APP_TEMP_DIR, zipName);
    Path workspacePath = Path.of(AppSetup.PATH_BAM_WORKSPACE_DIR, id);
    ReadWriteZip.unzip(zipPath.toString(), workspacePath.toString());
    return buildFromWorkspace(id, workspacePath);
  }
}
