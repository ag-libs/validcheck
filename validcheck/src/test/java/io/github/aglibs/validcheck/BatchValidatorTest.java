package io.github.aglibs.validcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

@SuppressWarnings({"ConstantValue"})
class BatchValidatorTest {

  @Test
  void batchValidatorCollectsMultipleErrorsAndValidateMethod() {
    // Given - Multiple invalid values
    String nullName = null;
    String emptyEmail = "";
    Integer negativeAge = -5;

    // When - Build up multiple validations
    BatchValidator validator =
        ValidCheck.check()
            .notNull(nullName, "name")
            .notEmpty(emptyEmail, "email")
            .isPositive(negativeAge, "age");

    // Then - Test getErrors() method
    assertThat(validator.getErrors()).hasSize(3);
    assertThat(validator.getErrors())
        .containsExactlyInAnyOrder(
            new ValidationError("name", "must not be null"),
            new ValidationError("email", "must not be null or empty"),
            new ValidationError("age", "must be positive"));

    // Then - Test isValid() method
    assertThat(validator.isValid()).isFalse();

    // When & Then - Test validate() method throws with all errors
    assertThatThrownBy(validator::validate)
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining(
            "'name' must not be null; 'email' must not be null or empty; 'age' must be positive");

    // Given - Valid data
    BatchValidator validValidator =
        ValidCheck.check().notNull("John", "name").isPositive(25, "age");

    // Then - Test with valid data
    assertThat(validValidator.isValid()).isTrue();
    assertThat(validValidator.getErrors()).isEmpty();
    validValidator.validate(); // Should not throw
  }

  @Test
  void includeMethodCombinesErrorsFromOtherBatchValidators() {
    // Given - Two separate batch validators with errors
    BatchValidator userValidator =
        ValidCheck.check().notNull(null, "username").hasLength("ab", 5, 20, "password");

    BatchValidator addressValidator =
        ValidCheck.check().notBlank("", "street").isPositive(-1, "zipCode");

    // When - Use include() to combine validators
    BatchValidator combinedValidator =
        ValidCheck.check()
            .notEmpty("", "email") // Add one more error
            .include(userValidator)
            .include(addressValidator);

    // Then - Should have combined all errors from all validators
    assertThat(combinedValidator.getErrors()).hasSize(5);
    assertThat(combinedValidator.getErrors())
        .containsExactlyInAnyOrder(
            new ValidationError("email", "must not be null or empty"),
            new ValidationError("username", "must not be null"),
            new ValidationError("password", "must have length between 5 and 20"),
            new ValidationError("street", "must not be blank"),
            new ValidationError("zipCode", "must be positive"));

    // When - Include validator with no errors
    BatchValidator emptyValidator = ValidCheck.check();
    combinedValidator.include(emptyValidator);

    // Then - Should not change error count
    assertThat(combinedValidator.getErrors()).hasSize(5);
  }

  @Test
  void whenMethodAppliesConditionalValidations() {
    // Given - Test data and conditions
    String username = "user";
    String password = "weak";
    boolean isAdminMode = true;
    boolean isGuestMode = false;
    boolean requireComplexPassword = true;

    // When - Use when() for conditional validations
    BatchValidator validator =
        ValidCheck.check()
            .notBlank(username, "username")
            .when(
                isAdminMode,
                v ->
                    v.hasLength(username, 5, 30, "username") // Should execute and fail
                        .matches(username, "^admin_.*", "username")) // Should execute and fail
            .when(isGuestMode, v -> v.hasLength(username, 1, 10, "username")) // Should NOT execute
            .notBlank(password, "password")
            .when(
                requireComplexPassword,
                v ->
                    v.hasLength(password, 8, 50, "password") // Should execute and fail
                        .matches(password, ".*[A-Z].*", "password") // Should execute and fail
                        .matches(password, ".*\\d.*", "password")); // Should execute and fail

    // Then - Should only include errors from conditions that were true
    List<String> errors =
        validator.getErrors().stream().map(ValidationError::toString).collect(Collectors.toList());
    assertThat(errors).hasSize(5); // 1 base + 2 admin + 2 complex password

    // Verify admin mode validations were applied (isAdminMode=true)
    assertThat(errors)
        .anyMatch(error -> error.contains("'username' must have length between 5 and 30"));
    assertThat(errors)
        .anyMatch(error -> error.contains("'username' must match pattern '^admin_.*'"));

    // Verify guest mode validations were NOT applied (isGuestMode=false)
    assertThat(errors).noneMatch(error -> error.contains("must have length between 1 and 10"));

    // Verify complex password validations were applied (requireComplexPassword=true)
    assertThat(errors)
        .anyMatch(error -> error.contains("'password' must have length between 8 and 50"));
    assertThat(errors)
        .anyMatch(error -> error.contains("'password' must match pattern '.*[A-Z].*'"));
    assertThat(errors).anyMatch(error -> error.contains("'password' must match pattern '.*\\d.*'"));

    // When - Test with all conditions false
    BatchValidator noConditionsValidator =
        ValidCheck.check()
            .notNull("present", "value")
            .when(false, v -> v.notNull(null, "shouldNotExecute"))
            .when(false, v -> v.isNegative(1, "shouldNotExecute"));

    // Then - Should have no errors since conditional validations didn't execute
    assertThat(noConditionsValidator.isValid()).isTrue();
    assertThat(noConditionsValidator.getErrors()).isEmpty();
  }

  @Test
  void allInheritedValidationMethodsReturnBatchValidatorForFluentChaining() {
    // Given - Test all validation method categories return correct type
    String validString = "test";
    Integer validNumber = 5;
    List<String> validList = List.of("a", "b");

    // When & Then - Test fluent chaining returns BatchValidator instances
    BatchValidator result =
        ValidCheck.check()
            // Test assertion methods return BatchValidator
            .assertTrue(true, "condition")
            .assertFalse(false, "condition")

            // Test null methods return BatchValidator
            .notNull(validString, "string")

            // Test range methods return BatchValidator
            .inRange(validNumber, 1, 10, "number")

            // Test string methods return BatchValidator
            .notEmpty(validString, "string")
            .notBlank(validString, "string")
            .hasLength(validString, 1, 10, "string")

            // Test collection methods return BatchValidator
            .notEmpty(validList, "list")
            .hasSize(validList, 1, 5, "list")

            // Test numeric methods return BatchValidator
            .isPositive(validNumber, "number")

            // Test pattern methods return BatchValidator
            .matches(validString, "^[a-z]+$", "string");

    // Then - Final result should be BatchValidator
    assertThat(result).isInstanceOf(BatchValidator.class);
    assertThat(result.isValid()).isTrue();

    // When - Test with failing validations to ensure chaining works with errors too
    BatchValidator failingResult =
        ValidCheck.check()
            .assertTrue(false, "assertion failed")
            .notNull(null, "null value")
            .isNegative(validNumber, "should be negative");

    // Then - Should still return BatchValidator and collect all errors
    assertThat(failingResult).isInstanceOf(BatchValidator.class);
    assertThat(failingResult.getErrors()).hasSize(3);
  }

  @Test
  void parameterlessMethodsCoverMissingBatchValidatorOverloads() {
    // Given - Values for testing parameter-less overloads in batch mode
    String nullValue = null;
    List<String> nullList = null;
    Integer nullNumber = null;
    Integer outOfRange = 100;
    List<String> emptyList = List.of();
    Map<String, String> emptyMap = Map.of();
    String blankString = "   ";
    String longString = "a".repeat(200);
    List<String> smallList = List.of("a");
    Integer negativeNumber = -5;
    Integer positiveNumber = 5;
    String invalidPattern = "ABC123";

    // When - Use BatchValidator parameter-less methods
    BatchValidator validator =
        ValidCheck.check()
            .notNull(nullValue)
            .inRange(outOfRange, 1, 50)
            .notEmpty(nullValue)
            .notEmpty(emptyList)
            .notEmpty(emptyMap)
            .notBlank(blankString)
            .hasLength(longString, 1, 100)
            .hasSize(smallList, 2, 5)
            .hasSize(emptyMap, 2, 5)
            .isPositive(negativeNumber)
            .isNegative(-negativeNumber)
            .matches(invalidPattern, "^[a-z]+$")
            .matches(invalidPattern, Pattern.compile("^[a-z]+$"))

            // Test new conditional (nullOr) methods - all with null values which should pass
            .nullOrNotEmpty(nullValue)
            .nullOrNotEmpty(nullList) // Collection version
            .nullOrNotEmpty((Map<String, String>) null) // Map version
            .nullOrNotBlank(nullValue)
            .nullOrHasLength(nullValue, 1, 10)
            .nullOrHasSize(nullList, 1, 10)
            .nullOrHasSize((Map<String, String>) null, 1, 10)
            .nullOrIsPositive(nullNumber)
            .nullOrIsNegative(nullNumber)
            .nullOrMatches(nullValue, "^[a-z]+$")
            .nullOrMatches(nullValue, Pattern.compile("^[a-z]+$"))
            .nullOrInRange(nullNumber, 1, 10)
            .nullOrIsNonNegative(nullNumber)
            .nullOrIsNonPositive(nullNumber)
            .nullOrMin(nullNumber, 1)
            .nullOrMax(nullNumber, 10)

            // Test sign validation methods with failing values
            .isNonNegative(negativeNumber) // Should fail: -5 is not >= 0
            .isNonPositive(positiveNumber) // Should fail: 5 is not <= 0

            // Test single-bound methods with failing values
            .min(negativeNumber, 0) // Should fail: -5 is not >= 0
            .max(outOfRange, 50); // Should fail: 100 is not <= 50

    // Then - Should collect all errors from parameter-less methods
    assertThat(validator.getErrors())
        .hasSize(17)
        .containsOnly(
            new ValidationError(null, "parameter must not be null"),
            new ValidationError(null, "parameter must be between 1 and 50"),
            new ValidationError(null, "parameter must not be null or empty"),
            new ValidationError(null, "parameter must not be null or empty"),
            new ValidationError(null, "parameter must not be null or empty"),
            new ValidationError(null, "parameter must not be blank"),
            new ValidationError(null, "parameter must have length between 1 and 100"),
            new ValidationError(null, "parameter must have size between 2 and 5"),
            new ValidationError(null, "parameter must have size between 2 and 5"),
            new ValidationError(null, "parameter must be positive"),
            new ValidationError(null, "parameter must be negative"),
            new ValidationError(null, "parameter must match pattern '^[a-z]+$'"),
            new ValidationError(null, "parameter must match pattern '^[a-z]+$'"),
            new ValidationError(null, "parameter must be non-negative"),
            new ValidationError(null, "parameter must be non-positive"),
            new ValidationError(null, "parameter must be at least 0"),
            new ValidationError(null, "parameter must be at most 50"));
    assertThat(validator.isValid()).isFalse();

    // When & Then - Validate should throw with all collected errors
    assertThatThrownBy(validator::validate).isInstanceOf(ValidationException.class);
  }

  @Test
  void nullOrNotEmptyMethodsCoverAllOverloads() {
    // Given - Test data for different overloads
    List<String> nullList = null;
    Map<String, String> nullMap = null;

    // When - Use all nullOrNotEmpty overloads with named parameters
    BatchValidator validator =
        ValidCheck.check()
            .nullOrNotEmpty(nullList, "testList")
            .nullOrNotEmpty(nullList, () -> "custom list message")
            .nullOrNotEmpty(nullMap, "testMap")
            .nullOrNotEmpty(nullMap, () -> "custom map message");

    // Then - All should pass (null values are allowed)
    assertThat(validator.isValid()).isTrue();
    assertThat(validator.getErrors()).isEmpty();
  }

  @Test
  void batchValidatorWithSupplierMessages() {
    // Given
    BatchValidator validator = ValidCheck.check();

    // When - Add violations with supplier messages
    validator
        .notNull(null, () -> "First error")
        .inRange(15, 1, 10, () -> "Second error")
        .notEmpty("", () -> "Third error");

    List<ValidationError> errors = validator.getErrors();

    // Then
    assertThat(errors).hasSize(3);
    assertThat(errors.get(0).message()).isEqualTo("First error");
    assertThat(errors.get(1).message()).isEqualTo("Second error");
    assertThat(errors.get(2).message()).isEqualTo("Third error");
  }

  @Test
  void supplierOverloadsForBatchValidation() {
    // Given
    BatchValidator validator = ValidCheck.check();

    // When - Test all uncovered Supplier overloads
    validator
        .hasLength("hi", 5, 10, () -> "Length error")
        .hasSize(List.of("a"), 5, 10, () -> "Collection size error")
        .hasSize(Map.of("k", "v"), 5, 10, () -> "Map size error")
        .nullOrInRange(5, 10, 20, () -> "Range error")
        .nullOrHasLength("hi", 5, 10, () -> "Length error")
        .nullOrHasSize(List.of("a"), 5, 10, () -> "Collection size error")
        .nullOrHasSize(Map.of("k", "v"), 5, 10, () -> "Map size error")
        .matches("abc", "\\d+", () -> "Pattern error")
        .matches("abc", Pattern.compile("\\d+"), () -> "Pattern error")
        .nullOrMatches("abc", "\\d+", () -> "Pattern error")
        .nullOrMatches("abc", Pattern.compile("\\d+"), () -> "Pattern error")
        .min(5, 10, () -> "Min error")
        .max(5, 3, () -> "Max error")
        .nullOrMin(5, 10, () -> "Min error")
        .nullOrMax(5, 3, () -> "Max error")
        .assertFalse(true, () -> "Assert false error")
        .notEmpty(List.of(), () -> "Empty collection error")
        .notEmpty(Map.of(), () -> "Empty map error")
        .notBlank("   ", () -> "Blank error")
        .isPositive(-5, () -> "Positive error")
        .isNegative(5, () -> "Negative error")
        .nullOrNotEmpty("", () -> "Not empty error")
        .nullOrNotBlank("   ", () -> "Not blank error")
        .nullOrIsPositive(-5, () -> "Positive error")
        .nullOrIsNegative(5, () -> "Negative error")
        .isNonNegative(-5, () -> "Non-negative error")
        .isNonPositive(5, () -> "Non-positive error")
        .nullOrIsNonNegative(-5, () -> "Non-negative error")
        .nullOrIsNonPositive(5, () -> "Non-positive error");

    // Then
    assertThat(validator.getErrors()).hasSize(29);
  }

  @Test
  void isNullMethodsForBatchValidation() {
    // Given
    BatchValidator validator = ValidCheck.check();
    String value = "not null";

    // When - Test isNull variants
    validator.isNull(value).isNull(value, "field").isNull(value, () -> "Must be null");

    // Then
    assertThat(validator.getErrors()).hasSize(3);
  }

  @Test
  void includeWithPathPlacesErrorsUnderIt() {
    var address = ValidCheck.check().notBlank("", "city").assertTrue(false, "is incomplete");

    var validator = ValidCheck.check().notNull(null, "name").include("address", address);

    assertThat(validator.getErrors())
        .containsExactly(
            new ValidationError("name", "must not be null"),
            new ValidationError("address.city", "must not be blank"),
            new ValidationError("address", "is incomplete"));
    assertThat(address.getErrors().get(0).field()).isEqualTo("city");
  }

  @Test
  void includeWithPathReplacesParameterInUnnamedChecks() {
    var unnamed =
        ValidCheck.check()
            .notNull(null)
            .hasLength("abc", 5, 20)
            .assertTrue(false, "parameters are incomplete");

    var validator = ValidCheck.check().include("address", unnamed).include("", unnamed);

    assertThat(validator.getErrors())
        .containsExactly(
            new ValidationError("address", "must not be null"),
            new ValidationError("address", "must have length between 5 and 20"),
            new ValidationError("address", "parameters are incomplete"),
            new ValidationError(null, "parameter must not be null"),
            new ValidationError(null, "parameter must have length between 5 and 20"),
            new ValidationError(null, "parameters are incomplete"));
  }

  @Test
  void getErrorsReturnsUnmodifiableCopy() {
    var validator = ValidCheck.check().notNull(null, "name");
    var errors = validator.getErrors();
    validator.notNull(null, "email");

    assertThat(errors).hasSize(1);
    assertThatThrownBy(errors::clear).isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(validator::validate).isInstanceOf(ValidationException.class);
  }

  @Test
  void exceptionFactoryReceivesUnmodifiableCopy() {
    var received = new ArrayList<List<ValidationError>>();
    var validator =
        ValidCheck.checkWith(
            errors -> {
              received.add(errors);
              return new IllegalArgumentException();
            });
    validator.notNull(null, "name");
    assertThatThrownBy(validator::validate).isInstanceOf(IllegalArgumentException.class);
    validator.notNull(null, "email");

    var errors = received.get(0);
    assertThat(errors).containsExactly(new ValidationError("name", "must not be null"));
    assertThatThrownBy(errors::clear).isInstanceOf(UnsupportedOperationException.class);
  }
}
