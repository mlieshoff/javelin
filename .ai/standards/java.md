# Java standards

- Target JDK 25 LTS and compatible OpenJFX artifacts. Use Maven with a root `pom.xml`, compiler release 25 and UTF-8. Pin dependency and plugin versions. Avoid preview features.
- Put production code in `src/main/java`, FXML and CSS in `src/main/resources`, and tests and fixtures under `src/test/java` and `src/test/resources` in each Maven module.
- Use lowercase package names, PascalCase types, camelCase methods and fields, and UPPER_SNAKE_CASE constants.
- Keep JavaFX controllers focused on presentation. Consider virtual threads for blocking tasks and bound concurrent resource use.
- Use try-with-resources for closeable resources. Shut down executors and event loops on exit. Preserve interruption and exception causes.
- Use parameterized logging and redact sensitive fields before logging. Treat captured content as untrusted data.
- Obtain approval before adding dependencies, changing public contracts or altering schemas.
