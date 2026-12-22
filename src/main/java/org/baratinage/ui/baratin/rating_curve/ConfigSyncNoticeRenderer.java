package org.baratinage.ui.baratin.rating_curve;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.swing.JComponent;
import javax.swing.JLabel;
import org.baratinage.translation.T;
import org.baratinage.ui.bam.sync.ConfigCategory;
import org.baratinage.ui.bam.sync.ConfigDiff;
import org.baratinage.ui.bam.sync.ConfigDiffItem;
import org.baratinage.ui.container.NoticeBoard;
import org.baratinage.ui.container.NoticePanel;
import org.baratinage.ui.container.SimpleFlowPanel;
import org.baratinage.utils.ParameterSymbol;

public class ConfigSyncNoticeRenderer {

  private static final String HTML_OPEN = "<html>";
  private static final String HTML_CLOSE = "</html>";

  private enum Origin {
    HYDRAULIC_CONFIG(),
    CALIBRATION_DATA(),
    STRUCTURAL_ERROR(),
    PREDICTION();
  }

  private ConfigSyncNoticeRenderer() {}

  public static List<NoticeBoard.Notice> render(ConfigDiff report, String modelId) {
    return render(report, modelId, null, null, null);
  }

  public static List<NoticeBoard.Notice> render(
      ConfigDiff report,
      String modelId,
      Supplier<JComponent> hydraulicConfigAction,
      Supplier<JComponent> calibrationDataAction,
      Supplier<JComponent> structuralErrorAction) {
    List<NoticeBoard.Notice> notices = new ArrayList<>();
    switch (report.status()) {
      case NOT_COMPUTED, IN_SYNC -> {}
      case INVALID -> {
        notices.add(
            new NoticeBoard.Notice(
                new JLabel(T.text("cannot_run_invalid_configuration")), NoticePanel.TYPE.ERROR));
      }
      case UNKNOWN -> {
        notices.add(
            new NoticeBoard.Notice(
                new JLabel(T.text("sync_status_unknown")), NoticePanel.TYPE.WARNING));
      }
      case OUT_OF_SYNC -> {
        renderReasons(
            report.reasons(),
            modelId,
            hydraulicConfigAction,
            calibrationDataAction,
            structuralErrorAction,
            notices);
      }
    }
    return notices;
  }

  private static void renderReasons(
      List<ConfigDiffItem> reasons,
      String modelId,
      Supplier<JComponent> hydraulicConfigAction,
      Supplier<JComponent> calibrationDataAction,
      Supplier<JComponent> structuralErrorAction,
      List<NoticeBoard.Notice> notices) {
    Map<Origin, Supplier<JComponent>> actions = new EnumMap<>(Origin.class);
    if (hydraulicConfigAction != null) {
      actions.put(Origin.HYDRAULIC_CONFIG, hydraulicConfigAction);
    }
    if (calibrationDataAction != null) {
      actions.put(Origin.CALIBRATION_DATA, calibrationDataAction);
    }
    if (structuralErrorAction != null) {
      actions.put(Origin.STRUCTURAL_ERROR, structuralErrorAction);
    }

    Map<Origin, List<ConfigDiffItem>> reasonsByOrigin = new EnumMap<>(Origin.class);
    for (ConfigDiffItem reason : reasons) {
      Origin origin = originOf(reason.category());
      reasonsByOrigin.computeIfAbsent(origin, key -> new ArrayList<>()).add(reason);
    }

    for (Map.Entry<Origin, List<ConfigDiffItem>> entry : reasonsByOrigin.entrySet()) {
      Origin origin = entry.getKey();
      List<ConfigDiffItem> originReasons = entry.getValue();
      boolean affectsCalibration =
          originReasons.stream().anyMatch(ConfigDiffItem::affectsCalibration);
      NoticePanel.TYPE type =
          affectsCalibration ? NoticePanel.TYPE.ERROR : NoticePanel.TYPE.WARNING;

      SimpleFlowPanel content = new SimpleFlowPanel(true);
      content.setOpaque(false);
      // content.setGap(5);
      for (ConfigDiffItem reason : originReasons) {
        content.addChild(renderReason(reason, modelId), false);
      }
      Supplier<JComponent> actionSupplier = actions.get(origin);
      if (actionSupplier != null) {
        JComponent action = actionSupplier.get();
        if (action != null) {
          action.setOpaque(false);
          content.addChild(action, false);
        }
      }

      notices.add(new NoticeBoard.Notice(content, type));
    }
  }

  private static Origin originOf(ConfigCategory category) {
    return switch (category) {
      case MODEL, PARAMETER, PARAMETER_GUESS, PARAMETER_DISTRIBUTION -> Origin.HYDRAULIC_CONFIG;
      case CALIBRATION_DATA -> Origin.CALIBRATION_DATA;
      case STRUCTURAL_ERROR -> Origin.STRUCTURAL_ERROR;
      case PREDICTION_INPUT, PREDICTION_SETTINGS -> Origin.PREDICTION;
    };
  }

  private static JComponent renderReason(ConfigDiffItem reason, String modelId) {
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
      return symbol.toInlineHtml();
    }
    return subject;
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
}
