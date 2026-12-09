package org.baratinage.jbam.utils.distribution;

import java.util.random.RandomGenerator;

/**
 * Log-normal distribution {@code LogNormal(mean_log, standard_deviation_log)}.
 *
 * <p>Same parameterization as the BMSL family of the same name: the parameters are the mean and the
 * standard deviation of the underlying normal, i.e. {@code log(x) ~ N(par(1), par(2)^2)} with
 * {@code par(2) > 0}. The support is {@code (0, +inf)}, so density and CDF are zero for {@code x <=
 * 0}.
 */
public final class LogNormalDistribution implements ContinuousDistribution {

  private final double logMean;
  private final double logStd;

  public LogNormalDistribution(double logMean, double logStd) {
    if (!(logStd > 0d)) {
      throw new IllegalArgumentException(
          "LogNormal: log standard deviation must be positive, got " + logStd);
    }
    this.logMean = logMean;
    this.logStd = logStd;
  }

  @Override
  public double pdf(double x) {
    if (x <= 0d) {
      return 0d;
    }
    double z = (Math.log(x) - logMean) / logStd;
    return SpecialFunctions.normalPdf(z) / (x * logStd);
  }

  @Override
  public double cdf(double x) {
    if (x <= 0d) {
      return 0d;
    }
    return SpecialFunctions.normalCdf((Math.log(x) - logMean) / logStd);
  }

  @Override
  public double quantile(double p) {
    return Math.exp(logMean + logStd * SpecialFunctions.normalQuantile(p));
  }

  @Override
  public double sample(RandomGenerator random) {
    return Math.exp(logMean + logStd * SpecialFunctions.normalSample(random));
  }
}
