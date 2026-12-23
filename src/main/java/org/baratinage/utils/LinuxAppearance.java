package org.baratinage.utils;

import java.awt.Color;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Appearance settings of the Linux desktop (GNOME, KDE...), as shared by the desktop portal
 * (org.freedesktop.portal.Settings).
 *
 * @param darkMode whether the desktop uses a dark theme, null if unknown
 * @param accentColor accent color of the desktop, null if unknown
 */
public record LinuxAppearance(Boolean darkMode, Color accentColor) {

  private static final LinuxAppearance UNKNOWN = new LinuxAppearance(null, null);

  private static final int TIMEOUT_SECONDS = 2;

  private static final String[] COMMAND = {
    "gdbus",
    "call",
    "--session",
    "--timeout=" + TIMEOUT_SECONDS,
    "--dest=org.freedesktop.portal.Desktop",
    "--object-path=/org/freedesktop/portal/desktop",
    "--method=org.freedesktop.portal.Settings.ReadAll",
    "['org.freedesktop.appearance']"
  };

  // example: 'color-scheme': <uint32 1>
  private static final Pattern COLOR_SCHEME = Pattern.compile("'color-scheme': <uint32 (\\d+)>");
  // example: 'accent-color': <(0.21, 0.52, 0.89)>
  private static final Pattern ACCENT_COLOR =
      Pattern.compile("'accent-color': <\\(([^,()]+), ([^,()]+), ([^,()]+)\\)>");

  /** Never fails: settings that can't be read are null. */
  public static LinuxAppearance read() {
    try {
      Process process =
          new ProcessBuilder(COMMAND).redirectError(ProcessBuilder.Redirect.DISCARD).start();
      if (!process.waitFor(TIMEOUT_SECONDS + 1, TimeUnit.SECONDS)) {
        process.destroyForcibly();
        return UNKNOWN;
      }
      return parse(new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
    } catch (IOException e) {
      ConsoleLogger.warn(e); // typically, gdbus is not installed
      return UNKNOWN;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return UNKNOWN;
    }
  }

  static LinuxAppearance parse(String portalSettings) {
    // 0: no preference, 1: dark, 2: light
    Matcher colorScheme = COLOR_SCHEME.matcher(portalSettings);
    Boolean darkMode = colorScheme.find() ? colorScheme.group(1).equals("1") : null;

    Matcher accent = ACCENT_COLOR.matcher(portalSettings);
    Color accentColor =
        accent.find() ? parseColor(accent.group(1), accent.group(2), accent.group(3)) : null;

    return new LinuxAppearance(darkMode, accentColor);
  }

  private static Color parseColor(String red, String green, String blue) {
    try {
      return new Color(Float.parseFloat(red), Float.parseFloat(green), Float.parseFloat(blue));
    } catch (IllegalArgumentException e) {
      return null; // values out of the [0, 1] range mean that no accent color is set
    }
  }
}
