# Testing standards

## Application changes

- Use JUnit 5 (Jupiter) with Maven Surefire for unit tests named `*Test.java`. Bind Failsafe to integration-test and verify for integration tests named `*IT.java` when introduced.
- Separate setup, actions and assertion groups with blank lines. Run JavaFX tests with a graphical display or `xvfb-run -a mvn verify` on headless Linux.
- Run `mvn verify` from the reactor root on JDK 25. An approved Maven Wrapper may substitute `./mvnw verify` or `mvnw.cmd verify` on Windows. Focused runs such as `mvn -Dtest=SessionTest test` supplement full verification.
- Respect the workspace boundary for Maven caches, toolchains and downloads. Request a scoped exception if required. Missing build configuration blocks application verification.
- Cover normal behavior, invalid inputs, timeouts, cancellation, resource cleanup and regressions as applicable. Use synthetic data, deterministic clocks and local fixtures. Avoid live external services and fixed sleeps.
- Prefer lightweight fakes. Use Mockito only if approved and useful. Test presentation logic separately from JavaFX controls. Record platform and display requirements for UI checks.
- Report exact commands, test counts, failures, errors, skips and limitations. Investigate unexpected zero-test runs. Never suppress failures.

## Documentation-only changes

- Run `git diff --check` against the relevant base and check referenced paths, commands and consistency across roles and workflows. Include staged changes in review.
- Run the full build when a Maven project exists. Before bootstrap, record Maven verification as inapplicable for documentation alone.
