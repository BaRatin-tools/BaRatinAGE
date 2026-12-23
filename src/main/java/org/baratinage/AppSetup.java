package org.baratinage;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.FlatSystemProperties;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.GraphicsEnvironment;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Set;
import java.util.TimeZone;
import java.util.jar.Attributes;
import java.util.jar.Manifest;
import javax.swing.JLabel;
import javax.swing.UIManager;
import org.baratinage.jbam.utils.BamFilesHelpers;
import org.baratinage.translation.T;
import org.baratinage.ui.MainFrame;
import org.baratinage.ui.component.CommonDialog;
import org.baratinage.ui.component.SimpleNumberField;
import org.baratinage.ui.component.SimpleTextField;
import org.baratinage.ui.config.ConfigSet;
import org.baratinage.ui.shortcuts.ShortcutManager;
import org.baratinage.utils.ConsoleLogger;
import org.baratinage.utils.LinuxAppearance;
import org.baratinage.utils.Misc;
import org.baratinage.utils.fs.DirUtils;

public class AppSetup {

  // setting up all main paths to directories and files
  private static String getAppRootDir() {
    if (IS_PACKAGED) {
      return Path.of(System.getProperty("jpackage.app-path")).getParent().toString();
    } else {
      return Paths.get("").toAbsolutePath().toString();
    }
  }

  public static final String OS = System.getProperty("os.name").toLowerCase();
  public static final boolean IS_WINDOWS = OS.startsWith("windows");
  public static final boolean IS_LINUX = OS.startsWith("linux");

  public static final boolean IS_PACKAGED = System.getProperty("jpackage.app-path") != null;
  public static final String APP_NAME = "BaRatinAGE";
  public static final String APP_INSTANCE_ID = Misc.getTimeStampedId();
  public static final String PATH_APP_ROOT_DIR = getAppRootDir();
  public static final String PATH_APP_TEMP_DIR =
      Path.of(System.getProperty("java.io.tmpdir"), "baratinage", APP_INSTANCE_ID).toString();

  public static Attributes MANIFEST_MAIN_ATTRIBUTES;

  public static final String PATH_BAM_WORKSPACE_DIR =
      Path.of(PATH_APP_ROOT_DIR, "exe", "bam_workspace", APP_INSTANCE_ID).toString();

  public static final String PATH_RESSOURCES_DIR =
      Path.of(PATH_APP_ROOT_DIR, "resources").toString();
  public static final String PATH_I18N_RESSOURCES_DIR =
      Path.of(PATH_APP_ROOT_DIR, "resources", "i18n").toString();
  public static final String PATH_ICONS_RESOURCES_DIR =
      Path.of(PATH_APP_ROOT_DIR, "resources", "icons").toString();
  public static final String PATH_FONTS_RESOURCES_DIR =
      Path.of(PATH_APP_ROOT_DIR, "resources", "fonts").toString();
  public static final String PATH_TRANSLATIONS_DIR =
      Path.of(PATH_APP_ROOT_DIR, "resources", "i18n").toString();

  private static String getConfigDir() {
    File configDir = null;
    if (IS_WINDOWS) {
      String appData = System.getenv("APPDATA");
      configDir = new File(appData, "%s".formatted(APP_NAME));
    } else {
      configDir = new File(System.getProperty("user.home"), ".config/%s".formatted(APP_NAME));
    }
    if (!configDir.exists()) {
      configDir.mkdirs();
    }
    return configDir.toString();
  }

  public static final String PATH_CONFIGURATION_DIR = getConfigDir();

  public static final String PATH_CONFIGURATION_FILE =
      Path.of(PATH_CONFIGURATION_DIR, "config.json").toString();
  public static final String PATH_SHORTCUTS_FILE =
      Path.of(PATH_CONFIGURATION_DIR, "shortcuts.json").toString();

  // setting up config, shortcuts, colors and icons (order matters)
  public static ConfigSet CONFIG;
  public static ShortcutManager SHORTCUTS;
  public static AppColors COLORS;
  public static AppIcons ICONS;

  // theme in use: either the system theme or the one set in the preferences
  public static boolean IS_DARK_MODE;

  // font size of the system, as detected by FlatLaf; 0 if unknown
  private static int systemFontSize = 0;

  // setting up variable
  public static final Font KO_FONT = getKoreanFont();

  public static MainFrame MAIN_FRAME;

  public static void setup() {
    CONFIG = new ConfigSet();
    CONFIG.loadConfig();
    SHORTCUTS = new ShortcutManager();
    SHORTCUTS.loadShortcuts();

    ConsoleLogger.log(String.format("BaRatinAGE root directory: %s", PATH_APP_ROOT_DIR));

    MANIFEST_MAIN_ATTRIBUTES = getManifestMainAttributes();
    if (MANIFEST_MAIN_ATTRIBUTES != null) {
      ConsoleLogger.log(
          "BaRatinAGE version is: " + MANIFEST_MAIN_ATTRIBUTES.getValue("Project-Version"));
    }

    DirUtils.createDir(PATH_APP_TEMP_DIR);
    DirUtils.createDir(PATH_BAM_WORKSPACE_DIR);

    BamFilesHelpers.EXE_DIR = Path.of(PATH_APP_ROOT_DIR, "exe").toString();

    setupLookAndFeel();
    Font systemFont = UIManager.getLookAndFeelDefaults().getFont("defaultFont");
    systemFontSize = systemFont == null ? 0 : systemFont.getSize();

    if (CONFIG.LANGUAGE_KEY.get().equals("ko")) {
      setDefaultFont(KO_FONT, getFontSize());
    } else {
      setDefaultFont(getFontSize());
    }

    TimeZone.setDefault(TimeZone.getTimeZone("UTC"));

    COLORS = new AppColors();
    ICONS = new AppIcons();

    T.init();
    SimpleTextField.init();
    SimpleNumberField.init();
    CommonDialog.init();
  }

  public static void clearTempDir() {
    DirUtils.deleteDirContent(PATH_APP_TEMP_DIR);
  }

  public static void cleanup() {
    CONFIG.saveConfig();
    SHORTCUTS.saveConfig();
    DirUtils.deleteDir(PATH_APP_TEMP_DIR);
    DirUtils.deleteDir(PATH_BAM_WORKSPACE_DIR);
  }

  private static void setupLookAndFeel() {
    IS_DARK_MODE = CONFIG.DARK_MODE.get();
    Color accentColor = null; // null means default FlatLaf accent color
    if (IS_LINUX && CONFIG.FOLLOW_SYSTEM_LOOK.get()) {
      LinuxAppearance appearance = LinuxAppearance.read();
      if (appearance.darkMode() != null) {
        IS_DARK_MODE = appearance.darkMode();
      }
      accentColor = appearance.accentColor();
      // FlatLaf uses the font of the desktop, except if it is the Ubuntu font
      System.setProperty(FlatSystemProperties.USE_UBUNTU_FONT, "true");
    } else {
      System.clearProperty(FlatSystemProperties.USE_UBUNTU_FONT);
    }
    Color systemAccentColor = accentColor;
    FlatLaf.setSystemColorGetter(name -> name.equals("accent") ? systemAccentColor : null);

    try {
      try {
        if (IS_DARK_MODE) {
          UIManager.setLookAndFeel(new FlatDarkLaf());
        } else {
          UIManager.setLookAndFeel(new FlatLightLaf());
          // UIManager.setLookAndFeel(new FlatIntelliJLaf());
          // UIManager.setLookAndFeel(new FlatMacLightLaf());
        }
      } catch (Exception e1) {
        ConsoleLogger.error(e1);
        String sysLookAndFeel = UIManager.getSystemLookAndFeelClassName();
        UIManager.setLookAndFeel(sysLookAndFeel);
        System.err.println("Failed to initialize LaF");
      }
    } catch (Exception e2) {
      ConsoleLogger.error(e2);
    }
  }

  public static Font getKoreanFont() {
    return registerCustomFont("Hahmlet-VariableFont_wght.ttf", 14);
  }

  public static Font registerCustomFont(String fontFileName, int size) {
    try {
      Font font =
          Font.createFont(Font.TRUETYPE_FONT, new File(PATH_FONTS_RESOURCES_DIR, fontFileName));
      GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
      font = font.deriveFont((float) size);
      ge.registerFont(font);
      return font;
    } catch (FontFormatException | IOException e) {
      e.printStackTrace();
      return new JLabel().getFont();
    }
  }

  /** Font size set in the preferences or, on Linux and if so chosen, the one of the system. */
  public static int getFontSize() {
    return useSystemSizes() ? systemFontSize : CONFIG.FONT_SIZE.get();
  }

  /**
   * Icon size set in the preferences or, on Linux and if so chosen, a size that suits the system
   * font: desktops have no common icon size setting.
   */
  public static int getIconSize() {
    if (useSystemSizes()) {
      return Math.round(
          (float) systemFontSize * CONFIG.ICON_SIZE.defaultValue / CONFIG.FONT_SIZE.defaultValue);
    }
    return CONFIG.ICON_SIZE.get();
  }

  private static boolean useSystemSizes() {
    return IS_LINUX && systemFontSize > 0 && !CONFIG.CUSTOM_SIZES.get();
  }

  private static void setDefaultFont(int size) {
    setDefaultFont(null, size);
  }

  private static void setDefaultFont(Font defaultFont, int size) {
    Set<Object> keySet = UIManager.getLookAndFeelDefaults().keySet();
    Object[] keys = keySet.toArray(new Object[keySet.size()]);
    for (Object key : keys) {
      if (key != null && key.toString().toLowerCase().contains("font")) {
        Font font = UIManager.getDefaults().getFont(key);
        if (font != null) {
          if (defaultFont != null) {
            font = defaultFont;
          }
          font = font.deriveFont((float) size);
          UIManager.put(key, font);
        }
      }
    }
  }

  public static Attributes getManifestMainAttributes() {
    ClassLoader classLoader = AppSetup.class.getClassLoader();
    try (InputStream manifestStream = classLoader.getResourceAsStream("META-INF/MANIFEST.MF")) {
      if (manifestStream != null) {
        return new Manifest(manifestStream).getMainAttributes();
      } else {
        ConsoleLogger.error("Manifest file not found");
      }
    } catch (IOException e) {
      ConsoleLogger.error("Error reading manifest file: %s".formatted(e.getMessage()));
    }
    return null;
  }
}
