# Modrinth submission notes

Preparation only. No Modrinth project has been created and no file has been uploaded. Nothing in
this file should be treated as a completed submission step.

Read the current [Modrinth Content Rules](https://modrinth.com/legal/rules) and the live submission
form immediately before submitting. The rule references below were taken from the version dated
2026-08-13; confirm the date and the section numbers again at submission time rather than trusting
this file. Do not reuse saved form answers without checking them against the exact page and the
exact JAR being uploaded.

## Project metadata

| Field | Value |
|---|---|
| Project title | Library |
| Summary | Publish, preserve, search, and reopen written books on Paper servers. |
| Project type | Plugin |
| Environment | Server-side only |
| Supported loader | Paper |
| Verified Minecraft version | 26.2 only |
| Required Java version | 25 |
| License | MIT |
| Publisher byline | Library by PLAYCITY BLOCK |
| Source | <https://github.com/tdbgo/library-minecraft-plugin> |
| Issues | <https://github.com/tdbgo/library-minecraft-plugin/issues> |

Do not claim support for another Minecraft version, another loader, or another server
implementation without a new build and a runtime test on that target.

## Suggested description

Library preserves written Minecraft books and assigns an ISBN to every published book. Players can
search, browse, read, reissue, and revise books, and earlier revisions are kept rather than
overwritten. Copies issued through the plugin are rendered from the database at that moment, and
altering an item does not alter the stored record.

Operators can register a library building — the plugin reads the enclosed interior and follows
doors into the rooms behind it — then choose which books that library holds and bind individual
books to lecterns.

Library runs on the server only; players install nothing. It supports Paper 26.2 build 112 on Java
25. SQLite works by default with no separate database server. MariaDB and PostgreSQL are available
when an administrator configures a remote database.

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

Upload the verified GitHub release JAR without rebuilding it, and compare its SHA-256 against the
published checksum before upload.

## Dependencies

| Component | Relationship | Declare on Modrinth |
|---|---|---|
| Paper 26.2 build 112 | Required server platform | Loader and game version fields |
| Java 25 | Required runtime | Description and Java version field |
| Client mod | None required | State server-side only |
| MariaDB Connector/J 3.5.2 | Not bundled; resolved by Paper at runtime from the plugin descriptor | Describe as an automatically loaded external library, never as bundled |
| HikariCP, SQLite JDBC, PostgreSQL JDBC and their recorded transitive components | Packaged inside the plugin JAR | Covered by `THIRD_PARTY_NOTICES.md`, which is also packaged in the JAR |

Recheck at submission time whether any of these has its own Modrinth project that should be listed
in the version's Dependencies section.

## Network and data disclosure

State all of the following accurately on the project page and in any disclosure field that asks:

- With the default SQLite storage, the plugin makes no outbound network connection. Data stays in
  the server's Library data directory.
- MariaDB and PostgreSQL modes connect only to the host, port, and database the server
  administrator configures, using the administrator's credentials.
- In those remote modes the following is stored on that database server: book content and every
  stored revision, author and player UUIDs and display names, library regions, holdings, lectern
  placements, read logs, administrative logs, and the next ISBN value. Book text and player UUIDs
  and names should be treated as personal data.
- Paper may make an outbound HTTPS request to a Maven Central-compatible repository on first start
  to resolve MariaDB Connector/J 3.5.2. This is Paper's library mechanism, not a plugin-specific
  channel, and later starts can use Paper's cache. A first start with neither repository access nor
  a populated cache is not supported.
- Library 0.3.5 provides no public web API, no telemetry, no advertising, and no automatic
  analytics.

## Generative-AI rules

Under the Content Rules dated 2026-08-13:

- **Section 6.1** permits generative-AI-assisted text. Enable the `Contains AI-generated content`
  disclosure for this submission. The rule requires it when any element of a project page, such as
  its description or publishing, relies on generative AI.
- **Section 6.2** forbids AI-generated and AI-derived images anywhere on the project page. Do not
  add such an image as an icon, a gallery entry, or an inline image in the description.

Confirm both section numbers and the rules date against the live page before submitting; a rules
revision may renumber or change them.

## Images

No icon and no gallery image are prepared, and none should be added until its authorship and
distribution rights are documented in writing. This applies to any source: commissioned artwork,
licensed stock, screenshots containing third-party builds or resource packs, and — per section 6.2
above — anything generated or derived by generative AI, which is not permitted at all.

## Submission checklist

Treat every line as a fresh check performed at submission time, not as a record of past answers.

- [ ] Read the current Content Rules and the live submission form again, and note their date.
- [ ] Confirm the title contains only the project name.
- [ ] Confirm the summary is plain text and does not repeat the title.
- [ ] Confirm the English description states purpose, use, requirements, and external connections.
- [ ] Confirm project type, environment, loader, game version, Java version, and license.
- [ ] **Review every disclosure field currently present on the form and answer each one truthfully**,
      including any field that did not exist when these notes were written.
- [ ] Enable the `Contains AI-generated content` disclosure as required by section 6.1 above.
- [ ] Confirm no AI-generated or AI-derived image appears anywhere on the project page.
- [ ] Confirm no icon or gallery image is attached unless its rights are documented.
- [ ] Declare every applicable dependency in the version's Dependencies section.
- [ ] Describe MariaDB Connector/J as automatically loaded, not bundled.
- [ ] Recheck `THIRD_PARTY_NOTICES.md` against the JAR actually being uploaded.
- [ ] Verify the source and issue links are public and correct.
- [ ] Upload only the verified GitHub release JAR as the primary file.
- [ ] Compare the uploaded file hash against the GitHub checksum.
- [ ] Do not attach the checksum as an additional Modrinth file.
- [ ] Recheck the finished page before making the project public.
