package io.github.aglibs.validcheck;

import java.util.List;

/**
 * Exception thrown when validation fails. Contains validation error details.
 *
 * <p>Error messages are meant to be shown to the caller, for example in an API response. The
 * built-in messages never contain the rejected value. When providing your own message, do not
 * include internal details, such as the message of another exception; pass that exception as the
 * cause instead.
 *
 * @since 1.0.0
 * @see ValidCheck
 * @see Validator
 * @see BatchValidator
 */
public class ValidationException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /** Immutable list of all validation errors. */
  private final List<ValidationError> errors;

  /**
   * Constructs a new ValidationException.
   *
   * @param message the detail message combining all validation errors
   * @param errors the list of individual validation errors
   */
  public ValidationException(String message, List<ValidationError> errors) {
    super(message);
    this.errors = List.copyOf(errors);
  }

  /**
   * Constructs a new ValidationException with auto-generated message.
   *
   * @param errors the list of individual validation errors
   */
  public ValidationException(List<ValidationError> errors) {
    this(ValidationError.join(errors), errors);
  }

  /**
   * Constructs a new ValidationException for manual throwing with a cause.
   *
   * <p>This constructor is useful when wrapping other exceptions during manual validation:
   *
   * <pre>{@code
   * try {
   *     // Some operation that might fail
   *     validateBusinessRule(data);
   * } catch (DatabaseException e) {
   *     throw new ValidationException("userId", "user not found in database", e);
   * }
   * }</pre>
   *
   * @param name the name of the field that failed validation
   * @param message the validation error message
   * @param cause the underlying cause of the validation failure
   */
  public ValidationException(String name, String message, Throwable cause) {
    super(new ValidationError(name, message).toString(), cause);
    this.errors = List.of(new ValidationError(name, message));
  }

  /**
   * Constructs a new ValidationException for a single field, for problems found outside of a
   * validator:
   *
   * <pre>{@code
   * throw new ValidationException("email", "is already registered");
   * // 'email' is already registered
   * }</pre>
   *
   * @param name the name of the field that failed validation
   * @param message the validation error message without the field name
   */
  public ValidationException(String name, String message) {
    this(name, message, null);
  }

  /**
   * Constructs a new ValidationException with a cause.
   *
   * @param message the validation error message
   * @param cause the underlying cause of the validation failure
   */
  public ValidationException(String message, Throwable cause) {
    this(null, message, cause);
  }

  /**
   * Constructs a new ValidationException with a message.
   *
   * @param message the validation error message
   */
  public ValidationException(String message) {
    this(null, message, null);
  }

  /**
   * Returns the list of individual validation errors.
   *
   * @return an unmodifiable list of validation errors
   */
  public List<ValidationError> getErrors() {
    return errors;
  }
}
