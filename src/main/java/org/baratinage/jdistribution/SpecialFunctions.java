package org.baratinage.jdistribution;

import java.util.random.RandomGenerator;

/**
 * Error function, standard normal helpers and normal sampling.
 *
 * <p>Depends on {@link Math} only. The error function is evaluated as the regularized incomplete
 * gamma function {@code P(1/2, x^2)} / {@code Q(1/2, x^2)} — series below {@code x^2 = 1.5},
 * continued fraction above — which keeps full double precision over the whole range, including the
 * tails. Normal quantiles start from Acklam's rational approximation and are then refined by Halley
 * iterations on the CDF computed here, so they are accurate to a few ulps.
 */
public final class SpecialFunctions {

  /** sqrt(2). */
  public static final double SQRT_TWO = Math.sqrt(2d);

  /** sqrt(2 * pi). */
  public static final double SQRT_TWO_PI = Math.sqrt(2d * Math.PI);

  private static final double INV_SQRT_TWO_PI = 1d / SQRT_TWO_PI;

  /** log(Gamma(1/2)) = log(sqrt(pi)). */
  private static final double LOG_GAMMA_HALF = 0.5723649429247000870717135;

  /**
   * Series expansion of the incomplete gamma converges for {@code x < a + 1}, here {@code a = 1/2}.
   */
  private static final double SERIES_MAX_ARG = 1.5;

  private static final double EPS = 1e-16;
  private static final double TINY = 1e-300;
  private static final int MAX_ITERATIONS = 300;

  /** Beyond that magnitude {@code exp(-z^2/2)} underflows, so the Halley refinement is skipped. */
  private static final double QUANTILE_REFINEMENT_LIMIT = 37d;

  // Acklam's inverse normal CDF approximation coefficients.
  private static final double[] A = {
    -3.969683028665376e+01,
    2.209460984245205e+02,
    -2.759285104469687e+02,
    1.383577518672690e+02,
    -3.066479806614716e+01,
    2.506628277459239e+00
  };

  private static final double[] B = {
    -5.447609879822406e+01,
    1.615858368580409e+02,
    -1.556989798598866e+02,
    6.680131188771972e+01,
    -1.328068155288572e+01
  };

  private static final double[] C = {
    -7.784894002430293e-03,
    -3.223964580411365e-01,
    -2.400758277161838e+00,
    -2.549732539343734e+00,
    4.374664141464968e+00,
    2.938163982698783e+00
  };

  private static final double[] D = {
    7.784695709041462e-03, 3.224671290700398e-01, 2.445134137142996e+00, 3.754408661907416e+00
  };

  private static final double ACKLAM_LOW_P = 0.02425;

  private SpecialFunctions() {}

  /** Error function, {@code erf(x) = 2/sqrt(pi) * integral from 0 to x of exp(-t^2) dt}. */
  public static double erf(double x) {
    if (Double.isNaN(x)) {
      return Double.NaN;
    }
    if (x == 0d) {
      return 0d;
    }
    double value = erfNonNegative(Math.abs(x));
    return x > 0d ? value : -value;
  }

  /** Complementary error function, evaluated without the cancellation of {@code 1 - erf(x)}. */
  public static double erfc(double x) {
    if (Double.isNaN(x)) {
      return Double.NaN;
    }
    if (x < 0d) {
      return 2d - erfc(-x);
    }
    double t = x * x;
    if (t < SERIES_MAX_ARG) {
      return 1d - lowerIncompleteGammaSeries(t);
    }
    if (Double.isInfinite(t)) {
      return 0d;
    }
    return upperIncompleteGammaFraction(t);
  }

  /** Standard normal density. */
  public static double normalPdf(double z) {
    return INV_SQRT_TWO_PI * Math.exp(-0.5 * z * z);
  }

  /** Standard normal CDF, {@code Phi(z)}. */
  public static double normalCdf(double z) {
    return 0.5 * erfc(-z / SQRT_TWO);
  }

  /** Inverse of the standard normal CDF. */
  public static double normalQuantile(double p) {
    if (Double.isNaN(p)) {
      return Double.NaN;
    }
    if (p <= 0d) {
      return Double.NEGATIVE_INFINITY;
    }
    if (p >= 1d) {
      return Double.POSITIVE_INFINITY;
    }
    double z = acklamQuantile(p);
    if (Math.abs(z) > QUANTILE_REFINEMENT_LIMIT) {
      return z;
    }
    // Halley refinement on Phi(z) = p; Acklam's estimate alone is only accurate to ~1e-9.
    for (int k = 0; k < 3; k++) {
      double correction = (normalCdf(z) - p) / normalPdf(z);
      double step = correction / (1d + 0.5 * z * correction);
      z -= step;
      if (Math.abs(step) < 1e-15 * Math.max(1d, Math.abs(z))) {
        break;
      }
    }
    return z;
  }

  /** One standard normal draw (Box-Muller). */
  public static double normalSample(RandomGenerator random) {
    double u1 = random.nextDouble();
    double u2 = random.nextDouble();
    // nextDouble may return exactly 0, hence 1 - u1 (on (0, 1]) to keep the logarithm finite.
    return Math.sqrt(-2d * Math.log(1d - u1)) * Math.cos(2d * Math.PI * u2);
  }

  private static double erfNonNegative(double v) {
    double t = v * v;
    if (t < SERIES_MAX_ARG) {
      return lowerIncompleteGammaSeries(t);
    }
    if (Double.isInfinite(t)) {
      return 1d;
    }
    return 1d - upperIncompleteGammaFraction(t);
  }

  /**
   * Regularized lower incomplete gamma {@code P(1/2, x)} by its series expansion, valid for {@code
   * x < 1.5}.
   */
  private static double lowerIncompleteGammaSeries(double x) {
    double ap = 0.5;
    double sum = 1d / ap;
    double term = sum;
    for (int k = 0; k < MAX_ITERATIONS; k++) {
      ap += 1d;
      term *= x / ap;
      sum += term;
      if (Math.abs(term) < Math.abs(sum) * EPS) {
        break;
      }
    }
    return sum * Math.exp(-x + 0.5 * Math.log(x) - LOG_GAMMA_HALF);
  }

  /**
   * Regularized upper incomplete gamma {@code Q(1/2, x)} by its continued fraction (modified
   * Lentz), valid for {@code x > 1.5}.
   */
  private static double upperIncompleteGammaFraction(double x) {
    double b = x + 0.5; // x + 1 - a
    double c = 1d / TINY;
    double d = 1d / b;
    double h = d;
    for (int k = 1; k <= MAX_ITERATIONS; k++) {
      double an = -k * (k - 0.5);
      b += 2d;
      d = an * d + b;
      if (Math.abs(d) < TINY) {
        d = TINY;
      }
      c = b + an / c;
      if (Math.abs(c) < TINY) {
        c = TINY;
      }
      d = 1d / d;
      double delta = d * c;
      h *= delta;
      if (Math.abs(delta - 1d) < EPS) {
        break;
      }
    }
    return Math.exp(-x + 0.5 * Math.log(x) - LOG_GAMMA_HALF) * h;
  }

  private static double acklamQuantile(double p) {
    if (p < ACKLAM_LOW_P) {
      double q = Math.sqrt(-2d * Math.log(p));
      return (((((C[0] * q + C[1]) * q + C[2]) * q + C[3]) * q + C[4]) * q + C[5])
          / ((((D[0] * q + D[1]) * q + D[2]) * q + D[3]) * q + 1d);
    }
    if (p <= 1d - ACKLAM_LOW_P) {
      double q = p - 0.5;
      double r = q * q;
      return (((((A[0] * r + A[1]) * r + A[2]) * r + A[3]) * r + A[4]) * r + A[5])
          * q
          / (((((B[0] * r + B[1]) * r + B[2]) * r + B[3]) * r + B[4]) * r + 1d);
    }
    double q = Math.sqrt(-2d * Math.log(1d - p));
    return -(((((C[0] * q + C[1]) * q + C[2]) * q + C[3]) * q + C[4]) * q + C[5])
        / ((((D[0] * q + D[1]) * q + D[2]) * q + D[3]) * q + 1d);
  }
}
