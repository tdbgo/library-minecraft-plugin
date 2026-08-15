# Modrinth submission notes

This file prepares Library for a future Modrinth submission. No Modrinth project has been
created and no file has been uploaded.

Review the current [Modrinth Content Rules](https://modrinth.com/legal/rules) immediately before
submission. Do not reuse saved form answers without checking them against the exact page and JAR.

## Project metadata

| Field | Value |
|---|---|
| Project title | Library |
| Summary | Publish, preserve, search, and reopen written books on Paper servers. |
| Project type | Plugin |
| Environment | Server-side only |
| Supported loader | Paper |
| Verified Minecraft version | 26.2 |
| Required Java version | 25 |
| License | MIT |
| Publisher byline | Library by PLAYCITY BLOCK |
| Source | <https://github.com/tdbgo/library-minecraft-plugin> |
| Issues | <https://github.com/tdbgo/library-minecraft-plugin/issues> |

Do not claim support for another Minecraft version or server implementation without a new build
and runtime test.

## Suggested description

Library preserves written Minecraft books and assigns an ISBN to every published book. Players
can search, browse, read, reissue, and revise books. Operators can define library buildings,
manage holdings, and link books to lecterns.

Library runs only on the server. It supports Paper 26.2 build 112 on Java 25. SQLite works by
default without a separate database server. MariaDB and PostgreSQL are available when an
administrator configures a remote database.

## Dependencies and external behavior

- Paper 26.2 build 112 is required.
- No client-side mod is required.
- Paper automatically resolves MariaDB Connector/J 3.5.2 from a Maven Central-compatible
  repository. The first startup may require outbound HTTPS access. Later startups can use the
  Paper library cache.
- HikariCP, SQLite JDBC, PostgreSQL JDBC, and their recorded transitive components are included in
  the plugin JAR. Their notices are listed in `THIRD_PARTY_NOTICES.md` and packaged in the JAR.
- SQLite stores data in the server's Library data directory by default.
- MariaDB and PostgreSQL modes connect only to the host configured by the server administrator.
  They may store book content, player UUIDs, library metadata, holdings, and read or administrative
  logs on that database server.
- Library 0.3.5 does not provide a public web API, telemetry, advertising, or automatic analytics.

Add every applicable dependency to the Modrinth version's Dependencies section. Recheck whether
an external library has a Modrinth project at submission time. Do not describe an automatically
loaded library as bundled.

## Version metadata

| Field | Value |
|---|---|
| Version name | Library 0.3.5 |
| Version number | 0.3.5 |
| Release channel | Release |
| Primary file | `Library-0.3.5.jar` |
| Additional files | None |
| Loader | Paper |
| Game version | 26.2 only |
| Environment | Server only |

Use the GitHub release JAR without rebuilding it. Compare its SHA-256 with the published checksum
before upload.

## Submission checklist

- Read the current Content Rules and submission form again.
- Confirm the title contains only the project name.
- Confirm the summary is plain text and does not repeat the title.
- Confirm the English description explains purpose, use, requirements, and external connections.
- Confirm project type, environment, loader, game version, Java version, and license.
- Review and answer every current content disclosure field truthfully.
- Declare every applicable dependency in the version Dependencies section.
- Verify that source and issue links are public and correct.
- Upload only the verified GitHub release JAR as the primary file.
- Do not attach the checksum as an additional Modrinth file.
- Compare the uploaded file hash with the GitHub checksum.
- Do not add an icon or gallery image until its authorship and distribution rights are documented.
- Recheck third-party notices and the MariaDB external-library behavior.
- Recheck the final page after submission before making it public.
