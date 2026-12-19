# Javelin

Javelin is a desktop HTTP proxy and traffic inspector for **Linux, macOS and Windows**.
Inspired by Charles Proxy, it will help open-source intelligence (OSINT) researchers
inspect traffic they are authorized to capture, organize findings by case and
produce reports that link observations back to their sources.

## Run the desktop workspace

Install JDK 25 and Apache Maven 3.9. Check that `mvn --version` reports Java 25.
From the repository root, run these commands in order.

```sh
mvn verify
mvn javafx:run
```

The first command builds the project and runs unit and integration tests. The
second opens the JavaFX desktop. Drag the dividers to resize panels. Use
**New session** to create an empty session and switch sessions in the list.
Use **Import HAR** to open an HTTP(S) archive in a new session. Select a row
to inspect its request, response and timings. Imports stay in memory for this
run only. Each file can contain up to 10,000 exchanges and occupy up to 8 MiB.
Restart after five imports to free memory and import more files.

The traffic table and inspector show complete URLs and all header values,
including credentials, tokens and cookies. Check the screen before sharing it
or taking screenshots. Javelin omits bodies and does not log, save or replay
imported traffic.

Use **Settings** to toggle the dark theme, session list and inspector.
On normal exit, Javelin saves those three choices locally using Java Preferences.
Panel widths and sessions are not saved.

The tests require a graphical display. On headless Linux with Xvfb installed,
use `xvfb-run -a mvn verify`, as the Linux CI jobs do.

## Inspect authorized HTTP traffic and tunnel HTTPS

1. Choose **Start proxy**. Javelin opens a new session and displays
   `127.0.0.1` with a port assigned by the operating system.
2. Configure your client to use that address as its HTTP proxy. In Firefox,
   use the same HTTP proxy for HTTPS. Update the port each time you start
   the proxy. Javelin leaves system settings unchanged. Other local processes
   can use the listener while it is running, so use a trusted machine.
3. For plain HTTP, select an exchange to see the URL, headers, response status
   and elapsed time. Credentials, tokens and cookies appear in full.
4. For HTTPS, the browser negotiates TLS directly with the destination through
   the tunnel. No certificate installation is required. When the connection
   closes, a **CONNECT** row shows the host, port, tunnel status and duration.
   A browser can reuse one tunnel for many requests. A 200 on that row means
   the tunnel opened. Individual HTTPS requests and responses remain encrypted.
5. Choose **Stop proxy** and remove the proxy setting from your client. Stopping
   closes active connections. Starting again creates another session.

The proxy accepts absolute HTTP URLs without user information or fragments
and CONNECT targets with an explicit host and port. It forwards one plain
HTTP request per connection. HTTP upgrades and plain HTTP streaming are
unsupported. Each plain HTTP body is buffered up to 2 MiB for forwarding
and excluded from the inspector. Tunnels relay bytes without inspecting the
protocol or restricting the destination port.

The proxy allows 16 concurrent connections. Plain HTTP exchanges and tunnel
setup have a 30-second deadline. Established tunnels close after two minutes
of inactivity. Capture stops after 1,000 displayed live exchanges across
sessions. Restart Javelin to capture more. Live traffic stays in memory.
The proxy never saves, logs or replays captured traffic.

## Start here for a new session

1. Read [AGENTS.md](AGENTS.md) and its linked standards before making changes.
2. Check the current branch, open issues and pull requests for work in progress.
   Use the roadmap below for direction and the active story for acceptance criteria.
3. Keep this README current when a decision changes or a milestone ships.
   Record implementation details and verification evidence in the related issues and PR.

[Tests](.github/workflows/tests.yml) runs on pull requests into `main` and pushes
to `main`. It runs `mvn verify` on Linux with Temurin 25.
[Release verification](.github/workflows/release-verification.yml) is a manual
check on Linux, macOS and Windows. It requires a Maven project and does not
create installers, tags or releases.

## Technology decisions

**Java 25 LTS, JavaFX and Apache Maven** are the foundation. Java lets the
networking engine and desktop UI share domain types and one toolchain. JavaFX
provides tables, trees and split panes for a traffic inspector. Maven owns
dependency management, compilation and verification through a root `pom.xml`.

The following choices guide implementation. Add dependencies only when needed
and approved under the [Java standards](.ai/standards/java.md).

| Area | Preferred approach |
| --- | --- |
| Desktop | OpenJFX, JavaFX CSS and optional AtlantaFX themes |
| Networking | Netty for asynchronous I/O and JSSE for TLS |
| Storage | SQLite through JDBC for local sessions, indexes and annotations |
| Data and logging | Jackson for JSON, SLF4J with Logback for redacted logs |
| Tests | JUnit 5 (Jupiter), Maven Surefire and Failsafe, optional Mockito |
| Distribution | `jlink` for a bundled runtime and `jpackage` for installers built on each target OS |

## Planned architecture

Start with a **modular monolith**. One desktop process contains the UI and
proxy engine. The boundaries below describe responsibilities. Introduce separate
Maven modules incrementally when there is a concrete benefit.

| Component | Responsibility |
| --- | --- |
| Application | Start and stop services, load settings and coordinate sessions |
| UI | Show a session and domain tree, a filterable traffic table and a request/response inspector |
| Core | Define exchanges, sessions, annotations and case rules independently of JavaFX, Netty and JDBC |
| Proxy | Handle authorized traffic and translate network events into core records |
| Storage | Save and query sessions and case data under explicit retention settings |
| Analysis | Search, compare sessions, identify duplicates and build timelines |
| Export | Produce portable captures and reports with source references and redaction |

### How traffic reaches the inspector

The HAR importer and HTTP proxy produce the same immutable exchanges.
The desktop batches live updates into the session created when capture starts.
Switching sessions leaves the capture destination unchanged.

Keep blocking storage and analysis work off Netty event loops and the JavaFX
Application Thread. Send immutable snapshots to the UI in batches, bound queues
and payload retention, and release network buffers in the networking layer.
See the [architecture standards](.ai/standards/architecture.md).

### Privacy and trust

Plan for local storage, no telemetry by default and a proxy bound to loopback.
Treat captured content as untrusted. Redact sensitive fields in logs and review
exports for credentials and personal data. HTTPS content inspection requires a
separate design decision covering consent, certificate trust and key handling.
It is outside the initial HTTP milestone.

## Proposed roadmap

These labels describe the intended sequence. Release versions and dates remain
subject to human approval.

| Milestone | User-visible outcome |
| --- | --- |
| 0.1.0 | Launch the desktop shell, navigate panels and configure themes and settings. |
| 0.2.0 | Import a HAR file and inspect requests, responses and timings offline. |
| 0.3.0 | Record authorized HTTP traffic through a local proxy in the same inspector. |
| 0.4.0 | Save, reopen, search and filter sessions. |
| 0.5.0 | Organize investigations into cases with bookmarks, notes and tags. |
| 0.6.0 | Export HAR, JSON and CSV data and generate Markdown or HTML reports. |
| 0.7.0 | Compare saved sessions, find duplicates and explore timelines offline. |
| 1.0.0 | Install and run a stable desktop release on Linux, macOS and Windows. |

## Development and verification

See the [testing standards](.ai/standards/testing.md) for Maven and JUnit
conventions. The [feature workflow](.ai/workflows/feature-development.md)
covers story planning, task branches, QA and human review.
