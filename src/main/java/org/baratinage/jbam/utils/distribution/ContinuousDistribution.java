package org.baratinage.jbam.utils.distribution;

import java.util.random.RandomGenerator;

/**
 * Continuous distribution with closed-form density, CDF and quantile functions.
 *
 * <p>This is the pure-Java counterpart of the families computed by the BMSL {@code distribution}
 * executable (see {@code org.baratinage.jbam.utils.DistributionMatch}). Implementations reproduce
 * its parameterization and edge behaviour: density is zero outside the support, CDF is clamped to
 * [0, 1], and quantiles at probabilities 0 and 1 are {@code -inf} and {@code +inf}.
 */
public interface ContinuousDistribution {

  /** Density at {@code x}, zero outside the support. */
  double pdf(double x);

  /** Cumulative distribution function at {@code x}, in [0, 1]. */
  double cdf(double x);

  /** Quantile (inverse CDF) at probability {@code p}. */
  double quantile(double p);

  /** One pseudorandom draw from the distribution. */
  double sample(RandomGenerator random);
}
