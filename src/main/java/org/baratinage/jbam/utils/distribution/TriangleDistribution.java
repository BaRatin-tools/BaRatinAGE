package org.baratinage.jbam.utils.distribution;

import java.util.random.RandomGenerator;

/**
 * Triangular distribution {@code Triangle(peak, lower_bound, higher_bound)}.
 *
 * <p>Same parameterization as the BMSL family of the same name ({@code par(1) = peak}, {@code
 * par(2) = lower_bound}, {@code par(3) = higher_bound}), with the strict feasibility conditions
 * {@code lower < peak < upper}. Density and CDF are zero below the lower bound, and the CDF is one
 * above the upper bound; the formulas are those of BMSL, including its second branch for {@code x >=
 * peak}, which stays stable close to the upper bound.
 */
public final class TriangleDistribution implements ContinuousDistribution {

  private final double peak;
  private final double lower;
  private final double upper;

  public TriangleDistribution(double peak, double lower, double upper) {
    if (!(upper > lower) || !(peak > lower) || !(peak < upper)) {
      throw new IllegalArgumentException(
          "Triangle: parameters must satisfy lower_bound < peak < higher_bound, got peak="
              + peak
              + ", lower_bound="
              + lower
              + ", higher_bound="
              + upper);
    }
    this.peak = peak;
    this.lower = lower;
    this.upper = upper;
  }

  @Override
  public double pdf(double x) {
    if (x <= lower || x >= upper) {
      return 0d;
    }
    double span = upper - lower;
    if (x <= peak) {
      return 2d * (x - lower) / (span * (peak - lower));
    }
    return 2d * (upper - x) / (span * (upper - peak));
  }

  @Override
  public double cdf(double x) {
    if (x < lower) {
      return 0d;
    }
    if (x > upper) {
      return 1d;
    }
    double span = upper - lower;
    if (x <= peak) {
      double d = x - lower;
      return (d * d) / (span * (peak - lower));
    }
    return (peak - lower) / span + ((x - peak) * (2d * upper - x - peak)) / (span * (upper - peak));
  }

  @Override
  public double quantile(double p) {
    double span = upper - lower;
    double peakProbability = (peak - lower) / span;
    if (p <= peakProbability) {
      return lower + Math.sqrt(p * span * (peak - lower));
    }
    return upper - Math.sqrt((1d - p) * span * (upper - peak));
  }

  @Override
  public double sample(RandomGenerator random) {
    return quantile(random.nextDouble());
  }
}
