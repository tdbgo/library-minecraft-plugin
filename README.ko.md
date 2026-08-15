# Library

**Library by PLAYCITY BLOCK**

[English](README.md) · [변경 기록](CHANGELOG.md) · [Modrinth 제출 준비 문서](MODRINTH.md)

마인크래프트에서 글을 쓴 책은 플레이어 인벤토리와 보관함 곳곳에 흩어지거나 잃어버리기 쉽습니다.
Library는 하나의 물리적 아이템에만 의존하지 않고 책 내용을 서버 데이터베이스에 보존합니다. 플레이어
손에 들린 책은 오래 남는 기록의 사본이 됩니다.

발행된 책에는 `LIB-000001` 같은 ISBN이 부여됩니다. 그때부터 제목·저자·카테고리로 검색할 수 있고,
번호만 알면 누구나 다시 펼칠 수 있으며, 원본이 사라져도 새 사본으로 재발급할 수 있습니다. 개정을
해도 이전 글은 지워지지 않습니다. 각 개정판이 별도의 버전으로 보관되기 때문입니다. Library를 통해
발급되는 사본은 그 시점의 데이터베이스 내용으로 만들어지며, 아이템 사본을 바꿔도 저장된 기록은
바뀌지 않습니다.

운영자 입장에서 Library는 장식용 도서관 건물을 실제로 작동하는 도서관으로 바꿉니다. 건물 안에 서서
등록하면 Library가 닫힌 내부 공간을 읽고 문 뒤의 방까지 따라 들어갑니다. 그래서 영역이 어림짐작한
직육면체가 아니라 실제로 지은 벽을 따릅니다. 이후 그 도서관이 어떤 책을 소장할지 정하고, 개별 책을
독서대에 연결합니다. 들어온 플레이어에게는 도서관 이름과 소장 권수가 액션바로 안내되고, 빈 독서대를
우클릭하면 소장 목록이 열립니다.

Library는 서버 측에서만 동작하는 Paper 플러그인입니다. 플레이어가 설치할 것은 없습니다. 별도의 DB
서버 없이 SQLite로 바로 동작하며, 이후 검증과 체크섬을 거치는 마이그레이션으로 MariaDB나
PostgreSQL로 옮길 수 있습니다.

## 요구 사항과 호환성

| 항목 | 값 |
|---|---|
| 서버 | Paper 26.2 build 112 |
| 마인크래프트 | 26.2 |
| Java | 25 |
| 클라이언트 | 설치할 것 없음 |
| 기본 저장소 | SQLite, 외부 DB 서버 불필요 |
| 선택 저장소 | MariaDB, PostgreSQL |

Library 0.3.5는 정확히 이 기준으로 빌드·검증했습니다. 다른 Paper 빌드, 다른 마인크래프트 버전, 다른
서버 구현체는 검증하지 않았습니다.

## 설치

1. Java 25에서 Paper 26.2 build 112를 실행합니다.
2. `Library-0.3.5.jar`를 서버의 `plugins` 폴더에 넣습니다.
3. 서버를 정상적으로 시작합니다.
4. 첫 실행 때 생성되는 `plugins/Library/config.yml`을 확인합니다.

`/reload`나 플러그인 핫리로더는 사용하지 마십시오. Library는 시작 시점에 DB 풀을 열고 리스너를
등록합니다. 서버를 정지했다가 다시 시작하십시오.

MariaDB Connector/J 3.5.2는 플러그인 기술자에 선언된 별도 런타임 라이브러리로 Paper가 불러옵니다.
플러그인 JAR 안에는 들어 있지 않습니다. Paper 라이브러리 캐시에 해당 아티팩트가 없는 서버의 첫
실행에는 Maven Central 호환 저장소로의 아웃바운드 HTTPS 접근이 필요합니다. 이후 실행은 캐시를 쓸 수
있습니다.

## 5분 시작하기

기본 SQLite 저장소 기준입니다.

**1. 플러그인이 올라왔는지 확인합니다.** 운영자 권한으로 실행합니다.

```text
/lib storage status
```

`sqlite`와 쓰기 잠금 `false`가 보여야 합니다.

**2. 책을 발행합니다.** 책과 깃펜에 내용을 쓰고 주손에 든 채로 실행합니다.

```text
/lib publish Chronicle history
```

ISBN이 응답으로 나옵니다. 제목과 카테고리는 한 단어여야 합니다 —
[알려진 한계](#알려진-한계) 참고.

**3. 다시 읽어 봅니다.**

```text
/lib info LIB-000001
/lib search Chronicle
/lib reissue LIB-000001
```

`reissue`는 DB에서 다시 만든 새 사본을 인벤토리에 넣어 줍니다.

**4. 지금 서 있는 건물을 등록합니다.**

```text
/lib region define TownLibrary building
```

닫힌 방 안에 서서 실행합니다. 찾아낸 칸·공간·포털 개수가 응답으로 나옵니다.

**5. 소장 도서와 독서대를 지정합니다.**

```text
/lib holding add LIB-000001
```

영역 안에 독서대를 놓고, 6블록 이내에서 바라본 뒤 실행합니다.

```text
/lib place set LIB-000001
```

그 독서대를 우클릭하면 책이 열립니다. 영역 안의 다른 빈 독서대를 우클릭하면 소장 목록이 열립니다.

## 주요 사용 흐름

### 발행과 개정

`/lib publish`는 주손에 든 책의 페이지를 읽어 버전 1로 저장하고 다음 ISBN을 부여합니다. 손에 든 실제
책은 소모되거나 변형되지 않습니다. 이후 기준이 되는 것은 저장된 기록입니다.

`/lib revise <ISBN>`은 들고 있는 책으로 새 버전을 추가합니다. 이전 버전은 DB에 그대로 남습니다. 책의
저자 본인만 개정할 수 있고, `library.admin` 권한이 있으면 예외입니다. 새로 발급되는 사본은 현재
버전으로 렌더링되며, 버전 번호는 아이템 설명에 표시됩니다.

`/lib author <ISBN> <플레이어|UUID> [표시이름]`은 저자 귀속을 재지정합니다. 대리 발행을 정정할 때
씁니다. 저장된 저자 UUID와 표시 이름만 바뀌며 ISBN이나 생성 시각은 바뀌지 않습니다.

### 열람

`/lib browse`는 인벤토리 형태의 목록을 엽니다. 등록된 도서관 안에서는 그 도서관의 소장 도서를,
바깥에서는 발행된 전체 도서를 보여 줍니다. 책장 아이콘은 좌클릭으로 카테고리를 순환하고 우클릭으로
전체 보기로 돌아갑니다. 화살표로 페이지를 넘기고, 책을 클릭하면 열립니다.

`/lib recent`는 최근에 연 책 5권을 보여 주고, `/lib continue`는 가장 최근 책을 다시 엽니다.
`/lib top [일수]`는 열람 수 상위 10권을 보여 주며, 인자를 생략하면 전체 기간입니다.

독서대·목록 GUI에서 책을 성공적으로 열거나 `/lib continue`, `/lib reissue`를 사용하면 열람 로그에
기록되고, `/lib top`과 `/lib recent`는 이 로그를 근거로 만들어집니다.

### 도서관 영역

Library는 두 가지 영역 방식을 지원합니다.

`building`이 기본입니다. 서 있는 공기 블록을 시작점으로 삼아 연결된 내부 공기를 채우고, 그 경계에
있는 모든 문·다락문·울타리 문을 다음 공간으로 통하는 포털로 보고 재귀적으로 따라갑니다. 결과는
발견된 모든 공간의 합집합입니다. 즉 처음 서 있던 방과 그 문 뒤의 방들이며, 경계 상자가 아니라 실제
벽을 따릅니다. "방"이나 "복도" 같은 의미 이름은 부여하지 않습니다. 하늘로 열린 공간은 바깥으로
분류해 제외하고, 그쪽으로 통하는 문은 외부 포털로 기록합니다.

```text
/lib region define <도서관> building
/lib region rescan <도서관>
```

구조를 바꾼 뒤에는 같은 월드 안에서 `rescan`을 실행합니다. 기존 이름으로 `define`을 다시 실행해도
동작은 같습니다. 판정이 완료되지 않으면 Library가 이유를 알려 주고 **이전 영역과 내부 마스크를 그대로
유지합니다.** 재판정 실패가 작동 중인 도서관을 줄이거나 무효화하는 일은 없습니다.

`box`는 대체 수단입니다. 현재 위치를 기준으로 수평 ±16블록, 수직 ±8블록의 고정 직육면체입니다.

```text
/lib region define <도서관> box
/lib region list
/lib region remove <도서관>
```

내부 마스크는 서버 시작 시 틱당 한 건물씩 다시 만들며, 시작점 청크가 로드된 건물만 대상으로 합니다.
시작 시 청크가 로드되지 않았던 건물은 플레이어가 들어올 때까지 저장된 경계 상자로 판정하고, 진입
시점에 한 번 재시도한 뒤 30초 동안은 다시 시도하지 않습니다.

### 소장과 독서대

소장은 "이 도서관이 이 책을 보유한다"는 논리적 선언입니다. 한 책이 여러 도서관에 동시에 소장될 수
있습니다. 소장 정보가 목록 GUI와 입장 안내의 권수를 결정합니다.

```text
/lib holding add <ISBN> [도서관]
/lib holding remove <ISBN> [도서관]
/lib holding list [도서관]
```

등록된 영역 안에 서 있으면 도서관 이름을 생략할 수 있습니다. 영역을 삭제하면 그 도서관의 소장 정보도
함께 삭제됩니다.

독서대 비치는 "이 독서대가 이 책을 제공한다"는 물리적 선언입니다. 6블록 이내의 독서대를 바라보고
실행합니다.

```text
/lib place set <ISBN>
/lib place clear
```

`/lib shelf set|clear`도 호환 별칭으로 남아 있습니다. 비치된 독서대는 바닐라 독서대 동작을 대신해
저장된 책을 엽니다. 등록된 영역 안의 비어 있고 비치되지 않은 독서대는 소장 목록을 엽니다.
`experience.empty-lectern-opens-browse`를 끄면 동작하지 않습니다.

### 반출 정책

책마다 반출 정책이 있습니다. `ALLOW`는 일반 아이템처럼 동작합니다. `READ_ONLY`는 도서관 안에서만
읽는 사본이라는 뜻입니다. 주기적 스캔이 등록된 모든 영역 밖에 있는 접속 중 플레이어의 인벤토리에서
`READ_ONLY` Library 책을 회수하고 그 사유를 알려 줍니다.

```text
/lib takeout <ISBN> allow
/lib takeout <ISBN> readonly
```

책의 저자 본인 또는 `library.admin` 보유자가 정책을 바꿀 수 있습니다. 새로 발행되는 책은 설정의
`takeout.default-policy`를 따릅니다. 스캔 주기는 `takeout.scan-interval-ticks`입니다.

### 책 회수

`/lib disable <ISBN>`은 책을 유통에서 내립니다. 검색·목록·랭킹에 더 이상 나오지 않고, 재발급이나
독서대 열람도 되지 않습니다. 이미 인벤토리에 있는 사본이 삭제되지는 않습니다. `/lib enable <ISBN>`이
되돌립니다. 이 두 작업과 반출·저자 변경, 소장 편집은 실행자 이름과 함께 관리 로그에 기록됩니다.

## 명령어와 권한

모든 하위 명령어는 `/library`(별칭 `/lib`) 아래에 있습니다.

### 플레이어 명령어

| 명령어 | 권한 | 비고 |
|---|---|---|
| `/lib publish <제목> [카테고리]` | `library.publish` | 플레이어 전용. 주손에 책 필요 |
| `/lib revise <ISBN>` | `library.publish` | 플레이어 전용. 저자 본인 또는 `library.admin` |
| `/lib reissue <ISBN>` | — | 플레이어 전용. 0.3.5에서는 권한 검사 없음 |
| `/lib info <ISBN>` | — | 0.3.5에서는 권한 검사 없음 |
| `/lib search <검색어>` | — | 0.3.5에서는 권한 검사 없음. 결과 10건 |
| `/lib browse` | `library.read` | 플레이어 전용 |
| `/lib recent` | `library.read` | 플레이어 전용. 결과 5건 |
| `/lib continue` | `library.read` | 플레이어 전용 |
| `/lib top [일수]` | `library.read` | 결과 10건. 생략 시 전체 기간 |
| `/lib takeout <ISBN> <allow\|readonly>` | 저자 본인 또는 `library.admin` | — |

### 운영자 명령어

| 명령어 | 권한 | 비고 |
|---|---|---|
| `/lib region define <도서관> [building\|box]` | `library.admin` | 플레이어 전용. 기본값은 `building` |
| `/lib region rescan <도서관>` | `library.admin` | 플레이어 전용. 영역과 같은 월드에서 |
| `/lib region list` | `library.admin` | — |
| `/lib region remove <도서관>` | `library.admin` | 해당 도서관의 소장 정보도 함께 삭제 |
| `/lib holding add\|remove <ISBN> [도서관]` | `library.admin` | 영역 안에서는 도서관 생략 가능 |
| `/lib holding list [도서관]` | `library.admin` | — |
| `/lib place set <ISBN>` / `/lib place clear` | `library.admin` | 플레이어 전용. 6블록 이내 독서대. 별칭 `/lib shelf` |
| `/lib author <ISBN> <플레이어\|UUID> [이름]` | `library.admin` | 접속 중 이름 또는 UUID |
| `/lib disable <ISBN>` / `/lib enable <ISBN>` | `library.admin` | — |
| `/lib storage status` | `library.admin` | 인자 없는 `/lib storage`도 동일 |
| `/lib storage migrate <sqlite\|mariadb\|postgresql> [--force]` | `library.admin` | [저장소 마이그레이션](#저장소-마이그레이션) 참고 |
| `/lib reload` | `library.admin` | `config.yml` 재로드. 저장소 연결은 다시 만들지 않음 |

### 권한 기본값

| 권한 | 기본값 | 허용 범위 |
|---|---|---|
| `library.read` | 전체 | 목록, 최근, 이어보기, 랭킹, 독서대 열람 |
| `library.publish` | 전체 | 발행과 개정 |
| `library.admin` | 운영자 | 영역, 소장, 독서대, 책 상태, 저자, 저장소, 리로드 |

`/lib reload`는 `config.yml`을 다시 읽고, 새 주기로 반출 스캐너를 재시작하며, 영역과 독서대 비치를
저장소에서 다시 불러옵니다. 데이터베이스를 다시 열지는 **않습니다.** `storage.method`를 포함한 모든
`storage.*` 접속 설정 변경은 서버를 재시작해야 반영됩니다.

## 설정

`plugins/Library/config.yml`은 첫 실행 때 생성됩니다.

### 저장소

| 키 | 기본값 | 의미 |
|---|---|---|
| `storage.method` | `sqlite` | `sqlite`, `mariadb`, `postgresql` |
| `storage.sqlite.file` | `library.db` | 상대 경로는 `plugins/Library` 기준 |
| `storage.sqlite.busy-timeout-ms` | `5000` | 최소 1000 |
| `storage.mariadb.host` / `.port` / `.database` / `.user` / `.password` | `localhost` / `3306` / `library` / `library` / `changeme` | 접속 대상 |
| `storage.mariadb.pool-size` / `.connection-timeout-ms` / `.use-ssl` | `10` / `10000` / `false` | 풀과 전송 |
| `storage.postgresql.*` | 동일 구조, 포트 `5432` | 접속 대상, 풀, 전송 |

### 발행·영역·방문 경험

| 키 | 기본값 | 의미 |
|---|---|---|
| `publish.default-category` | `general` | 카테고리를 생략했을 때의 값 |
| `publish.max-title-length` | `32` | 초과하는 제목은 거부 |
| `publish.per-author-limit` | `0` | 0.3.5에서는 읽기만 하고 적용하지 않음 |
| `takeout.default-policy` | `ALLOW` | 새로 발행되는 책의 `ALLOW` 또는 `READ_ONLY` |
| `takeout.scan-interval-ticks` | `40` | 최소 20. 20틱 = 1초 |
| `region.use-worldguard` | `false` | 0.3.5에서는 읽기만 하고 동작하지 않음 |
| `region.building.max-volume` | `20000` | 발견된 전체 공간의 내부 공기 칸 합계 |
| `region.building.max-chunks` | `64` | 스캔이 건드릴 수 있는 청크 수. 강제 로드는 하지 않음 |
| `region.building.max-height` | `128` | 한 공간의 수직 탐색 범위 |
| `region.building.max-spaces` | `128` | 한 계층이 가질 수 있는 공간 수 |
| `isbn.prefix` | `LIB-` | ISBN 접두사 |
| `isbn.pad-width` | `6` | 0 패딩 자릿수 |
| `experience.enabled` | `true` | 방문 경험 전체 스위치 |
| `experience.entry-notice.enabled` | `true` | 도서관 입장 시 액션바 안내 |
| `experience.entry-notice.cooldown-seconds` | `300` | `0`이면 매번 표시 |
| `experience.empty-lectern-opens-browse` | `true` | 영역 안 빈 독서대로 소장 목록 열기 |
| `web.enabled` | `false` | 예약 항목. 아래 참고 |
| `web.port` | `8085` | 예약 항목. 아래 참고 |

`isbn.prefix`와 `isbn.pad-width` 변경은 이후에 발급되는 ISBN에만 영향을 줍니다. 기존 ISBN은 문자열로
저장되어 있으며 다시 쓰지 않습니다.

`web` 항목은 향후 작업을 위한 예약 항목입니다. Library 0.3.5에는 웹 서버가 없습니다.
`web.enabled: true`로 두면 기능이 구현되지 않았다는 로그 한 줄만 남습니다.

## 데이터와 네트워크 동작

### Library가 저장하는 것

어떤 저장소를 선택하든 다음을 영속 저장합니다.

| 데이터 | 내용 |
|---|---|
| 책 | ISBN, 제목, 저자 UUID, 저자 표시 이름, 카테고리, 현재 버전, 반출 정책, 상태, 생성·수정 시각 |
| 페이지 | 모든 버전의 페이지 원문, 편집자 UUID, 편집 시각 |
| 영역 | 이름, 월드, 경계 상자, 영역 타입, 스캔 시작 좌표, 기본 반출 정책 |
| 소장 | 도서관 이름, ISBN, 등록 시각 |
| 독서대 비치 | 월드, 블록 좌표, ISBN |
| 열람 로그 | ISBN, 열람자 UUID, 도서관 이름, 시각 |
| 관리 로그 | 행위, ISBN, 실행자 이름, 출처, 상세, 시각 |
| ISBN 상태 | 다음 채번 값 |

발급된 책 아이템에는 `library` 네임스페이스의 PDC 항목 세 개(`isbn`, `version`, `takeout`)가
들어갑니다. Library가 관리하는 발급·열람 경로는 DB 내용으로 책을 만듭니다. 다만 물리적 책 아이템을
바닐라 방식으로 직접 열면 해당 아이템에 현재 적힌 페이지가 표시됩니다. Library는 이 동작을 가로채거나
아이템을 암호학적으로 인증하지 않습니다. 사본을 바꿔도 DB 내용은 바뀌지 않습니다.

### 네트워크 동작

- `sqlite`에서는 아웃바운드 네트워크 연결을 만들지 않습니다. 데이터는
  `plugins/Library/library.db`에 남습니다.
- `mariadb` 또는 `postgresql`에서는 운영자가 설정한 호스트·포트·데이터베이스에만, 설정한 자격 증명으로
  접속합니다. 위 표의 모든 내용이 그 서버에 저장되며 여기에는 책 원문과 플레이어 UUID·이름이
  포함됩니다. 개인정보로 취급하십시오. 권한을 최소화한 전용 계정을 쓰고, 서버가 지원하면 `use-ssl`을
  켜고, 운영 자격 증명을 버전 관리에 넣지 마십시오.
- 첫 실행 시 Paper가 MariaDB Connector/J 3.5.2를 해석하기 위해 Maven Central 호환 저장소로 아티팩트당
  아웃바운드 HTTPS 요청을 한 번 보낼 수 있습니다. 이는 Paper의 라이브러리 기능이며 Library 고유의
  통신 경로가 아닙니다.
- Library 0.3.5에는 공개 웹 API, 텔레메트리, 광고, 자동 분석이 없습니다.

## 업그레이드와 저장소 마이그레이션

### 백업은 운영자의 몫입니다

Library는 백업을 만들지 않고 백업 명령어도 없습니다. 업그레이드나 마이그레이션 전에 서버를 정상
종료하고 저장소에 맞는 방법으로 백업하십시오.

- SQLite — 정지된 서버에서 `plugins/Library/library.db`와 `-wal`, `-shm` 보조 파일을 함께 복사하거나
  `sqlite3 .backup`을 사용합니다.
- MariaDB 또는 PostgreSQL — 해당 서버의 덤프나 스냅샷 도구를 사용합니다.

서버가 돌아가는 중에 SQLite 파일을 복사하는 것은 백업이 아닙니다.

### 플러그인 업그레이드

서버를 정지하고, JAR를 교체하고, 서버를 시작합니다. Library는 시작 시 스키마를 적용하며 기존 데이터는
유지됩니다. 이 작업에 `/reload`나 핫리로더를 쓰지 마십시오.

### 저장소 마이그레이션

`/lib storage status`는 세 가지만 보고합니다. 실제로 활성화된 저장소, `config.yml`에 지정된 저장소,
현재 쓰기 잠금 여부입니다. 임의 SQL 조회 도구나 DB 탐색기가 아닙니다.

저장소를 옮기려면 대상의 `storage.*` 블록을 먼저 채우십시오. `storage.method`는 건드리지 말고
마이그레이션이 바꾸도록 두십시오. 그다음 실행합니다.

```text
/lib storage migrate <sqlite|mariadb|postgresql> [--force]
```

Library는 다음 순서로 진행합니다.

1. 현재 저장소의 쓰기를 잠그고 조회는 계속 허용합니다.
2. 전체 스냅샷을 내보냅니다 — 책, 모든 버전의 페이지, 영역, 소장, 독서대 비치, 열람 로그, 관리 로그,
   다음 ISBN 값.
3. 대상 스키마를 만들고 하나의 트랜잭션으로 스냅샷을 가져옵니다.
4. 대상에서 다시 내보내 레코드 요약과 정규화 SHA-256 다이제스트를 원본과 비교합니다.
5. 그 비교가 일치할 때에**만** `config.yml`의 `storage.method`를 바꿉니다.
6. 서버를 정상 재시작할 때까지 쓰기 잠금을 유지합니다.

어느 단계에서든 실패하면 대상 트랜잭션은 롤백되고, 원본의 쓰기 잠금은 해제되며, `storage.method`는
그대로입니다. 실패 메시지에 원인이 표시됩니다.

기본적으로 데이터가 이미 있는 대상으로는 마이그레이션을 거부합니다. `--force`는 대상의 Library
테이블을 비우고 스냅샷으로 대체합니다. 대상에 있는 내용을 버릴 의도가 분명할 때만 사용하십시오.

여기서 네 가지는 의도적으로 별개이며 구분해 두는 편이 좋습니다.

| 개념 | 의미 |
|---|---|
| 상태 조회 | `/lib storage status` — 활성 저장소, 설정 저장소, 잠금 상태 세 줄 |
| 백업 | 운영자 책임. 정지된 서버에서, 다른 작업보다 먼저 |
| 마이그레이션 | 위의 검증된 복사·전환 절차 |
| 쓰기 잠금 | 마이그레이션 시작부터 정상 재시작까지 유지. 실패하면 그 자리에서 해제 |

잠금 중에는 `/lib reissue`, `info`, `search`, `browse`, `recent`, `continue`, `top`, `storage`만
응답하고 나머지 하위 명령어는 안내와 함께 거부됩니다. 이 구간에서는 열람 로그 기록이 생략되므로,
마이그레이션 성공과 재시작 사이의 열람은 집계되지 않습니다.

외부 애플리케이션이 원본 DB에 직접 쓰는 구성이라면 마이그레이션 동안 유지보수 모드로 전환하십시오.

## 알려진 한계

**명령어 인자 파싱.** Bukkit은 인자를 공백으로 분리하며 이 플러그인은 따옴표로 묶은 값을 다시 합치지
않습니다. 발행 제목과 카테고리, 도서관 이름, `/lib author`의 표시 이름 덮어쓰기는 각각 한 단어여야
합니다. `/lib search`만 예외로 나머지 인자를 이어 붙입니다.

**물리적 사본.** Library의 아이템 PDC는 식별자이지 암호학적 서명이 아닙니다. Library 명령어·목록·
독서대는 현재 DB 내용으로 책을 만들지만, 인벤토리의 사본을 바닐라 방식으로 열면 그 아이템에 현재 적힌
페이지가 표시됩니다. 최신 저장판을 확인할 때는 Library의 열람 경로를 사용하십시오.

**권한 검사 공백.** 0.3.5에서 `/lib reissue`, `/lib info`, `/lib search`는 `library.read`를 검사하지
않습니다. 명령어를 실행할 수 있는 사람은 누구나 ISBN으로 발행된 책을 조회하고 재발급받을 수 있습니다.

**건물 스캐너.** 스캐너는 닫힌 내부 공간을 전제로 합니다. 구체적으로는 다음과 같습니다.

- 열린 창문, 문 없는 개구부, 그 밖에 하늘에 노출된 공기로 이어지는 틈이 있으면 그 공간은 바깥으로
  열린 것으로 판정됩니다. 해당 갈래는 제외되고 경계는 외부 포털로 기록됩니다.
- 계층에 연결된 문·다락문·울타리 문이 없는 완전 밀폐 공간은 발견할 수 없습니다. 따라 들어갈 포털이
  없기 때문입니다.
- 문과 울타리 문은 수평으로, 다락문은 수직으로 따라갑니다. 그 외의 개구부는 포털이 아닙니다.
- 스캔은 설정 상한(`max-volume`, `max-chunks`, `max-height`, `max-spaces`)과 고정 경계 부피 상한인
  4,000,000블록에서 중단됩니다.
- 청크를 강제 로드하지 않습니다. 미로드 청크에 닿은 스캔은 불완전으로 보고합니다.
- 불완전한 스캔은 이전의 유효한 영역과 마스크를 교체하지 않고 그대로 둡니다.
- 건물의 첫 성공적 스캔 전에는 저장된 경계 상자로 판정하며, 이는 실제 내부보다 넓습니다.

**영역 판정.** 한 위치는 그 위치를 포함하는 첫 번째 등록 영역으로 해석됩니다. 겹치는 영역은 구분하지
않습니다. 이름은 대소문자를 구분하지 않고 비교합니다.

**반출 통제.** `READ_ONLY` 회수는 즉시 발생하는 이벤트가 아니라 주기적 스캔입니다. 플레이어는 최대 한
스캔 주기 동안 그 책을 밖으로 가지고 나갈 수 있습니다. 스캔이 실행되면 해당 아이템은 인벤토리에서
삭제되며 어딘가로 반환되지 않습니다. 상자, 아이템 액자 등 다른 보관처에 있는 책은 스캔하지 않습니다.

**읽기만 하고 동작하지 않는 설정 키.** `publish.per-author-limit`은 아무것도 제한하지 않고,
`region.use-worldguard`는 WorldGuard 연동을 활성화하지 않으며, `web.enabled`는 서버를 시작하지
않습니다.

**오프라인 첫 실행.** MariaDB Connector/J를 번들하지 않고 Paper가 해석하므로, Maven 아티팩트
저장소 접근도 없고 Paper 라이브러리 캐시도 없는 첫 실행은 지원하지 않습니다.

**저장소.** SQLite는 단일 풀 커넥션을 사용합니다. 같은 `library.db`를 다른 프로세스나 네트워크 공유로
동시에 열지 마십시오. 여러 프로세스가 데이터를 함께 써야 한다면 MariaDB나 PostgreSQL로 옮기십시오.

## 문제 해결

**시작 중 Library가 스스로 비활성화됩니다.** 서버 로그에 저장소 초기화 실패가 남습니다. 선택한 방식의
`storage.*` 블록(호스트, 포트, 데이터베이스, 사용자, 비밀번호)과 DB 접근 가능 여부, 계정의 테이블 생성
권한을 확인하십시오. Library는 저장소 없이 동작하는 대신 스스로 비활성화합니다.

**첫 실행에서 MariaDB 드라이버를 찾지 못합니다.** Paper가 MariaDB Connector/J 3.5.2를 해석하지
못했습니다. Maven Central 호환 저장소로의 아웃바운드 HTTPS 접근을 허용하고 재시작하거나, 해당
아티팩트를 Paper 라이브러리 캐시에 미리 넣으십시오.

**쓰기 명령이 잠겨 있다는 응답이 옵니다.** 마이그레이션이 실행되었고 서버가 아직 재시작되지
않았습니다. 정상 재시작하십시오. 반대로 마이그레이션이 실패한 경우라면 잠금은 이미 해제되어 있고
실패 메시지에 원인이 있습니다.

**`config.yml`의 저장소 변경이 반영되지 않습니다.** 저장소는 시작 시점에만 열립니다. 서버를
재시작하십시오. `/lib reload`로는 저장소가 전환되지 않습니다.

**영역이 건물과 맞지 않습니다.** 올바른 월드에서 건물 안에 서서 `/lib region rescan <도서관>`을
실행하고 응답을 읽으십시오. 스캔이 중단된 이유가 표시됩니다. 하늘로 열린 틈을 먼저 확인하고, 그다음
`region.building.*` 상한을 확인하십시오. 재시작 직후에는 청크가 로드되지 않은 건물이 경계 상자를
사용합니다.

**독서대가 책 대신 바닐라 화면을 엽니다.** ISBN이 비치되지 않은 독서대입니다. 6블록 이내에서 바라보고
`/lib place set <ISBN>`을 실행하십시오.

**빈 독서대를 우클릭해도 목록이 열리지 않습니다.** 등록된 영역 안이어야 하고, `experience.enabled`와
`experience.empty-lectern-opens-browse`가 모두 켜져 있어야 하며, 독서대가 실제로 비어 있어야 하고,
`library.read` 권한이 필요합니다.

**도서관에 들어가도 액션바가 뜨지 않습니다.** `experience.enabled`와
`experience.entry-notice.enabled`, 해당 플레이어·도서관의 `cooldown-seconds` 구간, 그리고 플레이어의
`library.read` 권한을 확인하십시오.

**독서대나 목록에서 책을 열 수 없다고 나옵니다.** 해당 ISBN이 비활성이거나 더 이상 존재하지 않습니다.
`/lib info <ISBN>`으로 확인하고 `/lib enable <ISBN>`으로 되돌리십시오.

## 소스에서 빌드하기

```powershell
.\gradlew.bat clean build --console=plain
```

검증된 JAR는 `build/libs/Library-0.3.5.jar`에 생성됩니다. 빌드의 `verifyDistribution` 검사는
Paper/Bukkit 클래스와 MariaDB Connector/J가 아카이브에 없는지, 필요한 라이선스 고지가 모두 포함되어
있는지 확인합니다.

## 지원과 라이선스

- 소스: <https://github.com/tdbgo/library-minecraft-plugin>
- 이슈: <https://github.com/tdbgo/library-minecraft-plugin/issues>
- 변경 기록: [CHANGELOG.md](CHANGELOG.md)
- Modrinth 제출 준비 문서: [MODRINTH.md](MODRINTH.md)

Library의 자체 소스 코드와 문서는 [MIT License](LICENSE)(저작권자 PLAYCITY)를 따릅니다. 번들되거나
외부에서 불러오는 구성요소는 각자의 라이선스를 유지합니다.
[Third-Party Notices](THIRD_PARTY_NOTICES.md)를 확인하십시오.
