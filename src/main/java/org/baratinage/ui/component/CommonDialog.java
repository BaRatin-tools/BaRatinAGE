package org.baratinage.ui.component;

import com.formdev.flatlaf.FlatSystemProperties;
import com.formdev.flatlaf.util.SystemFileChooser;
import com.formdev.flatlaf.util.SystemInfo;
import java.awt.Component;
import java.io.File;
import javax.swing.JOptionPane;
import javax.swing.UIManager;
import javax.swing.filechooser.FileFilter;
import org.baratinage.AppSetup;
import org.baratinage.translation.T;

public class CommonDialog {
  private static String defaultOpenTitle = "Open";
  private static String defaultSaveTitle = "Save";

  // native file dialog of the operating system; falls back to JFileChooser if not available
  private static SystemFileChooser fileChooser;

  public static void init() {
    FileChooserShortcuts.init();
    if (SystemInfo.isKDE) {
      // FlatLaf can only show the GTK file dialog, which doesn't know the bookmarks of KDE:
      // JFileChooser is used instead (see FileChooserShortcuts)
      System.setProperty(FlatSystemProperties.USE_SYSTEM_FILE_CHOOSER, "false");
    }
    T.permanent(() -> {
      UIManager.put("FileChooser.openButtonText", T.text("open"));
      UIManager.put("FileChooser.lookInLabelText", T.text("look_in"));

      UIManager.put("FileChooser.saveButtonText", T.text("save"));
      UIManager.put("FileChooser.saveInLabelText", T.text("save_in"));

      UIManager.put("FileChooser.cancelButtonText", T.text("cancel"));
      UIManager.put("FileChooser.cancelButtonToolTipText", T.text("cancel"));

      UIManager.put("FileChooser.fileNameLabelText", T.text("file_name"));
      UIManager.put("FileChooser.filesOfTypeLabelText", T.text("file_type"));
      UIManager.put("FileChooser.acceptAllFileFilterText", T.text("all_files"));
      UIManager.put("FileChooser.upFolderToolTipText", T.text("parent_folder"));
      UIManager.put("FileChooser.homeFolderToolTipText", T.text("desktop"));
      UIManager.put("FileChooser.newFolderToolTipText", T.text("new_folder"));

      // UIManager.put("FileChooser.other.newFolder", "Nouveau");
      // UIManager.put("FileChooser.win32.newFolder", "Nouveau"); // default name of
      // the folder

      UIManager.put("FileChooser.refreshActionLabelText", T.text("refresh"));
      UIManager.put("FileChooser.viewMenuLabelText", T.text("view"));
      UIManager.put("FileChooser.newFolderActionLabelText", T.text("new_folder"));

      // UIManager.put("FileChooser.renameErrorTitleText", "Impossible de renommer le
      // fichier ou dossier");
      // UIManager.put("FileChooser.renameErrorText", "Impossible de renommer");
      // UIManager.put("FileChooser.renameErrorFileExistsText",
      // "Un fichier ou dossier du même nom existe déjà ou le nom spécifié n'est pas
      // valide");

      UIManager.put("FileChooser.viewMenuToolTipText", T.text("view"));
      UIManager.put("FileChooser.listViewActionLabelText", T.text("list_view"));
      UIManager.put("FileChooser.detailsViewActionLabelText", T.text("details_view"));

      defaultOpenTitle = T.text("open");
      defaultSaveTitle = T.text("save");

      resetFileChooser();
    });
  }

  public static void errorDialog(String message) {
    errorDialog(message, null);
  }

  public static void errorDialog(String message, String title) {
    errorDialog(AppSetup.MAIN_FRAME, message, null);
  }

  public static void errorDialog(Component parent, String message, String title) {
    JOptionPane.showOptionDialog(
        parent,
        message,
        title == null ? T.text("error") : title,
        JOptionPane.OK_OPTION,
        JOptionPane.ERROR_MESSAGE,
        null,
        new String[] {T.text("ok")},
        "");
  }

  public static void warnDialog(String message) {
    warnDialog(message, null);
  }

  public static void warnDialog(String message, String title) {
    warnDialog(AppSetup.MAIN_FRAME, message, null);
  }

  public static void warnDialog(Component parent, String message, String title) {
    JOptionPane.showOptionDialog(
        AppSetup.MAIN_FRAME,
        message,
        title == null ? T.text("warning") : title,
        JOptionPane.OK_OPTION,
        JOptionPane.WARNING_MESSAGE,
        null,
        new String[] {T.text("ok")},
        "");
  }

  public static void infoDialog(String message) {
    infoDialog(message, null);
  }

  public static void infoDialog(String message, String title) {
    infoDialog(AppSetup.MAIN_FRAME, message, null);
  }

  public static void infoDialog(Component parent, String message, String title) {
    String[] okOption = new String[] {T.text("ok")};
    JOptionPane.showOptionDialog(
        parent,
        message,
        title == null ? T.text("info") : title,
        JOptionPane.OK_OPTION,
        JOptionPane.INFORMATION_MESSAGE,
        null,
        okOption,
        okOption[0]);
  }

  public static boolean confirmDialog(String message) {
    return confirmDialog(message, null);
  }

  public static boolean confirmDialog(String message, String title) {
    return confirmDialog(AppSetup.MAIN_FRAME, message, title);
  }

  public static boolean confirmDialog(Component parent, String message, String title) {
    String[] yesNoOptions = new String[] {T.text("ok"), T.text("cancel")};
    int response =
        JOptionPane.showOptionDialog(
            parent,
            message,
            title == null ? T.text("warning") : title,
            JOptionPane.YES_NO_OPTION,
            JOptionPane.WARNING_MESSAGE,
            null,
            yesNoOptions,
            yesNoOptions[1]);
    return response == JOptionPane.YES_OPTION;
  }

  public static File openFileDialog(
      String title, CustomFileFilter fileFilter, CustomFileFilter... otherFileFilters) {
    return openFileDialog(AppSetup.MAIN_FRAME, title, fileFilter, otherFileFilters);
  }

  public static File openFileDialog(
      Component parent,
      String title,
      CustomFileFilter fileFilter,
      CustomFileFilter... otherFileFilters) {
    SystemFileChooser fileChooser =
        configureFileChooser(
            title == null ? defaultOpenTitle : title, null, fileFilter, otherFileFilters);
    int result = fileChooser.showOpenDialog(parent);
    if (result != SystemFileChooser.APPROVE_OPTION) {
      return null;
    }
    return fileChooser.getSelectedFile(); // can be null
  }

  public static File saveFileDialog(
      String defaultFileName,
      String dialogTitle,
      CustomFileFilter fileFilter,
      CustomFileFilter... otherFileFilters) {
    return saveFileDialog(
        AppSetup.MAIN_FRAME, defaultFileName, dialogTitle, fileFilter, otherFileFilters);
  }

  public static File saveFileDialog(
      Component parent,
      String defaultFileName,
      String dialogTitle,
      CustomFileFilter fileFilter,
      CustomFileFilter... otherFileFilters) {

    SystemFileChooser fileChooser =
        configureFileChooser(
            dialogTitle == null ? defaultSaveTitle : dialogTitle,
            defaultFileName,
            fileFilter,
            otherFileFilters);

    int result = fileChooser.showSaveDialog(parent);

    if (result != SystemFileChooser.APPROVE_OPTION) {
      return null;
    }
    File file = fileChooser.getSelectedFile();
    if (file == null) {
      return null;
    }

    // the file dialog already asks for confirmation if the chosen file exists; it only needs to be
    // asked here if adding the missing extension leads to a different file.
    if (fileChooser.getFileFilter() instanceof SystemFileChooser.FileNameExtensionFilter filter) {
      File fileWithExtension = addExtension(file, filter.getExtensions());
      if (!fileWithExtension.equals(file)
          && fileWithExtension.exists()
          && !confirmDialog(T.html("file_already_exists_overwrite"), T.text("overwrite_file"))) {
        return null;
      }
      file = fileWithExtension;
    }

    return file;
  }

  private static boolean hasExtension(File file, String... extensions) {
    String path = file.getAbsolutePath();
    String lowerCasePath = path.toLowerCase();
    boolean hasExt = false;
    for (String ext : extensions) {
      if (lowerCasePath.endsWith("." + ext.toLowerCase())) {
        hasExt = true;
        break;
      }
    }
    return hasExt;
  }

  private static File addExtension(File file, String... extensions) {
    if (!hasExtension(file, extensions)) {
      file = new File(file.getAbsolutePath() + "." + extensions[0]);
    }
    return file;
  }

  private static void resetFileChooser() {
    fileChooser = new SystemFileChooser();
    fileChooser.setCurrentDirectory(new File(AppSetup.PATH_APP_ROOT_DIR));
    fileChooser.setAcceptAllFileFilterUsed(false);
    fileChooser.setFileSelectionMode(SystemFileChooser.FILES_ONLY);
  }

  public static File saveDirDialog(String title) {

    SystemFileChooser fileChooser = new SystemFileChooser();
    fileChooser.setCurrentDirectory(new File(AppSetup.PATH_APP_ROOT_DIR));
    fileChooser.setFileSelectionMode(SystemFileChooser.DIRECTORIES_ONLY);
    fileChooser.setDialogTitle(title);

    int result = fileChooser.showOpenDialog(AppSetup.MAIN_FRAME);
    if (result != SystemFileChooser.APPROVE_OPTION) {
      return null;
    }

    File selectedDirectory = fileChooser.getSelectedFile();
    if (selectedDirectory == null || !selectedDirectory.isDirectory()) {
      return null;
    }

    if (selectedDirectory.exists()) {
      // should check that it is empty or send a warning?
    }

    return selectedDirectory;
  }

  private static SystemFileChooser configureFileChooser(
      String title,
      String defaultFileName,
      CustomFileFilter fileFilter,
      CustomFileFilter... otherFileFilters) {
    if (fileChooser == null) {
      resetFileChooser();
    }
    fileChooser.setSelectedFile(
        defaultFileName == null || defaultFileName.isEmpty()
            ? null
            : new File(fileChooser.getCurrentDirectory(), defaultFileName));
    fileChooser.setDialogTitle(title);
    fileChooser.resetChoosableFileFilters();
    if (fileFilter != null) {
      fileChooser.addChoosableFileFilter(toSystemFileFilter(fileFilter));
    }
    for (CustomFileFilter ff : otherFileFilters) {
      fileChooser.addChoosableFileFilter(toSystemFileFilter(ff));
    }
    if (fileFilter == null) {
      fileChooser.addChoosableFileFilter(fileChooser.getAcceptAllFileFilter());
    }
    return fileChooser;
  }

  private static SystemFileChooser.FileNameExtensionFilter toSystemFileFilter(
      CustomFileFilter fileFilter) {
    return new SystemFileChooser.FileNameExtensionFilter(
        fileFilter.getDescription(), fileFilter.getExtensions());
  }

  public static class CustomFileFilter extends FileFilter {

    private String description;
    private String[] extensions;

    public CustomFileFilter(String description, String... extensions) {
      this.description = description + " (." + String.join(", .", extensions) + ")";
      this.extensions = extensions;
    }

    @Override
    public boolean accept(File f) {
      if (f.isDirectory()) {
        return true;
      }
      String fName = f.getName().toLowerCase();
      for (String ext : extensions) {
        if (fName.endsWith("." + ext.toLowerCase())) {
          return true;
        }
      }
      return false;
    }

    @Override
    public String getDescription() {
      return description;
    }

    public String[] getExtensions() {
      return extensions;
    }
  }
}
