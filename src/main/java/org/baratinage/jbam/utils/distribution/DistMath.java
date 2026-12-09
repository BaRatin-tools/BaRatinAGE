package org.baratinage.jbam.utils.distribution;

import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;

/**
 * Pure-Java distribution utility which matches BaM distributions name and parameters to {@link
 * ContinuousDistribution} and serves density / CDF / quantile / random grids. It follows the
 * implementation in the BMSL {@code distribution} CLI but avoid spawning it for performance reason.
 *
 * <p>Names and parameterizations follow BMSL: {@code Gaussian}, {@code LogNormal}, {@code Uniform},
 * {@code Exponential} and {@code Triangle}. Distributions without a usable density (fixed values,
 * flat priors) and unknown names are not matched.
 *
 * <p>Grids and result layout reproduce the CLI: a query is described by a range and a number of
 * points, and the {@code n} queried values span {@code [low, high]} inclusively, following the
 * CLI's own {@code getGrid} ({@code low + i * (high - low) / (n - 1)}, or {@code low} alone when
 * {@code n == 1}). Results are returned column-wise element {@code 0} holds the grid (values, or
 * probabilities for quantiles) and element {@code 1} the computed density / CDF / quantile.
 *
 * <p>Empty optionals signal the cases where the CLI would fail: unknown distribution name, wrong
 * number of parameters, or infeasible parameter vector.
 */
public final class DistMath {

  private static final RandomGenerator DEFAULT_RANDOM = new SplittableRandom();

  private DistMath() {}

  /**
   * Matches a distribution name and its parameters.
   *
   * @param distributionName BaM name of the distribution, e.g. {@code "Gaussian"}
   * @param parameters parameters in the order expected by BMSL
   * @return the matched distribution, or empty if the name is unsupported or the parameters are
   *     invalid
   */
  public static Optional<ContinuousDistribution> match(
      String distributionName, double... parameters) {
    if (distributionName == null || parameters == null) {
      return Optional.empty();
    }
    try {
      ContinuousDistribution distribution =
          switch (distributionName) {
            case "Gaussian" -> new GaussianDistribution(parameters[0], parameters[1]);
            case "LogNormal" -> new LogNormalDistribution(parameters[0], parameters[1]);
            case "Uniform" -> new UniformDistribution(parameters[0], parameters[1]);
            case "Exponential" -> new ExponentialDistribution(parameters[0], parameters[1]);
            case "Triangle" ->
                new TriangleDistribution(parameters[0], parameters[1], parameters[2]);
            default -> null; // FIXED, FlatPrior, FlatPrior+: no density to compute
          };
      return Optional.ofNullable(distribution);
    } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException e) {
      // Infeasible parameters or wrong number of parameters, both fatal for the CLI.
      return Optional.empty();
    }
  }

  /**
   * Quantiles at {@code nQuantiles} probabilities evenly spaced over {@code [pLow, pHigh]}.
   *
   * @return {@code [probabilities, quantiles]}, or empty if the distribution cannot be matched
   */
  public static Optional<List<double[]>> getQuantiles(
      String distributionName, double[] parameters, double pLow, double pHigh, int nQuantiles) {
    return evaluate(
        distributionName, parameters, pLow, pHigh, nQuantiles, ContinuousDistribution::quantile);
  }

  /**
   * Densities at {@code nValues} values evenly spaced over {@code [valueLow, valueHigh]}.
   *
   * @return {@code [values, densities]}, or empty if the distribution cannot be matched
   */
  public static Optional<List<double[]>> getDensity(
      String distributionName,
      double[] parameters,
      double valueLow,
      double valueHigh,
      int nValues) {
    return evaluate(
        distributionName, parameters, valueLow, valueHigh, nValues, ContinuousDistribution::pdf);
  }

  /**
   * CDF values at {@code nValues} values evenly spaced over {@code [valueLow, valueHigh]}.
   *
   * @return {@code [values, cdf]}, or empty if the distribution cannot be matched
   */
  public static Optional<List<double[]>> getCDF(
      String distributionName,
      double[] parameters,
      double valueLow,
      double valueHigh,
      int nValues) {
    return evaluate(
        distributionName, parameters, valueLow, valueHigh, nValues, ContinuousDistribution::cdf);
  }

  /**
   * Random draws, using a shared generator.
   *
   * @return the draws, or empty if the distribution cannot be matched
   */
  public static Optional<double[]> getRandom(
      String distributionName, double[] parameters, int nValues) {
    return getRandom(distributionName, parameters, nValues, DEFAULT_RANDOM);
  }

  /**
   * Random draws from the given generator. Note that the drawn sequence does not reproduce the one
   * of the CLI, which uses its own Fortran generator and seeding.
   *
   * @return the draws, or empty if the distribution cannot be matched
   */
  public static Optional<double[]> getRandom(
      String distributionName, double[] parameters, int nValues, RandomGenerator random) {
    if (nValues < 1) {
      return Optional.empty();
    }
    Optional<ContinuousDistribution> distribution = match(distributionName, parameters);
    if (distribution.isEmpty()) {
      return Optional.empty();
    }
    double[] values = new double[nValues];
    for (int k = 0; k < nValues; k++) {
      values[k] = distribution.get().sample(random);
    }
    return Optional.of(values);
  }

  private static Optional<List<double[]>> evaluate(
      String distributionName,
      double[] parameters,
      double low,
      double high,
      int n,
      DistributionFunction function) {
    if (n < 1) {
      return Optional.empty();
    }
    Optional<ContinuousDistribution> distribution = match(distributionName, parameters);
    if (distribution.isEmpty()) {
      return Optional.empty();
    }
    double[] grid = grid(low, high, n);
    double[] values = new double[n];
    for (int k = 0; k < n; k++) {
      values[k] = function.apply(distribution.get(), grid[k]);
    }
    return Optional.of(List.of(grid, values));
  }

  /** Same grid as the CLI: {@code n} points from {@code low} to {@code high}, inclusive. */
  private static double[] grid(double low, double high, int n) {
    double[] grid = new double[n];
    if (n > 1) {
      for (int k = 0; k < n; k++) {
        grid[k] = low + (k * (high - low)) / (n - 1);
      }
    } else if (n == 1) {
      grid[0] = low;
    }
    return grid;
  }

  /** A distribution function evaluated at one point of the grid. */
  @FunctionalInterface
  private interface DistributionFunction {
    double apply(ContinuousDistribution distribution, double x);
  }
}
