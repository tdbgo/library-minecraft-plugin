# Third-Party Notices

Library's original source code and documentation are licensed under the MIT
License in `LICENSE`. That license does not replace or relicense the third-party
components listed below.

## Runtime and packaged components

| Component | Version | Purpose | Included in Library JAR | License and preserved notice |
|---|---:|---|---|---|
| HikariCP | 5.1.0 | JDBC connection pooling | Yes, shaded without relocation | Apache-2.0; `META-INF/licenses/Library/Apache-2.0.txt` |
| SLF4J API | 1.7.36 | HikariCP runtime API | Yes, transitive and shaded without relocation | MIT; `META-INF/licenses/Library/MIT-SLF4J.txt` |
| Xerial SQLite JDBC | 3.49.1.0 | Default SQLite driver and native libraries | Yes, shaded without relocation | Apache-2.0; upstream `META-INF/maven/org.xerial/sqlite-jdbc/LICENSE` plus `META-INF/licenses/Library/Apache-2.0.txt` |
| Zentus SQLite JDBC portions | included by SQLite JDBC 3.49.1.0 | Upstream-derived SQLite JDBC code | Yes, inside SQLite JDBC | BSD-3-Clause; upstream `META-INF/maven/org.xerial/sqlite-jdbc/LICENSE.zentus` plus `META-INF/licenses/Library/BSD-3-Clause-Zentus.txt` |
| SQLite | included by SQLite JDBC 3.49.1.0 | Native SQLite engine | Yes, native binaries inside SQLite JDBC | Public domain; see the SQLite copyright page linked below |
| PostgreSQL JDBC Driver | 42.7.7 | PostgreSQL driver | Yes, shaded without relocation | PostgreSQL/BSD-2-Clause; upstream `META-INF/LICENSE` plus `META-INF/licenses/Library/BSD-2-Clause-pgJDBC.txt` |
| OnGres SCRAM client/common | 3.1, embedded by pgJDBC 42.7.7 | SCRAM authentication | Yes, inside pgJDBC | BSD-2-Clause; upstream `META-INF/licenses/com.ongres.scram/**/LICENSE` entries are retained |
| OnGres SASLprep/Stringprep | 2.2, embedded by pgJDBC 42.7.7 | SCRAM string preparation | Yes, inside pgJDBC | BSD-2-Clause; upstream `META-INF/licenses/com.ongres.stringprep/**/LICENSE` entries are retained |
| Checker Framework qualifiers | 3.49.3 | pgJDBC runtime annotations | Yes, transitive and shaded without relocation | MIT; upstream `META-INF/LICENSE.txt` plus `META-INF/licenses/Library/MIT-Checker-Qual.txt` |
| MariaDB Connector/J | 3.5.2 | Optional MariaDB driver | **No**; Paper resolves it as a separate library from `plugin.yml` | LGPL-2.1-or-later; see the exact upstream tag and license below |

MariaDB Connector/J is deliberately excluded from the Shadow JAR. Paper's
`libraries` mechanism downloads the unmodified Maven artifact and adds it to the
plugin classpath as a separate JAR. This keeps the LGPL component replaceable
and outside the MIT-licensed Library archive. A new server therefore needs
repository access during its first Library startup; a completely offline first
installation is not currently supported.

## Compile, test, and build dependencies

| Component | Version | Scope | Included in Library JAR | License |
|---|---:|---|---|---|
| Paper API | 26.2 build 112 | Compile-only server API | No | Paper's GPL-3.0 terms and per-file notices; see the official repository license |
| JUnit Jupiter | 5.12.2 | Test only | No | EPL-2.0 |
| Shadow Gradle plugin | 8.1.1 | Build only | No | Apache-2.0 |
| Gradle Wrapper / Gradle | 8.10.2 | Vendored build bootstrap and external build tool | No plugin runtime code; wrapper files are in the source repository | Apache-2.0; wrapper JAR license and generated script headers are retained |

Paper API's transitive compile classpath, including Gson and Adventure, is not
copied into the Library JAR. The build verifies that Bukkit/Paper classes and
MariaDB Connector/J classes are absent from the final archive.

## Exact upstream sources

- HikariCP 5.1.0: <https://github.com/brettwooldridge/HikariCP/tree/HikariCP-5.1.0>
- MariaDB Connector/J 3.5.2: <https://github.com/mariadb-corporation/mariadb-connector-j/tree/3.5.2>
- MariaDB Connector/J license: <https://github.com/mariadb-corporation/mariadb-connector-j/blob/3.5.2/LICENSE>
- Xerial SQLite JDBC 3.49.1.0: <https://github.com/xerial/sqlite-jdbc/tree/3.49.1.0>
- SQLite copyright and public-domain statement: <https://www.sqlite.org/copyright.html>
- PostgreSQL JDBC Driver 42.7.7: <https://github.com/pgjdbc/pgjdbc/tree/REL42.7.7>
- SLF4J 1.7.36: <https://github.com/qos-ch/slf4j/tree/v_1.7.36>
- Checker Framework 3.49.3: <https://github.com/typetools/checker-framework/tree/checker-framework-3.49.3>
- Paper: <https://github.com/PaperMC/Paper>
- Paper `plugin.yml` libraries documentation: <https://docs.papermc.io/paper/dev/plugin-yml/#libraries>
- JUnit 5.12.2: <https://github.com/junit-team/junit5/tree/r5.12.2>
- Shadow 8.1.1: <https://github.com/GradleUp/shadow/tree/8.1.1>
- Gradle 8.10.2: <https://github.com/gradle/gradle/tree/v8.10.2>

Before publishing a new binary, compare this inventory with Gradle's resolved
`runtimeClasspath` and inspect the produced JAR. The build's
`verifyDistribution` task enforces the required notice entries and the MariaDB
exclusion.
