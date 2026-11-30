package org.baratinage.jbam.run;

public class BamRunError extends Exception {

  public enum BamRunErrorType {
    UNFEASIBLE_STARTING_POINT,
    FORBIDDEN_N_ACTIVE_CONTROL_DECREASE,
    UNSUPPORTED_CONTROL_MATRIX,
    CANCELLED,
    UNKNOWN
  }

  public final String originalErrorMessage;
  public final BamRunErrorType type;

  public BamRunError(String consoleMessage) {
    this(consoleMessage, detectType(consoleMessage));
  }

  public BamRunError(BamRunErrorType type, String message) {
    this(message, type);
  }

  private BamRunError(String message, BamRunErrorType type) {
    this.originalErrorMessage = message;
    this.type = type;
  }

  private static BamRunErrorType detectType(String consoleMessage) {
    if (consoleMessage.contains("Adaptive_Metro_OAAT:Fatal:Unfeasible starting point")) {
      return BamRunErrorType.UNFEASIBLE_STARTING_POINT;
    } else if (consoleMessage.contains(
        "Config_Read_Xtra:XtraRead:BaRatinBAC_XtraRead:FATAL: the number of active controls is not"
            + " allowed to decrease")) {
      return BamRunErrorType.FORBIDDEN_N_ACTIVE_CONTROL_DECREASE;
    } else if (consoleMessage.contains(
        "Config_Read_Xtra:XtraRead:BaRatinBAC_XtraRead:FATAL: unsupported control matrix.")) {
      return BamRunErrorType.UNSUPPORTED_CONTROL_MATRIX;
    }
    return BamRunErrorType.UNKNOWN;
  }
}
