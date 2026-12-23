package io.github.aglibs.validcheck;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * A batch validator that collects multiple validation errors before throwing. Extends {@link
 * Validator} with the ability to explicitly trigger validation after collecting errors.
 *
 * <p>This validator is designed for scenarios where you want to collect all validation failures and
 * report them together, rather than failing on the first error:
 *
 * <pre>{@code
 * BatchValidator validator = ValidCheck.check();
 * validator.notNull(name, "name")
 *          .notBlank(name, "name")
 *          .hasLength(name, 1, 50, "name")
 *          .isPositive(age, "age")
 *          .validate(); // Throws ValidationException with all collected errors
 * }</pre>
 *
 * <p>The validator also supports conditional validation:
 *
 * <pre>{@code
 * ValidCheck.check()
 *          .when(updateMode, v -> v.notNull(id, "id"))
 *          .notBlank(name, "name")
 *          .validate();
 * }</pre>
 *
 * <p>Multiple validators can be combined:
 *
 * <pre>{@code
 * BatchValidator addressValidator = ValidCheck.check()
 *     .notBlank(street, "street")
 *     .notBlank(city, "city");
 *
 * ValidCheck.check()
 *          .notBlank(name, "name")
 *          .include(addressValidator)
 *          .validate();
 * }</pre>
 *
 * <p>Error inspection without throwing exceptions:
 *
 * <pre>{@code
 * BatchValidator validator = ValidCheck.check()
 *     .notNull(name, "name")
 *     .isPositive(age, "age");
 *
 * if (!validator.isValid()) {
 *     List<ValidationError> errors = validator.getErrors();
 *     // Handle errors without exception
 * }
 * }</pre>
 *
 * <p><strong>Note:</strong> By default, validation failures throw {@link ValidationException}. To
 * throw custom exception types, use {@link ValidCheck#checkWith(java.util.function.Function)} with
 * a custom exception factory.
 *
 * @since 1.0.0
 * @see ValidCheck#check()
 * @see ValidCheck#checkWith(java.util.function.Function)
 * @see Validator
 * @see ValidationException
 */
public class BatchValidator extends Validator {

  /**
   * Constructs a new BatchValidator.
   *
   * @param exceptionFactory factory function to create custom exceptions from validation errors
   */
  BatchValidator(Function<List<ValidationError>, RuntimeException> exceptionFactory) {
    super(false, exceptionFactory);
  }

  private BatchValidator(BatchValidator parent, String itemName) {
    super(parent, itemName);
  }

  /**
   * Includes all validation errors from another BatchValidator into this one. This allows combining
   * validation results from multiple validators.
   *
   * @param validator the validator whose errors should be included
   * @return this validator instance for method chaining
   */
  public BatchValidator include(BatchValidator validator) {
    List.copyOf(validator.errors)
        .forEach(e -> errors.add(new ValidationError(resolve(e.field()), e.message())));
    return this;
  }

  /**
   * Conditionally applies validation rules based on the specified condition. If the condition is
   * true, the provided validation block is executed.
   *
   * @param condition the condition to evaluate
   * @param validations the validation block to execute if condition is true
   * @return this validator instance for method chaining
   */
  public BatchValidator when(boolean condition, Consumer<BatchValidator> validations) {
    if (condition) {
      validations.accept(this);
    }

    return this;
  }

  /**
   * Validates that the specified collection is not null and applies a check to every item.
   *
   * <p>Inside the check, a validation without a name reports the item itself, and a validation with
   * a name reports a field of the item, for example {@code users[0].email}.
   *
   * <pre>{@code
   * ValidCheck.check()
   *     .each(tags, "tags", (v, tag) -> v.hasLength(tag, 1, 20))
   *     .validate(); // 'tags[2]' must have length between 1 and 20
   * }</pre>
   *
   * @param <T> the type of the items
   * @param value the collection to check
   * @param name the parameter name for error messages
   * @param itemCheck the check to apply to every item, including null ones
   * @return this validator instance for method chaining
   */
  public <T> BatchValidator each(
      Collection<T> value, String name, BiConsumer<BatchValidator, ? super T> itemCheck) {
    notNull(value, name);
    return nullOrEach(value, name, itemCheck);
  }

  /**
   * Validates that the specified collection is not null and applies a check to every item.
   *
   * @param <T> the type of the items
   * @param value the collection to check
   * @param itemCheck the check to apply to every item, including null ones
   * @return this validator instance for method chaining
   * @see #each(Collection, String, BiConsumer)
   */
  public <T> BatchValidator each(
      Collection<T> value, BiConsumer<BatchValidator, ? super T> itemCheck) {
    return each(value, null, itemCheck);
  }

  /**
   * Validates that the specified map is not null and applies a check to every value.
   *
   * <pre>{@code
   * ValidCheck.check()
   *     .each(labels, "labels", (v, label) -> v.hasLength(label, 1, 20))
   *     .validate(); // 'labels[*]' must have length between 1 and 20
   * }</pre>
   *
   * @param <T> the type of the values
   * @param value the map to check
   * @param name the parameter name for error messages
   * @param itemCheck the check to apply to every value, including null ones
   * @return this validator instance for method chaining
   */
  public <T> BatchValidator each(
      Map<?, T> value, String name, BiConsumer<BatchValidator, ? super T> itemCheck) {
    notNull(value, name);
    return nullOrEach(value, name, itemCheck);
  }

  /**
   * Validates that the specified map is not null and applies a check to every value.
   *
   * @param <T> the type of the values
   * @param value the map to check
   * @param itemCheck the check to apply to every value, including null ones
   * @return this validator instance for method chaining
   * @see #each(Map, String, BiConsumer)
   */
  public <T> BatchValidator each(Map<?, T> value, BiConsumer<BatchValidator, ? super T> itemCheck) {
    return each(value, null, itemCheck);
  }

  /**
   * Applies a check to every item of the specified collection, which may be null.
   *
   * <pre>{@code
   * ValidCheck.check()
   *     .nullOrEach(tags, "tags", (v, tag) -> v.hasLength(tag, 1, 20))
   *     .validate(); // 'tags[2]' must have length between 1 and 20
   * }</pre>
   *
   * @param <T> the type of the items
   * @param value the collection to check (can be null)
   * @param name the parameter name for error messages
   * @param itemCheck the check to apply to every item, including null ones
   * @return this validator instance for method chaining
   */
  public <T> BatchValidator nullOrEach(
      Collection<T> value, String name, BiConsumer<BatchValidator, ? super T> itemCheck) {
    if (value != null) {
      var index = 0;
      for (var item : value) {
        itemCheck.accept(new BatchValidator(this, itemName(name, index++)), item);
      }
    }

    return this;
  }

  /**
   * Applies a check to every item of the specified collection, which may be null.
   *
   * @param <T> the type of the items
   * @param value the collection to check (can be null)
   * @param itemCheck the check to apply to every item, including null ones
   * @return this validator instance for method chaining
   * @see #nullOrEach(Collection, String, BiConsumer)
   */
  public <T> BatchValidator nullOrEach(
      Collection<T> value, BiConsumer<BatchValidator, ? super T> itemCheck) {
    return nullOrEach(value, null, itemCheck);
  }

  /**
   * Applies a check to every value of the specified map, which may be null.
   *
   * <pre>{@code
   * ValidCheck.check()
   *     .nullOrEach(labels, "labels", (v, label) -> v.hasLength(label, 1, 20))
   *     .validate(); // 'labels[*]' must have length between 1 and 20
   * }</pre>
   *
   * @param <T> the type of the values
   * @param value the map to check (can be null)
   * @param name the parameter name for error messages
   * @param itemCheck the check to apply to every value, including null ones
   * @return this validator instance for method chaining
   */
  public <T> BatchValidator nullOrEach(
      Map<?, T> value, String name, BiConsumer<BatchValidator, ? super T> itemCheck) {
    if (value != null) {
      var validator = new BatchValidator(this, mapValueName(name));
      value.values().forEach(item -> itemCheck.accept(validator, item));
    }

    return this;
  }

  /**
   * Applies a check to every value of the specified map, which may be null.
   *
   * @param <T> the type of the values
   * @param value the map to check (can be null)
   * @param itemCheck the check to apply to every value, including null ones
   * @return this validator instance for method chaining
   * @see #nullOrEach(Map, String, BiConsumer)
   */
  public <T> BatchValidator nullOrEach(
      Map<?, T> value, BiConsumer<BatchValidator, ? super T> itemCheck) {
    return nullOrEach(value, null, itemCheck);
  }

  /**
   * Returns the list of validation error messages collected so far. This method allows inspection
   * of validation errors before or instead of calling {@link #validate()}.
   *
   * @return a list of the current validation errors
   */
  public List<ValidationError> getErrors() {
    return errors;
  }

  /**
   * Checks if all validations performed so far have passed. This method provides a way to check
   * validation status without throwing an exception.
   *
   * @return {@code true} if no validation errors have been recorded, {@code false} otherwise
   */
  public boolean isValid() {
    return errors.isEmpty();
  }

  /**
   * {@inheritDoc}
   *
   * <p>Validates that no errors have been collected and throws an exception if any exist.
   */
  @Override
  public void validate() {
    super.validate();
  }

  @Override
  public BatchValidator assertTrue(boolean condition, String message) {
    return (BatchValidator) super.assertTrue(condition, message);
  }

  @Override
  public BatchValidator assertTrue(boolean condition, Supplier<String> messageSupplier) {
    return (BatchValidator) super.assertTrue(condition, messageSupplier);
  }

  @Override
  public BatchValidator assertFalse(boolean condition, String message) {
    return (BatchValidator) super.assertFalse(condition, message);
  }

  @Override
  public BatchValidator assertFalse(boolean condition, Supplier<String> messageSupplier) {
    return (BatchValidator) super.assertFalse(condition, messageSupplier);
  }

  @Override
  public BatchValidator notNull(Object value, String name) {
    return (BatchValidator) super.notNull(value, name);
  }

  @Override
  public BatchValidator notNull(Object value, Supplier<String> messageSupplier) {
    return (BatchValidator) super.notNull(value, messageSupplier);
  }

  @Override
  public BatchValidator notNull(Object value) {
    return (BatchValidator) super.notNull(value);
  }

  @Override
  public <T extends Number> BatchValidator inRange(T value, T min, T max, String name) {
    return (BatchValidator) super.inRange(value, min, max, name);
  }

  @Override
  public <T extends Number> BatchValidator inRange(
      T value, T min, T max, Supplier<String> messageSupplier) {
    return (BatchValidator) super.inRange(value, min, max, messageSupplier);
  }

  @Override
  public <T extends Number> BatchValidator inRange(T value, T min, T max) {
    return (BatchValidator) super.inRange(value, min, max);
  }

  @Override
  public BatchValidator notEmpty(String value, String name) {
    return (BatchValidator) super.notEmpty(value, name);
  }

  @Override
  public BatchValidator notEmpty(String value, Supplier<String> messageSupplier) {
    return (BatchValidator) super.notEmpty(value, messageSupplier);
  }

  @Override
  public BatchValidator notEmpty(String value) {
    return (BatchValidator) super.notEmpty(value);
  }

  @Override
  public BatchValidator notEmpty(Collection<?> value, String name) {
    return (BatchValidator) super.notEmpty(value, name);
  }

  @Override
  public BatchValidator notEmpty(Collection<?> value, Supplier<String> messageSupplier) {
    return (BatchValidator) super.notEmpty(value, messageSupplier);
  }

  @Override
  public BatchValidator notEmpty(Collection<?> value) {
    return (BatchValidator) super.notEmpty(value);
  }

  @Override
  public BatchValidator notEmpty(Map<?, ?> value, String name) {
    return (BatchValidator) super.notEmpty(value, name);
  }

  @Override
  public BatchValidator notEmpty(Map<?, ?> value, Supplier<String> messageSupplier) {
    return (BatchValidator) super.notEmpty(value, messageSupplier);
  }

  @Override
  public BatchValidator notEmpty(Map<?, ?> value) {
    return (BatchValidator) super.notEmpty(value);
  }

  @Override
  public BatchValidator notBlank(String value, String name) {
    return (BatchValidator) super.notBlank(value, name);
  }

  @Override
  public BatchValidator notBlank(String value, Supplier<String> messageSupplier) {
    return (BatchValidator) super.notBlank(value, messageSupplier);
  }

  @Override
  public BatchValidator notBlank(String value) {
    return (BatchValidator) super.notBlank(value);
  }

  @Override
  public BatchValidator hasLength(String value, int minLength, int maxLength, String name) {
    return (BatchValidator) super.hasLength(value, minLength, maxLength, name);
  }

  @Override
  public BatchValidator hasLength(
      String value, int minLength, int maxLength, Supplier<String> messageSupplier) {
    return (BatchValidator) super.hasLength(value, minLength, maxLength, messageSupplier);
  }

  @Override
  public BatchValidator hasLength(String value, int minLength, int maxLength) {
    return (BatchValidator) super.hasLength(value, minLength, maxLength);
  }

  @Override
  public BatchValidator hasSize(Collection<?> value, int minSize, int maxSize, String name) {
    return (BatchValidator) super.hasSize(value, minSize, maxSize, name);
  }

  @Override
  public BatchValidator hasSize(
      Collection<?> value, int minSize, int maxSize, Supplier<String> messageSupplier) {
    return (BatchValidator) super.hasSize(value, minSize, maxSize, messageSupplier);
  }

  @Override
  public BatchValidator hasSize(Collection<?> value, int minSize, int maxSize) {
    return (BatchValidator) super.hasSize(value, minSize, maxSize);
  }

  @Override
  public BatchValidator hasSize(Map<?, ?> value, int minSize, int maxSize, String name) {
    return (BatchValidator) super.hasSize(value, minSize, maxSize, name);
  }

  @Override
  public BatchValidator hasSize(
      Map<?, ?> value, int minSize, int maxSize, Supplier<String> messageSupplier) {
    return (BatchValidator) super.hasSize(value, minSize, maxSize, messageSupplier);
  }

  @Override
  public BatchValidator hasSize(Map<?, ?> value, int minSize, int maxSize) {
    return (BatchValidator) super.hasSize(value, minSize, maxSize);
  }

  @Override
  public BatchValidator isPositive(Number value, String name) {
    return (BatchValidator) super.isPositive(value, name);
  }

  @Override
  public BatchValidator isPositive(Number value, Supplier<String> messageSupplier) {
    return (BatchValidator) super.isPositive(value, messageSupplier);
  }

  @Override
  public BatchValidator isPositive(Number value) {
    return (BatchValidator) super.isPositive(value);
  }

  @Override
  public BatchValidator isNegative(Number value, String name) {
    return (BatchValidator) super.isNegative(value, name);
  }

  @Override
  public BatchValidator isNegative(Number value, Supplier<String> messageSupplier) {
    return (BatchValidator) super.isNegative(value, messageSupplier);
  }

  @Override
  public BatchValidator isNegative(Number value) {
    return (BatchValidator) super.isNegative(value);
  }

  @Override
  public BatchValidator containsPattern(String value, String regex, String name) {
    return (BatchValidator) super.containsPattern(value, regex, name);
  }

  @Override
  public BatchValidator containsPattern(String value, String regex) {
    return (BatchValidator) super.containsPattern(value, regex);
  }

  @Override
  public BatchValidator containsPattern(String value, Pattern regex, String name) {
    return (BatchValidator) super.containsPattern(value, regex, name);
  }

  @Override
  public BatchValidator containsPattern(String value, Pattern regex) {
    return (BatchValidator) super.containsPattern(value, regex);
  }

  @Override
  public BatchValidator matches(String value, String regex, String name) {
    return (BatchValidator) super.matches(value, regex, name);
  }

  @Override
  public BatchValidator matches(String value, String regex, Supplier<String> messageSupplier) {
    return (BatchValidator) super.matches(value, regex, messageSupplier);
  }

  @Override
  public BatchValidator matches(String value, String regex) {
    return (BatchValidator) super.matches(value, regex);
  }

  @Override
  public BatchValidator matches(String value, Pattern regex, String name) {
    return (BatchValidator) super.matches(value, regex, name);
  }

  @Override
  public BatchValidator matches(String value, Pattern regex, Supplier<String> messageSupplier) {
    return (BatchValidator) super.matches(value, regex, messageSupplier);
  }

  @Override
  public BatchValidator matches(String value, Pattern regex) {
    return (BatchValidator) super.matches(value, regex);
  }

  @Override
  public <T extends Number> BatchValidator nullOrInRange(T value, T min, T max, String name) {
    return (BatchValidator) super.nullOrInRange(value, min, max, name);
  }

  @Override
  public <T extends Number> BatchValidator nullOrInRange(
      T value, T min, T max, Supplier<String> messageSupplier) {
    return (BatchValidator) super.nullOrInRange(value, min, max, messageSupplier);
  }

  @Override
  public <T extends Number> BatchValidator nullOrInRange(T value, T min, T max) {
    return (BatchValidator) super.nullOrInRange(value, min, max);
  }

  @Override
  public BatchValidator nullOrNotEmpty(String value, String name) {
    return (BatchValidator) super.nullOrNotEmpty(value, name);
  }

  @Override
  public BatchValidator nullOrNotEmpty(String value, Supplier<String> messageSupplier) {
    return (BatchValidator) super.nullOrNotEmpty(value, messageSupplier);
  }

  @Override
  public BatchValidator nullOrNotEmpty(String value) {
    return (BatchValidator) super.nullOrNotEmpty(value);
  }

  @Override
  public BatchValidator nullOrNotEmpty(Collection<?> value, String name) {
    return (BatchValidator) super.nullOrNotEmpty(value, name);
  }

  @Override
  public BatchValidator nullOrNotEmpty(Collection<?> value, Supplier<String> messageSupplier) {
    return (BatchValidator) super.nullOrNotEmpty(value, messageSupplier);
  }

  @Override
  public BatchValidator nullOrNotEmpty(Collection<?> value) {
    return (BatchValidator) super.nullOrNotEmpty(value);
  }

  @Override
  public BatchValidator nullOrNotEmpty(Map<?, ?> value, String name) {
    return (BatchValidator) super.nullOrNotEmpty(value, name);
  }

  @Override
  public BatchValidator nullOrNotEmpty(Map<?, ?> value, Supplier<String> messageSupplier) {
    return (BatchValidator) super.nullOrNotEmpty(value, messageSupplier);
  }

  @Override
  public BatchValidator nullOrNotEmpty(Map<?, ?> value) {
    return (BatchValidator) super.nullOrNotEmpty(value);
  }

  @Override
  public BatchValidator nullOrNotBlank(String value, String name) {
    return (BatchValidator) super.nullOrNotBlank(value, name);
  }

  @Override
  public BatchValidator nullOrNotBlank(String value, Supplier<String> messageSupplier) {
    return (BatchValidator) super.nullOrNotBlank(value, messageSupplier);
  }

  @Override
  public BatchValidator nullOrNotBlank(String value) {
    return (BatchValidator) super.nullOrNotBlank(value);
  }

  @Override
  public BatchValidator nullOrHasLength(String value, int minLength, int maxLength, String name) {
    return (BatchValidator) super.nullOrHasLength(value, minLength, maxLength, name);
  }

  @Override
  public BatchValidator nullOrHasLength(
      String value, int minLength, int maxLength, Supplier<String> messageSupplier) {
    return (BatchValidator) super.nullOrHasLength(value, minLength, maxLength, messageSupplier);
  }

  @Override
  public BatchValidator nullOrHasLength(String value, int minLength, int maxLength) {
    return (BatchValidator) super.nullOrHasLength(value, minLength, maxLength);
  }

  @Override
  public BatchValidator nullOrHasSize(Collection<?> value, int minSize, int maxSize, String name) {
    return (BatchValidator) super.nullOrHasSize(value, minSize, maxSize, name);
  }

  @Override
  public BatchValidator nullOrHasSize(
      Collection<?> value, int minSize, int maxSize, Supplier<String> messageSupplier) {
    return (BatchValidator) super.nullOrHasSize(value, minSize, maxSize, messageSupplier);
  }

  @Override
  public BatchValidator nullOrHasSize(Collection<?> value, int minSize, int maxSize) {
    return (BatchValidator) super.nullOrHasSize(value, minSize, maxSize);
  }

  @Override
  public BatchValidator nullOrHasSize(Map<?, ?> value, int minSize, int maxSize, String name) {
    return (BatchValidator) super.nullOrHasSize(value, minSize, maxSize, name);
  }

  @Override
  public BatchValidator nullOrHasSize(
      Map<?, ?> value, int minSize, int maxSize, Supplier<String> messageSupplier) {
    return (BatchValidator) super.nullOrHasSize(value, minSize, maxSize, messageSupplier);
  }

  @Override
  public BatchValidator nullOrHasSize(Map<?, ?> value, int minSize, int maxSize) {
    return (BatchValidator) super.nullOrHasSize(value, minSize, maxSize);
  }

  @Override
  public BatchValidator nullOrIsPositive(Number value, String name) {
    return (BatchValidator) super.nullOrIsPositive(value, name);
  }

  @Override
  public BatchValidator nullOrIsPositive(Number value, Supplier<String> messageSupplier) {
    return (BatchValidator) super.nullOrIsPositive(value, messageSupplier);
  }

  @Override
  public BatchValidator nullOrIsPositive(Number value) {
    return (BatchValidator) super.nullOrIsPositive(value);
  }

  @Override
  public BatchValidator nullOrIsNegative(Number value, String name) {
    return (BatchValidator) super.nullOrIsNegative(value, name);
  }

  @Override
  public BatchValidator nullOrIsNegative(Number value, Supplier<String> messageSupplier) {
    return (BatchValidator) super.nullOrIsNegative(value, messageSupplier);
  }

  @Override
  public BatchValidator nullOrIsNegative(Number value) {
    return (BatchValidator) super.nullOrIsNegative(value);
  }

  @Override
  public BatchValidator nullOrContainsPattern(String value, String regex, String name) {
    return (BatchValidator) super.nullOrContainsPattern(value, regex, name);
  }

  @Override
  public BatchValidator nullOrContainsPattern(String value, String regex) {
    return (BatchValidator) super.nullOrContainsPattern(value, regex);
  }

  @Override
  public BatchValidator nullOrContainsPattern(String value, Pattern regex, String name) {
    return (BatchValidator) super.nullOrContainsPattern(value, regex, name);
  }

  @Override
  public BatchValidator nullOrContainsPattern(String value, Pattern regex) {
    return (BatchValidator) super.nullOrContainsPattern(value, regex);
  }

  @Override
  public BatchValidator nullOrMatches(String value, String regex, String name) {
    return (BatchValidator) super.nullOrMatches(value, regex, name);
  }

  @Override
  public BatchValidator nullOrMatches(
      String value, String regex, Supplier<String> messageSupplier) {
    return (BatchValidator) super.nullOrMatches(value, regex, messageSupplier);
  }

  @Override
  public BatchValidator nullOrMatches(String value, String regex) {
    return (BatchValidator) super.nullOrMatches(value, regex);
  }

  @Override
  public BatchValidator nullOrMatches(String value, Pattern regex, String name) {
    return (BatchValidator) super.nullOrMatches(value, regex, name);
  }

  @Override
  public BatchValidator nullOrMatches(
      String value, Pattern regex, Supplier<String> messageSupplier) {
    return (BatchValidator) super.nullOrMatches(value, regex, messageSupplier);
  }

  @Override
  public BatchValidator nullOrMatches(String value, Pattern regex) {
    return (BatchValidator) super.nullOrMatches(value, regex);
  }

  @Override
  public BatchValidator isNonNegative(Number value, String name) {
    return (BatchValidator) super.isNonNegative(value, name);
  }

  @Override
  public BatchValidator isNonNegative(Number value, Supplier<String> messageSupplier) {
    return (BatchValidator) super.isNonNegative(value, messageSupplier);
  }

  @Override
  public BatchValidator isNonNegative(Number value) {
    return (BatchValidator) super.isNonNegative(value);
  }

  @Override
  public BatchValidator isNonPositive(Number value, String name) {
    return (BatchValidator) super.isNonPositive(value, name);
  }

  @Override
  public BatchValidator isNonPositive(Number value, Supplier<String> messageSupplier) {
    return (BatchValidator) super.isNonPositive(value, messageSupplier);
  }

  @Override
  public BatchValidator isNonPositive(Number value) {
    return (BatchValidator) super.isNonPositive(value);
  }

  @Override
  public BatchValidator nullOrIsNonNegative(Number value, String name) {
    return (BatchValidator) super.nullOrIsNonNegative(value, name);
  }

  @Override
  public BatchValidator nullOrIsNonNegative(Number value, Supplier<String> messageSupplier) {
    return (BatchValidator) super.nullOrIsNonNegative(value, messageSupplier);
  }

  @Override
  public BatchValidator nullOrIsNonNegative(Number value) {
    return (BatchValidator) super.nullOrIsNonNegative(value);
  }

  @Override
  public BatchValidator nullOrIsNonPositive(Number value, String name) {
    return (BatchValidator) super.nullOrIsNonPositive(value, name);
  }

  @Override
  public BatchValidator nullOrIsNonPositive(Number value, Supplier<String> messageSupplier) {
    return (BatchValidator) super.nullOrIsNonPositive(value, messageSupplier);
  }

  @Override
  public BatchValidator nullOrIsNonPositive(Number value) {
    return (BatchValidator) super.nullOrIsNonPositive(value);
  }

  @Override
  public <T extends Number> BatchValidator min(T value, T minValue, String name) {
    return (BatchValidator) super.min(value, minValue, name);
  }

  @Override
  public <T extends Number> BatchValidator min(
      T value, T minValue, Supplier<String> messageSupplier) {
    return (BatchValidator) super.min(value, minValue, messageSupplier);
  }

  @Override
  public <T extends Number> BatchValidator min(T value, T minValue) {
    return (BatchValidator) super.min(value, minValue);
  }

  @Override
  public <T extends Number> BatchValidator max(T value, T maxValue, String name) {
    return (BatchValidator) super.max(value, maxValue, name);
  }

  @Override
  public <T extends Number> BatchValidator max(
      T value, T maxValue, Supplier<String> messageSupplier) {
    return (BatchValidator) super.max(value, maxValue, messageSupplier);
  }

  @Override
  public <T extends Number> BatchValidator max(T value, T maxValue) {
    return (BatchValidator) super.max(value, maxValue);
  }

  @Override
  public <T extends Number> BatchValidator nullOrMin(T value, T minValue, String name) {
    return (BatchValidator) super.nullOrMin(value, minValue, name);
  }

  @Override
  public <T extends Number> BatchValidator nullOrMin(
      T value, T minValue, Supplier<String> messageSupplier) {
    return (BatchValidator) super.nullOrMin(value, minValue, messageSupplier);
  }

  @Override
  public <T extends Number> BatchValidator nullOrMin(T value, T minValue) {
    return (BatchValidator) super.nullOrMin(value, minValue);
  }

  @Override
  public <T extends Number> BatchValidator nullOrMax(T value, T maxValue, String name) {
    return (BatchValidator) super.nullOrMax(value, maxValue, name);
  }

  @Override
  public <T extends Number> BatchValidator nullOrMax(
      T value, T maxValue, Supplier<String> messageSupplier) {
    return (BatchValidator) super.nullOrMax(value, maxValue, messageSupplier);
  }

  @Override
  public <T extends Number> BatchValidator nullOrMax(T value, T maxValue) {
    return (BatchValidator) super.nullOrMax(value, maxValue);
  }

  @Override
  public BatchValidator isNull(Object value, String name) {
    return (BatchValidator) super.isNull(value, name);
  }

  @Override
  public BatchValidator isNull(Object value, Supplier<String> messageSupplier) {
    return (BatchValidator) super.isNull(value, messageSupplier);
  }

  @Override
  public BatchValidator isNull(Object value) {
    return (BatchValidator) super.isNull(value);
  }

  @Override
  public BatchValidator assertTrue(boolean condition, String name, String message) {
    return (BatchValidator) super.assertTrue(condition, name, message);
  }

  @Override
  public BatchValidator assertFalse(boolean condition, String name, String message) {
    return (BatchValidator) super.assertFalse(condition, name, message);
  }

  @Override
  public <T extends Number> BatchValidator greaterThan(T value, T lowerBound, String name) {
    return (BatchValidator) super.greaterThan(value, lowerBound, name);
  }

  @Override
  public <T extends Number> BatchValidator greaterThan(
      T value, T lowerBound, Supplier<String> messageSupplier) {
    return (BatchValidator) super.greaterThan(value, lowerBound, messageSupplier);
  }

  @Override
  public <T extends Number> BatchValidator greaterThan(T value, T lowerBound) {
    return (BatchValidator) super.greaterThan(value, lowerBound);
  }

  @Override
  public <T extends Number> BatchValidator lessThan(T value, T upperBound, String name) {
    return (BatchValidator) super.lessThan(value, upperBound, name);
  }

  @Override
  public <T extends Number> BatchValidator lessThan(
      T value, T upperBound, Supplier<String> messageSupplier) {
    return (BatchValidator) super.lessThan(value, upperBound, messageSupplier);
  }

  @Override
  public <T extends Number> BatchValidator lessThan(T value, T upperBound) {
    return (BatchValidator) super.lessThan(value, upperBound);
  }

  @Override
  public <T extends Number> BatchValidator nullOrGreaterThan(T value, T lowerBound, String name) {
    return (BatchValidator) super.nullOrGreaterThan(value, lowerBound, name);
  }

  @Override
  public <T extends Number> BatchValidator nullOrGreaterThan(
      T value, T lowerBound, Supplier<String> messageSupplier) {
    return (BatchValidator) super.nullOrGreaterThan(value, lowerBound, messageSupplier);
  }

  @Override
  public <T extends Number> BatchValidator nullOrGreaterThan(T value, T lowerBound) {
    return (BatchValidator) super.nullOrGreaterThan(value, lowerBound);
  }

  @Override
  public <T extends Number> BatchValidator nullOrLessThan(T value, T upperBound, String name) {
    return (BatchValidator) super.nullOrLessThan(value, upperBound, name);
  }

  @Override
  public <T extends Number> BatchValidator nullOrLessThan(
      T value, T upperBound, Supplier<String> messageSupplier) {
    return (BatchValidator) super.nullOrLessThan(value, upperBound, messageSupplier);
  }

  @Override
  public <T extends Number> BatchValidator nullOrLessThan(T value, T upperBound) {
    return (BatchValidator) super.nullOrLessThan(value, upperBound);
  }

  @Override
  public BatchValidator noNulls(Collection<?> value, String name) {
    return (BatchValidator) super.noNulls(value, name);
  }

  @Override
  public BatchValidator noNulls(Collection<?> value) {
    return (BatchValidator) super.noNulls(value);
  }

  @Override
  public BatchValidator noNulls(Map<?, ?> value, String name) {
    return (BatchValidator) super.noNulls(value, name);
  }

  @Override
  public BatchValidator noNulls(Map<?, ?> value) {
    return (BatchValidator) super.noNulls(value);
  }

  @Override
  public BatchValidator nullOrNoNulls(Collection<?> value, String name) {
    return (BatchValidator) super.nullOrNoNulls(value, name);
  }

  @Override
  public BatchValidator nullOrNoNulls(Collection<?> value) {
    return (BatchValidator) super.nullOrNoNulls(value);
  }

  @Override
  public BatchValidator nullOrNoNulls(Map<?, ?> value, String name) {
    return (BatchValidator) super.nullOrNoNulls(value, name);
  }

  @Override
  public BatchValidator nullOrNoNulls(Map<?, ?> value) {
    return (BatchValidator) super.nullOrNoNulls(value);
  }
}
