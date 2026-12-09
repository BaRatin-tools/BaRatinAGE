package org.baratinage.jbam.utils.distribution;

import java.util.random.RandomGenerator;

/**
 * Uniform distribution {@code Uniform(lower_bound, higher_bound)}.
 *
 * <p>Same parameterization and boundary behaviour as the BMSL family of the same name: the density
 * is constant on the closed interval {@code [lower, upper]} and zero outside it, with {@code upper >
 * lower}.
 */
public final class UniformDistribution implements ContinuousDistribution {

  private final double lower;
  private final double upper;

  public UniformDistribution(double lower, double upper) {
    if (!(upper > lower)) {
      throw new IllegalArgumentException(
          "Uniform: the upper bound must be greater than the lower bound, got "
              + lower
              + " and "
              + upper);
    }
    this.lower = lower;
    this.upper = upper;
  }

  @Override
  public double pdf(double x) {
    if (x < lower || x > upper) {
      return 0d;
    }
    return 1d / (upper - lower);
  }

  @Override
  public double cdf(double x) {
    if (x < lower) {
      return 0d;
    }
    if (x > upper) {
      return 1d;
    }
    return (x - lower) / (upper - lower);
  }

  @Override
  public double quantile(double p) {
    return lower + p * (upper - lower);
  }

  @Override
  public double sample(RandomGenerator random) {
    return lower + random.nextDouble() * (upper - lower);
  }
}
