package io.github.herrcht.iam.exception;

public class AccountBannedException extends RuntimeException {
  public AccountBannedException(String message) {
    super(message);
  }
}
