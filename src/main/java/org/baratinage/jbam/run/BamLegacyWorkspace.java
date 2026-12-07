package org.baratinage.jbam.run;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipFile;
import org.baratinage.AppSetup;
import org.baratinage.jbam.RunOptions;
import org.baratinage.jbam.utils.BamFilesHelpers;
import org.baratinage.utils.ConsoleLogger;
import org.baratinage.utils.fs.DirUtils;
import org.baratinage.utils.fs.ReadWriteZip;
import org.json.JSONObject;

public class BamLegacyWorkspace {

  public static String resolveRunZipFileName(JSONObject json) {
    // current key: run id without extension
    String runId = json.optString("bamRunId", null);
    if (runId != null && !runId.isBlank()) {
      return runId.endsWith(".zip") ? runId : runId + ".zip";
    }
    // legacy key (pre-2023-07): already a zip file name
    String zipFileName = json.optString("bamRunZipFileName", null);
    if (zipFileName != null && !zipFileName.isBlank()) {
      return zipFileName.endsWith(".zip") ? zipFileName : zipFileName + ".zip";
    }
    return null;
  }

  public static BamGroupExecution buildFromLegacyZip(Path zipArchive) {

    Path zipPath = zipArchive.toAbsolutePath();
    String zipName = zipPath.getFileName().toString();
    String id =
        zipName.endsWith(".zip")
            ? zipName.substring(0, zipName.length() - ".zip".length())
            : zipName;
    Path workspace = Path.of(AppSetup.PATH_BAM_WORKSPACE_DIR, id);

    if (workspace.toFile().exists()) {
      DirUtils.deleteDir(workspace.toFile());
    }

    boolean success = ReadWriteZip.unzip(zipArchive.toString(), workspace.toString());
    if (!success) return null;

    // BamGroupExecution group = new BamGroupExecution(id, workspace);
    Path run1 = Path.of(workspace.toString(), BamGroupExecution.getRunId(0));
    Path run2 = Path.of(workspace.toString(), BamGroupExecution.getRunId(1));

    try {
      // create the two run directories
      Files.createDirectories(run1);
      Files.createDirectories(run2);

      // get all original files
      List<Path> legacyFiles;
      try (Stream<Path> files = Files.list(workspace)) {
        legacyFiles = files.filter(Files::isRegularFile).toList();
      }

      // and copy them in the new run folders
      for (Path file : legacyFiles) {
        Files.copy(file, run1.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        Files.copy(file, run2.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
      }

      // run-1 must not read predictions, run-2 must only read predictions
      new RunOptions(BamFilesHelpers.CONFIG_RUN_OPTIONS, true, true, true, false)
          .toFiles(run1.toString());
      new RunOptions(BamFilesHelpers.CONFIG_RUN_OPTIONS, false, false, false, true)
          .toFiles(run2.toString());

      // prediction files are irrelevant to run-1; dropping them avoids re-zipping them on save
      try (Stream<Path> files = Files.list(run1)) {
        for (Path file : files.toList()) {
          String name = file.getFileName().toString();
          if (name.startsWith("output_") || name.startsWith("Config_Pred")) {
            Files.delete(file);
          }
        }
      }

      // remove the legacy flat layout so zipRun only sees run-1/ and run-2/
      for (Path file : legacyFiles) {
        Files.delete(file);
      }

      return BamGroupExecution.buildFromWorkspace(workspace);
    } catch (IOException e) {
      ConsoleLogger.error(e);
      return null;
    }
  }

  public static boolean isLegacyZip(Path zipPath) {
    try (ZipFile zip = new ZipFile(zipPath.toString())) {
      // if the main config file of BaM is found at the root
      return zip.getEntry(BamFilesHelpers.CONFIG_BAM) != null;
    } catch (Exception e) {
      ConsoleLogger.error(e);
      return false;
    }
  }
}
