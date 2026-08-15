# Library

**Library by PLAYCITY BLOCK**

[한국어](README.ko.md)

Library preserves written Minecraft books and gives each published book an ISBN.
Players can search, read, reissue, and revise books. Server operators can define library
buildings, manage holdings, and connect books to lecterns.

Library 0.3.5 supports **Paper 26.2 build 112** on **Java 25**. It is a server-side plugin.
Players do not install anything on their clients.

## Features

- Publish written books with stable ISBNs such as `LIB-000001`.
- Search by title, author, or category.
- Browse all books or the holdings of the current library.
- Preserve earlier revisions while issuing the latest revision.
- Define library regions and rescan them after a building changes.
- Register one book as a holding of more than one library.
- Open books from linked lecterns.
- Store data in SQLite, MariaDB, or PostgreSQL.

## Install

1. Use Paper 26.2 build 112 with Java 25.
2. Put `Library-0.3.5.jar` in the server's `plugins` directory.
3. Start the server normally.
4. Review `plugins/Library/config.yml` before selecting a remote database.

Do not use `/reload` or a plugin hot-reloader.

Paper resolves MariaDB Connector/J 3.5.2 as a separate runtime library. A new installation
may need outbound HTTPS access to a Maven Central-compatible repository during its first
startup. Paper can use its local library cache on later startups.

SQLite is the default and does not require a separate database server.

## Player commands

Write a book and quill, hold it, and publish it:

```text
/lib publish <title> [category]
```

Titles and categories without spaces are the safest input because Bukkit command parsing does
not provide shell-style quoting.

Common reading commands:

```text
/lib browse
/lib search <query>
/lib info <ISBN>
/lib top [days]
/lib recent
/lib continue
/lib reissue <ISBN>
```

To publish a new revision, hold the new written book and run:

```text
/lib revise <ISBN>
```

## Library administration

Define a building from a point inside it:

```text
/lib region define <library> building
```

Rescan the same library after its structure changes:

```text
/lib region rescan <library>
```

The building scanner starts with the connected interior air space. It recursively follows
doors, trapdoors, and fence gates into enclosed internal spaces. It does not assign semantic
labels such as room or corridor.

Open windows, doorless openings, and completely sealed spaces remain known limitations. A
failed definition or rescan keeps the previous valid region.

Other region commands:

```text
/lib region define <library> box
/lib region list
/lib region remove <library>
```

Manage holdings:

```text
/lib holding add <ISBN> [library]
/lib holding list [library]
/lib holding remove <ISBN> [library]
```

Look at a lectern within six blocks and link a book:

```text
/lib place set <ISBN>
/lib place clear
```

The older `/lib shelf set|clear` form remains available as a compatibility alias.

Administrative book controls:

```text
/lib takeout <ISBN> allow
/lib takeout <ISBN> readonly
/lib disable <ISBN>
/lib enable <ISBN>
/lib author <ISBN> <player>
```

## Storage

Check the active storage method in game:

```text
/lib storage status
```

Set `storage.method` in `plugins/Library/config.yml` to one of:

- `sqlite`: stores data in `plugins/Library/library.db` by default.
- `mariadb`: connects to the administrator-configured MariaDB server.
- `postgresql`: connects to the administrator-configured PostgreSQL server.

Remote database modes can transmit book content, player UUIDs, library metadata, holdings,
and read or administrative logs to the configured database server. Use a dedicated database
account with limited permissions. Never commit a production configuration or password.

Back up both databases before a migration. Configure the target database first, then run:

```text
/lib storage migrate <sqlite|mariadb|postgresql> [--force]
```

Library copies the complete storage snapshot, compares its summary and SHA-256 digest, and changes
`storage.method` only after verification succeeds. Writes remain locked after success until the
server is restarted. `--force` allows replacement of existing data in the target storage.

The `web` configuration section is reserved. Library 0.3.5 does not start a public web API.

## Permissions

| Permission | Default | Purpose |
|---|---|---|
| `library.read` | Everyone | Search, read, and reissue books |
| `library.publish` | Everyone | Publish and revise owned books |
| `library.admin` | Server operators | Manage regions, holdings, lecterns, books, and storage |

## Build

```powershell
.\gradlew.bat clean build --console=plain
```

The verified JAR is written to `build/libs/Library-0.3.5.jar`.

## Links

- Source: <https://github.com/tdbgo/library-minecraft-plugin>
- Issues: <https://github.com/tdbgo/library-minecraft-plugin/issues>
- Modrinth submission notes: [MODRINTH.md](MODRINTH.md)

## License

Library's original source code and documentation are available under the [MIT License](LICENSE).
Bundled and externally loaded components keep their own licenses. See
[Third-Party Notices](THIRD_PARTY_NOTICES.md).
