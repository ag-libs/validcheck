package io.github.aglibs.validcheck;

/**
 * Checks a single item of a collection or a single value of a map. The validator comes first, so
 * validation methods can be used as method references:
 *
 * <pre>{@code
 * ValidCheck.check()
 *     .each(tags, "tags", (v, tag, name) -> v.hasLength(tag, 1, 20, name))
 *     .each(users, "users", BatchValidator::notNull)
 *     .validate();
 * }</pre>
 *
 * @param <T> the type of the item
 * @see BatchValidator#each(java.util.Collection, String, ItemCheck)
 */
@FunctionalInterface
public interface ItemCheck<T> {

  /**
   * Checks one item.
   *
   * @param validator the validator that collects the errors
   * @param item the item to check, may be null
   * @param name the name of the item for error messages, for example {@code tags[2]}
   */
  void check(BatchValidator validator, T item, String name);
}
