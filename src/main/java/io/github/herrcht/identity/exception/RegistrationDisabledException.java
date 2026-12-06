package io.github.herrcht.identity.exception;

public class RegistrationDisabledException extends RuntimeException {
  public RegistrationDisabledException(String message) {
    super(message);
  }
}
