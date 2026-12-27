package io.github.aglibs.validcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class OpenApiValidationsTest {

  private static final long TWO_POW_53 = 1L << 53;

  private static ValidationError error(String field, String message) {
    return new ValidationError(field, message);
  }

  @Test
  void namedAssertionsReportTheField() {
    var validator =
        ValidCheck.check()
            .assertTrue(true, "a", "unused")
            .assertFalse(false, "b", "unused")
            .assertTrue(false, "quantity", "must be a multiple of 5")
            .assertFalse(true, "end", "must not be before start")
            .assertTrue(false, null, "must be even");

    assertThat(validator.getErrors())
        .containsExactly(
            error("quantity", "must be a multiple of 5"),
            error("end", "must not be before start"),
            error(null, "parameter must be even"));

    var failFast = ValidCheck.require();
    assertThatThrownBy(() -> failFast.assertTrue(false, "age", "must be even"))
        .isInstanceOf(ValidationException.class)
        .hasMessage("'age' must be even");
  }

  @Test
  void noNullsReportsEveryNullItem() {
    var labels = new HashMap<String, String>();
    labels.put("env", null);
    labels.put("team", "core");

    var validator =
        ValidCheck.check()
            .noNulls(Arrays.asList("a", null, "b", null), "tags")
            .noNulls(labels, "labels")
            .noNulls(Collections.singletonMap(null, "x"), "keys")
            .noNulls((List<?>) null, "list")
            .noNulls((Map<?, ?>) null, "map")
            .noNulls(Collections.singletonList(null), null);

    assertThat(validator.getErrors())
        .containsExactly(
            error("tags[1]", "must not be null"),
            error("tags[3]", "must not be null"),
            error("labels", "must not contain null values"),
            error("keys", "must not contain null keys"),
            error("list", "must not be null"),
            error("map", "must not be null"),
            error("[0]", "must not be null"));
  }

  @Test
  void noNullsAcceptsImmutableAndEmptyCollections() {
    // List.of(...).contains(null) throws, so noNulls must not rely on it
    var validator =
        ValidCheck.check()
            .noNulls(List.of("a"), "list")
            .noNulls(Set.of("a"), "set")
            .noNulls(Map.of("a", 1), "map")
            .noNulls(List.of(), "empty")
            .nullOrNoNulls(List.of("a"), "list")
            .nullOrNoNulls((List<?>) null, "list")
            .nullOrNoNulls((Map<?, ?>) null, "map");

    assertThat(validator.getErrors()).isEmpty();
  }

  @Test
  void nullOrNoNullsStillRejectsNullItems() {
    var validator =
        ValidCheck.check()
            .nullOrNoNulls(Collections.singletonList(null), "list")
            .nullOrNoNulls(Collections.singletonMap("k", null), "map");

    assertThat(validator.getErrors())
        .containsExactly(
            error("list[0]", "must not be null"), error("map", "must not contain null values"));
  }

  @Test
  void noNullsFailsFast() {
    assertThatThrownBy(() -> ValidCheck.require().noNulls(Arrays.asList(null, null), "tags"))
        .isInstanceOfSatisfying(
            ValidationException.class,
            e -> assertThat(e.getErrors()).containsExactly(error("tags[0]", "must not be null")));
  }

  @Test
  void exclusiveBounds() {
    var valid =
        ValidCheck.check()
            .greaterThan(6, 5, "a")
            .greaterThan(5.1, 5.0)
            .lessThan(4, 5, "a")
            .lessThan(4.9, 5.0)
            .nullOrGreaterThan(null, 5, "a")
            .nullOrGreaterThan(6, 5)
            .nullOrLessThan(null, 5, "a")
            .nullOrLessThan(4, 5);
    assertThat(valid.getErrors()).isEmpty();

    var invalid =
        ValidCheck.check()
            .greaterThan(5, 5, "a")
            .greaterThan(null, 5, "b")
            .greaterThan(5, 5)
            .greaterThan(5, 5, () -> "custom")
            .lessThan(5, 5, "c")
            .lessThan(null, 5, "d")
            .lessThan(5, 5)
            .lessThan(5, 5, () -> "custom")
            .nullOrGreaterThan(5, 5, "e")
            .nullOrGreaterThan(5, 5, () -> "custom")
            .nullOrLessThan(5, 5, "f")
            .nullOrLessThan(5, 5, () -> "custom");
    assertThat(invalid.getErrors())
        .containsExactly(
            error("a", "must be greater than 5"),
            error("b", "must be greater than 5"),
            error(null, "parameter must be greater than 5"),
            error(null, "custom"),
            error("c", "must be less than 5"),
            error("d", "must be less than 5"),
            error(null, "parameter must be less than 5"),
            error(null, "custom"),
            error("e", "must be null or greater than 5"),
            error(null, "custom"),
            error("f", "must be null or less than 5"),
            error(null, "custom"));
  }

  @Test
  void exclusiveBoundsRequireABound() {
    var validator = ValidCheck.check();

    assertThatThrownBy(() -> validator.greaterThan(1, null, "a"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> validator.lessThan(1, null, "a"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> validator.nullOrGreaterThan(1, null, "a"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> validator.nullOrLessThan(1, null, "a"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void largeNumbersAreComparedExactly() {
    var bound = BigInteger.TWO.pow(100);

    var validator =
        ValidCheck.check()
            .max(TWO_POW_53 + 1, TWO_POW_53, "max")
            .min(TWO_POW_53, TWO_POW_53 + 1, "min")
            .inRange(TWO_POW_53 + 1, 0L, TWO_POW_53, "range")
            .nullOrMax(TWO_POW_53 + 1, TWO_POW_53, "nullOrMax")
            .nullOrMin(TWO_POW_53, TWO_POW_53 + 1, "nullOrMin")
            .nullOrInRange(TWO_POW_53 + 1, 0L, TWO_POW_53, "nullOrRange")
            .max(new AtomicLong(TWO_POW_53 + 1), new AtomicLong(TWO_POW_53), "atomic")
            .max(bound.add(BigInteger.ONE), bound, "bigInteger")
            .max(new BigDecimal("0.1000000000000000000001"), new BigDecimal("0.1"), "bigDecimal")
            .<Number>max(new BigDecimal("1.5"), 1, "mixed");

    assertThat(validator.getErrors())
        .extracting(ValidationError::field)
        .containsExactly(
            "max",
            "min",
            "range",
            "nullOrMax",
            "nullOrMin",
            "nullOrRange",
            "atomic",
            "bigInteger",
            "bigDecimal",
            "mixed");
    assertThat(
            ValidCheck.check()
                .greaterThan(TWO_POW_53 + 1, TWO_POW_53)
                .max(new BigDecimal("1.0"), new BigDecimal("1.00"))
                .isPositive(new BigDecimal("1e-400"))
                .isNegative(new BigDecimal("-1e-400"))
                .getErrors())
        .isEmpty();
  }

  @Test
  void floatingPointComparisonIsUnchanged() {
    assertThat(
            ValidCheck.check()
                .max(0.1, 0.1)
                .<Number>max(0.1, new BigDecimal("0.1"))
                .inRange(1.5f, 1.0f, 2.0f)
                .inRange(Double.NaN, 0.0, 1.0)
                .isPositive(Double.NaN)
                .max(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY)
                .getErrors())
        .isEmpty();
    assertThat(ValidCheck.check().max(Double.POSITIVE_INFINITY, 1.0).isValid()).isFalse();
  }

  @Test
  void validatedCollectionsCanBeCopied() {
    var source = new ArrayList<>(List.of("a"));
    ValidCheck.require().noNulls(source, "tags");

    var copy = List.copyOf(source);
    source.clear();

    assertThat(copy).containsExactly("a");
  }

  @Test
  void containsPatternFindsMatchAnywhere() {
    var digits = Pattern.compile("[0-9]+");

    assertThat(
            ValidCheck.check()
                .containsPattern("ab12", "[0-9]+", "code")
                .containsPattern("ab12", digits, "code")
                .nullOrContainsPattern("ab12", "[0-9]+", "code")
                .nullOrContainsPattern("ab12", digits, "code")
                .nullOrContainsPattern(null, "[0-9]+", "code")
                .nullOrContainsPattern(null, digits, "code")
                .getErrors())
        .isEmpty();
    assertThat(ValidCheck.check().matches("ab12", "[0-9]+", "code").isValid()).isFalse();
  }

  @Test
  void containsPatternReportsMissingMatch() {
    var digits = Pattern.compile("[0-9]+");
    var required = error("code", "must match pattern '[0-9]+'");
    var optional = error("code", "must be null or match pattern '[0-9]+'");

    assertThat(
            ValidCheck.check()
                .containsPattern("ab", "[0-9]+", "code")
                .containsPattern("ab", digits, "code")
                .containsPattern(null, "[0-9]+", "code")
                .containsPattern(null, digits, "code")
                .nullOrContainsPattern("ab", "[0-9]+", "code")
                .nullOrContainsPattern("ab", digits, "code")
                .getErrors())
        .containsExactly(required, required, required, required, optional, optional);
  }

  @Test
  void containsPatternRejectsNullRegex() {
    var validator = ValidCheck.check();

    assertThatThrownBy(() -> validator.containsPattern("a", (String) null, "code"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> validator.containsPattern("a", (Pattern) null, "code"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> validator.nullOrContainsPattern("a", (String) null, "code"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> validator.nullOrContainsPattern("a", (Pattern) null, "code"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void exclusiveBoundsRejectNaN() {
    assertThat(
            ValidCheck.check()
                .greaterThan(Double.NaN, 0.0, "a")
                .lessThan(Double.NaN, 0.0, "b")
                .nullOrGreaterThan(Float.NaN, 0.0f, "c")
                .nullOrLessThan(Float.NaN, 0.0f, "d")
                .getErrors())
        .extracting(ValidationError::field)
        .containsExactly("a", "b", "c", "d");
  }

  @Test
  void errorsNeverIncludeMapKeys() {
    var secret = "user@example.com";
    var validator = ValidCheck.check().noNulls(Collections.singletonMap(secret, null), "labels");

    assertThat(validator.getErrors())
        .containsExactly(error("labels", "must not contain null values"));
    assertThatThrownBy(validator::validate).hasMessageNotContaining(secret);
  }

  @Test
  void lengthCountsCharactersNotCodeUnits() {
    var emoji = "\uD83D\uDE00";
    var validator =
        ValidCheck.check()
            .hasLength(emoji.repeat(3), 3, 3, "exact")
            .nullOrHasLength(emoji.repeat(3), 3, 3, "exact")
            .nullOrHasLength(null, 3, 3, "absent")
            .hasLength(emoji, 2, 5, "short")
            .nullOrHasLength(emoji, 2, 5, "short")
            .hasLength("a" + emoji.repeat(3), 1, 3, "long");

    assertThat(validator.getErrors())
        .containsExactly(
            error("short", "must have length between 2 and 5"),
            error("short", "must be null or have length between 2 and 5"),
            error("long", "must have length between 1 and 3"));
  }

  @Test
  void oneSidedLimitsAreWordedAsSuch() {
    var items = List.of(1, 2, 3);
    var map = Map.of(1, 1, 2, 2, 3, 3);
    var max = Integer.MAX_VALUE;
    var validator =
        ValidCheck.check()
            .hasLength("12345678", 8, max, "password")
            .hasLength("1234567", 8, max, "password")
            .nullOrHasLength("abc", 0, 2, "title")
            .hasSize(items, 0, 2, "items")
            .nullOrHasSize(items, 4, max, "items")
            .hasSize(map, 4, max, "map")
            .nullOrHasSize(map, 0, 2, "map");

    assertThat(validator.getErrors())
        .containsExactly(
            error("password", "must have length of at least 8"),
            error("title", "must be null or have length of at most 2"),
            error("items", "must have size of at most 2"),
            error("items", "must be null or have size of at least 4"),
            error("map", "must have size of at least 4"),
            error("map", "must be null or have size of at most 2"));
  }
}
