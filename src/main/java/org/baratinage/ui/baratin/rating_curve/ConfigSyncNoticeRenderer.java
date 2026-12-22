package org.baratinage.ui.baratin.rating_curve;

import javax.swing.JComponent;
import javax.swing.JLabel;
import org.baratinage.translation.T;
import org.baratinage.ui.bam.sync.ConfigCategory;
import org.baratinage.ui.bam.sync.ConfigDiffItem;
import org.baratinage.utils.ParameterSymbol;

public class ConfigSyncNoticeRenderer {

  private static final String HTML_OPEN = "<html>";
  private static final String HTML_CLOSE = "</html>";

  private ConfigSyncNoticeRenderer() {}

  public static JComponent render(ConfigDiffItem reason, String modelId) {
    String i18nKey = i18nKey(reason);
    if (i18nKey == null) {
      return new JLabel(reason.key());
    }
    String arg = displayArg(reason, modelId);
    return new JLabel(HTML_OPEN + T.text(i18nKey, arg) + HTML_CLOSE);
  }

  private static String displayArg(ConfigDiffItem reason, String modelId) {
    String subject = reason.subject();
    if (subject == null) {
      return "";
    }
    if (reason.category().isParameter()) {
      ParameterSymbol symbol = RatingCurveParameters.getParameterSymbol(subject, modelId);
      if (symbol == null) {
        symbol = ParameterSymbol.guess(subject);
      }
      return inlineHtml(symbol.toHtml());
    }
    return escapeHtml(subject);
  }

  private static String i18nKey(ConfigDiffItem reason) {
    ConfigCategory category = reason.category();
    if (category == null) {
      return null;
    }
    if (category == ConfigCategory.PREDICTION_INPUT
        && RatingCurveStageGrid.PREDICTION_INPUT_NAME.equals(reason.subject())) {
      return "oos_stage_grid";
    }
    return switch (category) {
      case MODEL -> "sync_reason_baratin_model_changed";
      case PARAMETER_GUESS -> "sync_reason_parameter_initial_guess";
      case PARAMETER_DISTRIBUTION -> "sync_reason_parameter_distribution";
      case PARAMETER -> "sync_reason_parameter_changed";
      case STRUCTURAL_ERROR -> "sync_reason_structural_error_model";
      case CALIBRATION_DATA -> "sync_reason_calibration_data_changed";
      case PREDICTION_INPUT -> "sync_reason_prediction_input";
      case PREDICTION_SETTINGS -> "sync_reason_prediction_settings";
    };
  }

  private static String inlineHtml(String html) {
    if (html.startsWith(HTML_OPEN) && html.endsWith(HTML_CLOSE)) {
      return html.substring(HTML_OPEN.length(), html.length() - HTML_CLOSE.length());
    }
    return html;
  }

  private static String escapeHtml(String text) {
    return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }
}
