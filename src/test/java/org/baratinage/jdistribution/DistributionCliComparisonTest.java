package org.baratinage.jdistribution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Compares {@link DistMath} with the BMSL {@code distribution} CLI when its executable is
 * available.
 *
 * <p>Density, CDF and quantile outputs are deterministic and compared pointwise with a tight
 * tolerance. Random draws use different generators and seeds, so they are compared through a
 * two-sample Kolmogorov-Smirnov statistic instead.
 */
class DistributionCliComparisonTest {

  private static final int GRID_SIZE = 101;
  private static final int RANDOM_SAMPLE_SIZE = 5000;
  private static final double QUANTILE_LOW = 0.001;
  private static final double QUANTILE_HIGH = 0.999;
  private static final double ABSOLUTE_TOLERANCE = 1e-14;
  private static final double RELATIVE_TOLERANCE = 1e-12;
  // The CLI's normal CDF approximation is only accurate to about 1e-7.
  private static final double CDF_ABSOLUTE_TOLERANCE = 1e-6;
  private static final long JAVA_RANDOM_SEED = 12345L;

  private static Path distributionExecutable;

  @BeforeAll
  static void requireDistributionExecutable() {
    String exeName =
        System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")
            ? "distribution.exe"
            : "distribution";
    distributionExecutable = Path.of(System.getProperty("user.dir"), "exe", exeName);
    Assumptions.assumeTrue(
        Files.isRegularFile(distributionExecutable),
        "Skipping CLI comparison: executable not found at " + distributionExecutable);
  }

  static Stream<Arguments> distributions() {
    return Stream.of(
        Arguments.of("Gaussian", new double[] {0, 1}, -3.0, 3.0),
        Arguments.of("LogNormal", new double[] {0, 0.5}, 0.1, 5.0),
        Arguments.of("Uniform", new double[] {-1, 2}, -2.0, 3.0),
        Arguments.of("Exponential", new double[] {1, 2}, 0.0, 10.0),
        Arguments.of("Triangle", new double[] {1, 0, 4}, -1.0, 5.0));
  }

  @ParameterizedTest(name = "{0} density")
  @MethodSource("distributions")
  void densityMatchesCli(String name, double[] parameters, double valueLow, double valueHigh)
      throws Exception {
    Optional<List<double[]>> javaResult =
        DistMath.getDensity(name, parameters, valueLow, valueHigh, GRID_SIZE);
    double[][] cliResult = runCli(name, parameters, "d", valueLow, valueHigh, GRID_SIZE, null);

    assertMatches(name + " density", javaResult, cliResult, ABSOLUTE_TOLERANCE);
  }

  @ParameterizedTest(name = "{0} CDF")
  @MethodSource("distributions")
  void cdfMatchesCli(String name, double[] parameters, double valueLow, double valueHigh)
      throws Exception {
    Optional<List<double[]>> javaResult =
        DistMath.getCDF(name, parameters, valueLow, valueHigh, GRID_SIZE);
    double[][] cliResult = runCli(name, parameters, "p", valueLow, valueHigh, GRID_SIZE, null);

    assertMatches(name + " CDF", javaResult, cliResult, CDF_ABSOLUTE_TOLERANCE);
  }

  @ParameterizedTest(name = "{0} quantiles")
  @MethodSource("distributions")
  void quantilesMatchCli(String name, double[] parameters) throws Exception {
    Optional<List<double[]>> javaResult =
        DistMath.getQuantiles(name, parameters, QUANTILE_LOW, QUANTILE_HIGH, GRID_SIZE);
    double[][] cliResult =
        runCli(name, parameters, "q", QUANTILE_LOW, QUANTILE_HIGH, GRID_SIZE, null);

    assertMatches(name + " quantiles", javaResult, cliResult, ABSOLUTE_TOLERANCE);
  }

  @ParameterizedTest(name = "{0} random draws")
  @MethodSource("distributions")
  void randomDrawsMatchCliStatistically(
      String name, double[] parameters, double valueLow, double valueHigh) throws Exception {
    Optional<double[]> javaDraws =
        DistMath.getRandom(
            name, parameters, RANDOM_SAMPLE_SIZE, new SplittableRandom(JAVA_RANDOM_SEED));
    assertTrue(javaDraws.isPresent(), name + " random draws should be available");
    double[][] cliResult = runCli(name, parameters, "r", null, null, null, RANDOM_SAMPLE_SIZE);
    assertEquals(1, cliResult.length, "CLI random output should have one column");
    double[] cliDraws = cliResult[0];

    double[] javaSample = javaDraws.get();
    double ks = ksStatistic(javaSample, cliDraws);
    double criticalValue = 2.0 * Math.sqrt(2.0 / RANDOM_SAMPLE_SIZE);
    String message =
        ("%s random draws differ: KS=%.6f (threshold %.6f), "
                + "Java mean=%.6f std=%.6f, CLI mean=%.6f std=%.6f")
            .formatted(
                name,
                ks,
                criticalValue,
                mean(javaSample),
                std(javaSample),
                mean(cliDraws),
                std(cliDraws));
    assertTrue(ks <= criticalValue, message);
  }

  private static void assertMatches(
      String label,
      Optional<List<double[]>> javaResult,
      double[][] cliResult,
      double valueAbsoluteTolerance) {
    assertTrue(javaResult.isPresent(), label + ": Java result should be available");
    List<double[]> columns = javaResult.get();
    assertEquals(2, cliResult.length, label + ": CLI output should have two columns");
    assertEquals(2, columns.size(), label + ": Java result should have two columns");

    assertClose(label + " grid", columns.get(0), cliResult[0], ABSOLUTE_TOLERANCE);
    assertClose(label + " values", columns.get(1), cliResult[1], valueAbsoluteTolerance);
  }

  private static void assertClose(
      String label, double[] expected, double[] actual, double absoluteTolerance) {
    assertEquals(expected.length, actual.length, label + ": column lengths differ");

    double maxAbsoluteDifference = 0;
    double maxRelativeDifference = 0;
    int maxIndex = 0;
    for (int k = 0; k < expected.length; k++) {
      double absoluteDifference = Math.abs(expected[k] - actual[k]);
      if (absoluteDifference > maxAbsoluteDifference) {
        maxAbsoluteDifference = absoluteDifference;
        maxIndex = k;
      }
      double scale = Math.max(Math.abs(expected[k]), Math.abs(actual[k]));
      if (scale > 0) {
        maxRelativeDifference = Math.max(maxRelativeDifference, absoluteDifference / scale);
      }
    }

    double scale = Math.max(Math.abs(expected[maxIndex]), Math.abs(actual[maxIndex]));
    double allowed = absoluteTolerance + RELATIVE_TOLERANCE * scale;
    String message =
        ("%s differs from CLI: max abs diff=%.3e, max rel diff=%.3e at index %d "
                + "(Java=%.17g, CLI=%.17g)")
            .formatted(
                label,
                maxAbsoluteDifference,
                maxRelativeDifference,
                maxIndex,
                expected[maxIndex],
                actual[maxIndex]);
    assertTrue(maxAbsoluteDifference <= allowed, message);
  }

  private static double[][] runCli(
      String name,
      double[] parameters,
      String action,
      Double low,
      Double high,
      Integer n,
      Integer nSim)
      throws IOException, InterruptedException {
    List<String> command = new ArrayList<>();
    command.add(distributionExecutable.toAbsolutePath().toString());
    command.add("-name");
    command.add(name);
    command.add("-par");
    command.add(joinDoubles(parameters));
    command.add("-act");
    command.add(action);
    if (nSim != null) {
      command.add("-n");
      command.add(Integer.toString(nSim));
    } else {
      command.add("-x");
      command.add(Double.toString(low) + "," + Double.toString(high) + "," + n);
    }
    command.add("-con");

    Path outputFile = Files.createTempFile("distribution-cli-", ".txt");
    Process process = null;
    try {
      process =
          new ProcessBuilder(command)
              .redirectErrorStream(true)
              .redirectOutput(outputFile.toFile())
              .start();
      if (!process.waitFor(30, TimeUnit.SECONDS)) {
        process.destroyForcibly();
        fail("CLI timed out: " + String.join(" ", command));
      }
      String output = Files.readString(outputFile, StandardCharsets.UTF_8);
      if (process.exitValue() != 0) {
        fail("CLI failed with exit code " + process.exitValue() + ":\n" + output);
      }
      return parseColumns(output);
    } finally {
      if (process != null && process.isAlive()) {
        process.destroyForcibly();
      }
      Files.deleteIfExists(outputFile);
    }
  }

  private static double[][] parseColumns(String output) {
    List<String> lines = output.lines().filter(line -> !line.isBlank()).toList();
    if (lines.isEmpty()) {
      fail("CLI produced no output");
    }
    String[][] tokens = new String[lines.size()][];
    int columnCount = -1;
    for (int k = 0; k < lines.size(); k++) {
      tokens[k] = lines.get(k).trim().split("\\s+");
      if (columnCount == -1) {
        columnCount = tokens[k].length;
      } else if (tokens[k].length != columnCount) {
        fail("Inconsistent CLI output:\n" + output);
      }
    }
    double[][] columns = new double[columnCount][lines.size()];
    for (int k = 0; k < lines.size(); k++) {
      for (int c = 0; c < columnCount; c++) {
        try {
          columns[c][k] = Double.parseDouble(tokens[k][c]);
        } catch (NumberFormatException e) {
          fail("Could not parse CLI output:\n" + output);
        }
      }
    }
    return columns;
  }

  private static String joinDoubles(double[] values) {
    String[] parts = new String[values.length];
    for (int k = 0; k < values.length; k++) {
      parts[k] = Double.toString(values[k]);
    }
    return String.join(",", parts);
  }

  private static double ksStatistic(double[] first, double[] second) {
    double[] a = Arrays.copyOf(first, first.length);
    double[] b = Arrays.copyOf(second, second.length);
    Arrays.sort(a);
    Arrays.sort(b);

    int i = 0;
    int j = 0;
    double maxDistance = 0;
    while (i < a.length || j < b.length) {
      double next;
      if (j >= b.length || (i < a.length && a[i] <= b[j])) {
        next = a[i];
      } else {
        next = b[j];
      }
      while (i < a.length && a[i] <= next) {
        i++;
      }
      while (j < b.length && b[j] <= next) {
        j++;
      }
      double distance = Math.abs((double) i / a.length - (double) j / b.length);
      maxDistance = Math.max(maxDistance, distance);
    }
    return maxDistance;
  }

  private static double mean(double[] values) {
    double sum = 0;
    for (double value : values) {
      sum += value;
    }
    return sum / values.length;
  }

  private static double std(double[] values) {
    double mean = mean(values);
    double sum = 0;
    for (double value : values) {
      double delta = value - mean;
      sum += delta * delta;
    }
    return Math.sqrt(sum / values.length);
  }
}
