# Changelog

All notable changes to Library are recorded here. This file starts at 0.3.5, the first public
release; earlier version numbers were never published and have no entry.

## 0.3.5

First public release of Library by PLAYCITY BLOCK.

### Distribution

- MariaDB Connector/J 3.5.2 is no longer packaged inside the plugin JAR. It is declared in the
  plugin descriptor as a Paper `libraries` entry, so Paper resolves it as a separate runtime library
  and the LGPL component stays outside the MIT-licensed archive.
- The plugin JAR now carries the project license, the project notice, the third-party notices
  document, and the individual license texts for its packaged components under `META-INF`.
- The build gained a `verifyDistribution` check, wired into `check`, that fails the build unless the
  plugin's main class is present, MariaDB Connector/J classes are absent, Paper and Bukkit API
  classes are absent, and every required license notice is packaged.
- A descriptor test asserts that the plugin descriptor declares version 0.3.5 and the MariaDB
  Connector/J 3.5.2 external library, and that the license resources are on the classpath.

### Documentation

- The public documentation is now English by default, with a separate Korean guide, and covers
  requirements, installation, a quick start, player and operator workflows, the full command and
  permission set, configuration keys, stored data and network behaviour, upgrade and storage
  migration boundaries, known limitations, and troubleshooting.
- Modrinth submission notes were added as preparation material only.

### Requirements

- Paper 26.2 build 112
- Minecraft 26.2
- Java 25

The plugin runs on the server only; players install nothing on their clients. SQLite is the default
storage and needs no separate database server.

### First start and network behaviour

Because MariaDB Connector/J is resolved by Paper rather than bundled, a first start on a machine
without that artifact in Paper's library cache needs outbound HTTPS access to a Maven Central-
compatible repository. Later starts can use the cache. A first start with neither repository access
nor a populated cache is not supported.

Library 0.3.5 provides no public web API, no telemetry, no advertising, and no automatic analytics.

### Upgrade notes

Do not use `/reload` or a plugin hot-reloader. Stop the server, replace the JAR, and start it again.
Library does not create backups; take one from a normally stopped server, using the method
appropriate to the configured storage, before upgrading or migrating storage.
