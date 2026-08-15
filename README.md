# Library

**Library by PLAYCITY BLOCK**

[한국어](README.ko.md) · [Changelog](CHANGELOG.md) · [Modrinth submission notes](MODRINTH.md)

Written books are easy to lose, duplicate, or scatter across player inventories and containers.
Library preserves their text in the server's database instead of relying on one physical item. The
book in a player's hand becomes a copy of a durable record.

Every published book gets an ISBN such as `LIB-000001`. From that point the book can be searched by
title, author, or category; reopened by anyone who has the number; reissued as a fresh copy when the
original is destroyed; and revised without erasing the earlier text, because each revision is stored
as its own version. Every copy issued through Library is rendered from the database at that moment,
and editing an item never changes the stored record.

For the operator, Library turns a decorative library build into a working one. You stand inside a
building and register it; Library reads the enclosed interior and follows doors into the rooms
behind them, so the region matches the walls you actually built instead of a rectangle you had to
guess. You then decide which books that library holds, and bind individual books to lecterns.
Players walking in get an action bar with the library's name and its holding count, and a right
click on an empty lectern opens the catalogue.

Library is a server-side Paper plugin. Players install nothing. It runs on SQLite out of the box
with no database server, and can be moved to MariaDB or PostgreSQL later through a verified,
checksummed migration.

## Requirements and compatibility

| Item | Value |
|---|---|
| Server | Paper 26.2 build 112 |
| Minecraft | 26.2 |
| Java | 25 |
| Client | Nothing to install |
| Default storage | SQLite, no external database server |
| Optional storage | MariaDB, PostgreSQL |

Library 0.3.5 is built and verified against exactly this baseline. Other Paper builds, other
Minecraft versions, and other server implementations are untested.

## Installation

1. Run Paper 26.2 build 112 on Java 25.
2. Copy `Library-0.3.5.jar` into the server's `plugins` directory.
3. Start the server normally.
4. Read `plugins/Library/config.yml`, which is written on first start.

Do not use `/reload` or a plugin hot-reloader. Library opens its database pool and registers its
listeners during startup; stop and start the server instead.

Paper resolves MariaDB Connector/J 3.5.2 as a separate runtime library declared in the plugin
descriptor. It is not inside the plugin JAR. A first start on a machine without that artifact in
Paper's library cache needs outbound HTTPS access to a Maven Central-compatible repository. Later
starts can use the cache.

## Quick start

About five minutes, using the default SQLite storage.

**1. Confirm the plugin is up.** As an operator:

```text
/lib storage status
```

It should report `sqlite` and a write lock of `false`.

**2. Publish a book.** Write something in a book and quill, keep it in your main hand, and run:

```text
/lib publish Chronicle history
```

Library replies with the ISBN. Titles and categories are single words — see
[Known limitations](#known-limitations).

**3. Read it back.**

```text
/lib info LIB-000001
/lib search Chronicle
/lib reissue LIB-000001
```

`reissue` puts a fresh, database-rendered copy in your inventory.

**4. Register the building you are standing in.**

```text
/lib region define TownLibrary building
```

Stand inside the enclosed room. Library replies with the cell, space, and portal counts it found.

**5. Give the library a collection and a lectern.**

```text
/lib holding add LIB-000001
```

Place a lectern inside the region, look at it from within six blocks, and run:

```text
/lib place set LIB-000001
```

Right-click that lectern to open the book. Right-click a different, empty lectern inside the region
to open the catalogue instead.

## Core workflows

### Publishing and revising

`/lib publish` reads the pages out of the book in your main hand, stores them as version 1, and
assigns the next ISBN. The physical book in your hand is not consumed or modified; the stored record
is what matters from then on.

`/lib revise <ISBN>` adds a new version from the book you are holding. Earlier versions stay in the
database. Only the book's author can revise it, unless the sender holds `library.admin`. New copies
render the current version; the version number is shown in the item's lore.

`/lib author <ISBN> <player|UUID> [display name]` reassigns authorship — useful when a book was
published on someone else's behalf. It changes the stored author UUID and display name; it does not
change the ISBN or the creation time.

### Reading

`/lib browse` opens an inventory catalogue. Inside a registered library it shows that library's
holdings; elsewhere it shows every published book. The bookshelf icon cycles the category filter on
left click and clears it on right click; the arrows page through results. Clicking a book opens it.

`/lib recent` lists the last five distinct books you opened, and `/lib continue` reopens the most
recent one. `/lib top [days]` ranks the ten most-read published books, over the given number of days
or over all time when the argument is omitted.

Every successful lectern or catalogue open, `/lib continue`, and `/lib reissue` is recorded in the
read log, which is what `/lib top` and `/lib recent` are built from.

### Regions

Library recognises two region shapes.

`building` is the default. Library takes the air block you are standing in as a seed, floods the
connected interior air, and then treats every door, trapdoor, and fence gate on that boundary as a
portal into a further space, recursively. The result is the union of all discovered spaces — the
room you started in plus the rooms behind its doors — so membership follows your walls rather than a
bounding box. No semantic labels such as "room" or "corridor" are assigned. Anything open to the sky
is classified as outside and excluded, and the door leading to it is recorded as an exterior portal.

```text
/lib region define <library> building
/lib region rescan <library>
```

Run `rescan` from inside the same world after you change the structure. A `define` that reuses an
existing name behaves the same way. If a scan does not complete, Library says why and **keeps the
previous region and its interior mask** — a failed rescan never shrinks or invalidates a working
library.

`box` is the fallback: a fixed cuboid of ±16 blocks horizontally and ±8 blocks vertically around
your position.

```text
/lib region define <library> box
/lib region list
/lib region remove <library>
```

Interior masks are rebuilt on start, one building per tick, and only for buildings whose seed chunk
is loaded. A building whose chunks were not loaded at startup falls back to its stored bounding box
until a player walks into it, at which point Library retries the scan once and then waits 30 seconds
before retrying again.

### Holdings and lecterns

A holding is the logical statement "this library owns this book". One book can be held by several
libraries at once. Holdings drive the catalogue and the entry notice's count.

```text
/lib holding add <ISBN> [library]
/lib holding remove <ISBN> [library]
/lib holding list [library]
```

The library name may be omitted while you stand inside a registered region. Removing a region also
removes its holdings.

A lectern binding is the physical statement "this lectern serves this book". Look at a lectern
within six blocks:

```text
/lib place set <ISBN>
/lib place clear
```

`/lib shelf set|clear` remains as a compatibility alias. A bound lectern replaces the vanilla
lectern interaction and opens the stored book. An unbound, empty lectern inside a registered region
opens the catalogue, unless `experience.empty-lectern-opens-browse` is disabled.

### Takeout policy

Each book carries a takeout policy. `ALLOW` behaves like an ordinary item. `READ_ONLY` means the
copy is for reading inside the library: a periodic scan removes `READ_ONLY` Library books from the
inventory of any online player who is outside every registered region, and tells them why.

```text
/lib takeout <ISBN> allow
/lib takeout <ISBN> readonly
```

The author of a book or a holder of `library.admin` may change its policy. New books use
`takeout.default-policy` from the config. The scan interval is `takeout.scan-interval-ticks`.

### Withdrawing a book

`/lib disable <ISBN>` takes a book out of circulation: it stops appearing in search, the catalogue,
and rankings, and it can no longer be reissued or opened from a lectern. Existing copies in
inventories are not deleted. `/lib enable <ISBN>` restores it. Both actions, along with takeout and
author changes and holding edits, are written to the administrative log with the acting sender's
name.

## Commands and permissions

All subcommands live under `/library`, aliased `/lib`.

### Player commands

| Command | Permission | Notes |
|---|---|---|
| `/lib publish <title> [category]` | `library.publish` | Player only. Requires a book in the main hand. |
| `/lib revise <ISBN>` | `library.publish` | Player only. Author, or `library.admin`. |
| `/lib reissue <ISBN>` | — | Player only. Not permission-checked in 0.3.5. |
| `/lib info <ISBN>` | — | Not permission-checked in 0.3.5. |
| `/lib search <keyword>` | — | Not permission-checked in 0.3.5. Ten results. |
| `/lib browse` | `library.read` | Player only. |
| `/lib recent` | `library.read` | Player only. Five results. |
| `/lib continue` | `library.read` | Player only. |
| `/lib top [days]` | `library.read` | Ten results. Omit `days` for all time. |
| `/lib takeout <ISBN> <allow\|readonly>` | Author, or `library.admin` | — |

### Operator commands

| Command | Permission | Notes |
|---|---|---|
| `/lib region define <library> [building\|box]` | `library.admin` | Player only. `building` is the default. |
| `/lib region rescan <library>` | `library.admin` | Player only. Same world as the region. |
| `/lib region list` | `library.admin` | — |
| `/lib region remove <library>` | `library.admin` | Also removes that library's holdings. |
| `/lib holding add\|remove <ISBN> [library]` | `library.admin` | Library may be omitted inside a region. |
| `/lib holding list [library]` | `library.admin` | — |
| `/lib place set <ISBN>` / `/lib place clear` | `library.admin` | Player only. Lectern within six blocks. Alias: `/lib shelf`. |
| `/lib author <ISBN> <player\|UUID> [name]` | `library.admin` | Online name or UUID. |
| `/lib disable <ISBN>` / `/lib enable <ISBN>` | `library.admin` | — |
| `/lib storage status` | `library.admin` | Also the bare `/lib storage`. |
| `/lib storage migrate <sqlite\|mariadb\|postgresql> [--force]` | `library.admin` | See [Storage migration](#storage-migration). |
| `/lib reload` | `library.admin` | Re-reads `config.yml`. Does not rebuild the storage connection. |

### Permission defaults

| Permission | Default | Grants |
|---|---|---|
| `library.read` | Everyone | Browse, recent, continue, rankings, lectern reading |
| `library.publish` | Everyone | Publishing and revising |
| `library.admin` | Operators | Regions, holdings, lecterns, book status, authorship, storage, reload |

`/lib reload` re-reads `config.yml`, restarts the takeout scanner on the new interval, and reloads
regions and lectern bindings from storage. It does **not** reopen the database. Changing
`storage.method`, or any `storage.*` connection setting, takes effect only after a server restart.

## Configuration

`plugins/Library/config.yml` is created on first start.

### Storage

| Key | Default | Meaning |
|---|---|---|
| `storage.method` | `sqlite` | `sqlite`, `mariadb`, or `postgresql` |
| `storage.sqlite.file` | `library.db` | Relative paths resolve against `plugins/Library` |
| `storage.sqlite.busy-timeout-ms` | `5000` | Minimum 1000 |
| `storage.mariadb.host` / `.port` / `.database` / `.user` / `.password` | `localhost` / `3306` / `library` / `library` / `changeme` | Connection target |
| `storage.mariadb.pool-size` / `.connection-timeout-ms` / `.use-ssl` | `10` / `10000` / `false` | Pool and transport |
| `storage.postgresql.*` | Same shape, port `5432` | Connection target, pool, and transport |

### Books, regions, and experience

| Key | Default | Meaning |
|---|---|---|
| `publish.default-category` | `general` | Category when none is given |
| `publish.max-title-length` | `32` | Rejects longer titles |
| `publish.per-author-limit` | `0` | Read but not enforced in 0.3.5 |
| `takeout.default-policy` | `ALLOW` | `ALLOW` or `READ_ONLY` for newly published books |
| `takeout.scan-interval-ticks` | `40` | Minimum 20. 20 ticks is one second |
| `region.use-worldguard` | `false` | Read but not acted on in 0.3.5 |
| `region.building.max-volume` | `20000` | Total interior air cells across all discovered spaces |
| `region.building.max-chunks` | `64` | Chunks a scan may touch. Chunks are never force-loaded |
| `region.building.max-height` | `128` | Vertical span a single space may cover |
| `region.building.max-spaces` | `128` | Spaces one hierarchy may contain |
| `isbn.prefix` | `LIB-` | ISBN prefix |
| `isbn.pad-width` | `6` | Zero-padding width |
| `experience.enabled` | `true` | Master switch for the visit experience |
| `experience.entry-notice.enabled` | `true` | Action bar on entering a library |
| `experience.entry-notice.cooldown-seconds` | `300` | `0` shows it every time |
| `experience.empty-lectern-opens-browse` | `true` | Empty lectern inside a region opens the catalogue |
| `web.enabled` | `false` | Reserved. See below |
| `web.port` | `8085` | Reserved. See below |

Changing `isbn.prefix` or `isbn.pad-width` affects only ISBNs issued afterwards. Existing ISBNs are
stored as text and are not rewritten.

The `web` section is reserved for future work. Library 0.3.5 contains no web server; setting
`web.enabled: true` only writes a log line saying the feature is not implemented.

## Data and network behaviour

### What Library stores

Whichever storage backend is selected, Library persists:

| Data | Detail |
|---|---|
| Books | ISBN, title, author UUID, author display name, category, current version, takeout policy, status, created and updated timestamps |
| Pages | Every version's page text, the editor's UUID, and the edit timestamp |
| Regions | Name, world, bounding box, region type, scan seed coordinates, default takeout |
| Holdings | Library name, ISBN, acquisition timestamp |
| Lectern placements | World, block coordinates, ISBN |
| Read log | ISBN, reader UUID, library name, timestamp |
| Administrative log | Action, ISBN, actor name, source, detail, timestamp |
| ISBN state | The next sequence value |

Issued book items carry three persistent-data-container entries under the `library` namespace:
`isbn`, `version`, and `takeout`. Library-controlled issue and open paths render the book from the
database. Opening a physical written-book item through vanilla Minecraft still displays that
item's current pages; Library does not intercept that interaction or cryptographically authenticate
the item. Altering a copy does not alter the database.

### Network behaviour

- With `sqlite`, Library makes no outbound network connection. Data stays in
  `plugins/Library/library.db`.
- With `mariadb` or `postgresql`, Library connects only to the host, port, and database the operator
  configured, using the configured credentials. Everything in the table above is then stored on that
  server — including book text and player UUIDs and names. Treat it as personal data: use a
  dedicated account with the narrowest workable privileges, enable `use-ssl` where the server
  supports it, and keep production credentials out of version control.
- Paper may make one outbound HTTPS request per artifact to a Maven Central-compatible repository to
  resolve MariaDB Connector/J 3.5.2 on first start. This is Paper's library mechanism, not a
  Library-specific channel.
- Library 0.3.5 has no public web API, no telemetry, no advertising, and no automatic analytics.

## Upgrades and storage migration

### Backups are yours to take

Library does not create backups and has no backup command. Before an upgrade or a migration, stop
the server normally and take a backup with the method that fits the storage:

- SQLite — copy `plugins/Library/library.db`, together with any `-wal` and `-shm` sidecar files,
  from the stopped server, or use `sqlite3 .backup`.
- MariaDB or PostgreSQL — use that server's own dump or snapshot tooling.

Copying a live SQLite file out from under a running server is not a backup.

### Upgrading the plugin

Stop the server, replace the JAR, start the server. Library applies its schema on start; existing
data is kept. Do not use `/reload` or a hot-reloader for this.

### Storage migration

`/lib storage status` reports three things and nothing else: the storage that is actually active,
the storage named in `config.yml`, and whether writes are currently locked. It is a status readout,
not a query tool or a database browser.

To move data between backends, fill in the target's `storage.*` block first — leave `storage.method`
alone, the migration sets it — and then run:

```text
/lib storage migrate <sqlite|mariadb|postgresql> [--force]
```

Library then:

1. locks writes on the current storage, leaving reads working;
2. exports a full snapshot — books, every version's pages, regions, holdings, lectern placements,
   read logs, administrative logs, and the next ISBN value;
3. creates the target schema and imports the snapshot in a single transaction;
4. re-exports from the target and compares both the record summary and a normalised SHA-256 digest
   against the source;
5. updates `storage.method` in `config.yml` **only** if that comparison matches;
6. keeps writes locked until you restart the server normally.

If any step fails, the target transaction rolls back, the source's write lock is released, and
`storage.method` is unchanged. The failure message names the cause.

By default the migration refuses a target that already holds data. `--force` clears the target's
Library tables and replaces them with the snapshot. Only use it when you intend to discard whatever
is in the target.

Four things are deliberately separate here, and it is worth keeping them apart:

| Concept | What it is |
|---|---|
| Status | `/lib storage status` — a three-line readout of active storage, configured storage, and lock state |
| Backup | Your responsibility, taken from a stopped server, before anything else |
| Migration | The verified copy-and-switch above |
| Write lock | Held from the start of a migration until a normal restart; released instead if the migration fails |

While the lock is held, only `/lib reissue`, `info`, `search`, `browse`, `recent`, `continue`, `top`,
and `storage` respond; every other subcommand is refused with a message. Read logging is skipped
during this window, so opens made between a successful migration and the restart are not counted.

If an external application writes to the source database directly, put it in maintenance mode for
the duration of the migration.

## Known limitations

**Command parsing.** Bukkit splits arguments on whitespace, and this plugin does not recombine
quoted values. Publication titles and categories, library names, and `/lib author` display-name
overrides must each be one word. `/lib search` is the exception — it joins the remaining arguments.

**Physical copies.** Library's persistent item tags are identifiers, not cryptographic signatures.
Library-controlled commands, catalogues, and lecterns render current database content, but opening
an inventory copy through vanilla Minecraft displays the pages currently stored on that item. Use
Library's own reading paths when you need the current stored version.

**Permission gaps.** `/lib reissue`, `/lib info`, and `/lib search` do not check `library.read` in
0.3.5. Anyone who can run commands can look up and reissue any published book by ISBN.

**Building scanner.** The scanner needs an enclosed interior. Specifically:

- An open window, a doorless opening, or any other gap that reaches sky-exposed air makes the space
  read as open to the outside; that branch is excluded and the boundary is recorded as an exterior
  portal.
- A sealed space with no door, trapdoor, or fence gate connecting it to the hierarchy cannot be
  discovered — there is no portal to follow into it.
- Doors and fence gates are followed horizontally, trapdoors vertically. Other openings are not
  portals.
- Scans stop at the configured limits — `max-volume`, `max-chunks`, `max-height`, `max-spaces` — and
  at a fixed bounding-volume ceiling of 4,000,000 blocks.
- Chunks are never force-loaded. A scan that reaches an unloaded chunk reports itself incomplete.
- Any incomplete scan leaves the previous valid region and mask in place rather than replacing them.
- Before a building's first successful scan, membership falls back to the stored bounding box, which
  is wider than the real interior.

**Region matching.** A location resolves to the first registered region that contains it;
overlapping regions are not disambiguated. Names are matched case-insensitively.

**Takeout enforcement.** `READ_ONLY` recovery is a periodic scan, not an instant event. A player can
carry such a book outside for up to one scan interval. When the scan fires, the matching items are
deleted from the inventory, not returned to storage. Books resting in chests, item frames, or other
containers are not scanned.

**Config keys that are read but not acted on.** `publish.per-author-limit` does not limit anything,
`region.use-worldguard` enables no WorldGuard integration, and `web.enabled` starts no server.

**Offline first start.** Because MariaDB Connector/J is resolved by Paper rather than bundled, a
first start with no repository access and no Paper library cache is not supported.

**Storage.** SQLite uses a single pooled connection. Do not open the same `library.db` from another
process or over a network share; move to MariaDB or PostgreSQL if several processes need the data.

## Troubleshooting

**Library disables itself during startup.** The server log shows a storage initialisation failure.
Check the `storage.*` block for the selected method — host, port, database, user, password — and
that the database is reachable and the account can create tables. Library disables itself rather
than run without storage.

**First start cannot find the MariaDB driver.** Paper could not resolve MariaDB Connector/J 3.5.2.
Give the server outbound HTTPS access to a Maven Central-compatible repository and restart, or place
the artifact in Paper's library cache beforehand.

**A write command replies that writes are locked.** A migration ran and the server has not been
restarted. Restart it normally. If the migration failed instead, the lock is already released and
the failure message names the cause.

**Storage changes in `config.yml` have no effect.** Storage is opened at startup only. Restart the
server; `/lib reload` will not switch backends.

**A region does not match the building.** Run `/lib region rescan <library>` from inside it, in the
correct world, and read the reply — it names the reason the scan stopped. Check for sky-exposed
openings first, then the `region.building.*` limits. Right after a restart, buildings whose chunks
are not loaded use their bounding box until someone walks in.

**A lectern opens the vanilla screen instead of a book.** No ISBN is bound to it. Look at it from
within six blocks and run `/lib place set <ISBN>`.

**Right-clicking an empty lectern does not open the catalogue.** It only works inside a registered
region, with `experience.enabled` and `experience.empty-lectern-opens-browse` both true, an actually
empty lectern, and `library.read`.

**No action bar on entering a library.** Check `experience.enabled` and
`experience.entry-notice.enabled`, the `cooldown-seconds` window for that player and library, and
that the player has `library.read`.

**A lectern or the catalogue reports that a book cannot be opened.** The ISBN is disabled or no
longer exists. Use `/lib info <ISBN>` to confirm, and `/lib enable <ISBN>` to restore it.

## Building from source

```powershell
.\gradlew.bat clean build --console=plain
```

The verified JAR is written to `build/libs/Library-0.3.5.jar`. The build's `verifyDistribution`
check confirms that Paper/Bukkit classes and MariaDB Connector/J are absent from the archive and
that every required licence notice is packaged.

## Support and license

- Source: <https://github.com/tdbgo/library-minecraft-plugin>
- Issues: <https://github.com/tdbgo/library-minecraft-plugin/issues>
- Changelog: [CHANGELOG.md](CHANGELOG.md)
- Modrinth submission notes: [MODRINTH.md](MODRINTH.md)

Library's original source code and documentation are available under the [MIT License](LICENSE),
copyright PLAYCITY. Bundled and externally loaded components keep their own licenses; see
[Third-Party Notices](THIRD_PARTY_NOTICES.md).
