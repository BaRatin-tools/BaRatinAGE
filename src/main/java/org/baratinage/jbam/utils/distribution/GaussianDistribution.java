package org.baratinage.jbam.utils.distribution;

import java.util.random.RandomGenerator;

/**
 * Gaussian distribution {@code Gaussian(mean, standard_deviation)}, i.e. {@code N(mean, std^2)}.
 *
 * <p>Same parameterization as the BMSL family of the same name: {@code par(1) = mean}, {@code
 * par(2) = standard_deviation > 0}.
 */
public final class GaussianDistribution implements ContinuousDistribution {

  private final double mean;
  private final double std;

  public GaussianDistribution(double mean, double std) {
    if (!(std > 0d)) {
      throw new IllegalArgumentException(
          "Gaussian: standard deviation must be positive, got " + std);
    }
    this.mean = mean;
    this.std = std;
  }

  @Override
  public double pdf(double x) {
    return SpecialFunctions.normalPdf((x - mean) / std) / std;
  }

  @Override
  public double cdf(double x) {
    return SpecialFunctions.normalCdf((x - mean) / std);
  }

  @Override
  public double quantile(double p) {
    return mean + std * SpecialFunctions.normalQuantile(p);
  }

  @Override
  public double sample(RandomGenerator random) {
    return mean + std * SpecialFunctions.normalSample(random);
  }
}
