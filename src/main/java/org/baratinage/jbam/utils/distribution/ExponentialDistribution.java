package org.baratinage.jbam.utils.distribution;

import java.util.random.RandomGenerator;

/**
 * Exponential distribution with a threshold, {@code Exponential(threshold, scale)}.
 *
 * <p>Same parameterization as the BMSL family of the same name ({@code par(1) = threshold}, {@code
 * par(2) = scale > 0}): the density is {@code exp(-(x - threshold) / scale) / scale} for {@code x >=
 * threshold} and zero below. Density and CDF are zero for {@code x < threshold}.
 */
public final class ExponentialDistribution implements ContinuousDistribution {

  private final double threshold;
  private final double scale;

  public ExponentialDistribution(double threshold, double scale) {
    if (!(scale > 0d)) {
      throw new IllegalArgumentException(
          "Exponential: scale must be positive, got " + scale);
    }
    this.threshold = threshold;
    this.scale = scale;
  }

  @Override
  public double pdf(double x) {
    if (x < threshold) {
      return 0d;
    }
    return Math.exp(-(x - threshold) / scale) / scale;
  }

  @Override
  public double cdf(double x) {
    if (x < threshold) {
      return 0d;
    }
    return -Math.expm1(-(x - threshold) / scale);
  }

  @Override
  public double quantile(double p) {
    return threshold - scale * Math.log1p(-p);
  }

  @Override
  public double sample(RandomGenerator random) {
    return threshold - scale * Math.log1p(-random.nextDouble());
  }
}
