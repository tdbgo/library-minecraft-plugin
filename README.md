# Library

**Library by PLAYCITY BLOCK**

Library는 마인크래프트에서 쓴 책을 안전하게 보관하고, ISBN으로 검색·열람·재발급하는 도서관
플러그인입니다. 명령어는 `/library` 또는 짧게 `/lib`를 사용합니다.

현재 릴리스는 **Library 0.3.5 / Paper 26.2 build 112 / Java 25**를 단일 지원 기준으로 합니다.

## 설치와 빌드

```powershell
.\gradlew.bat clean build --console=plain
```

완성된 `build/libs/Library-0.3.5.jar`를 Paper 서버의 `plugins` 폴더에 넣고 정상적으로 서버를
재시작합니다. `/reload`나 플러그인 핫리로드는 지원하지 않습니다.

## 가장 자주 쓰는 기능

### 책 발행하기

1. `책과 깃펜`에 내용을 씁니다.
2. 작성한 책을 손에 듭니다.
3. 다음 명령어를 실행합니다.

```text
/lib publish 책제목 [카테고리]
```

예시:

```text
/lib publish 도시안내 안내
```

발행에 성공하면 `LIB-000001` 같은 ISBN이 나옵니다. 현재 제목과 카테고리는 각각 공백 없는 한
단어로 입력하는 것이 안전합니다.

### 책 찾아서 읽기

가장 쉬운 방법은 도서관 화면입니다.

```text
/lib browse
```

도서관 영역 안에서 실행하면 그 도서관의 소장 도서만 보입니다. 영역 밖에서는 전체 카탈로그를
엽니다. 도서관 안의 **비어 있는 독서대**를 우클릭해도 같은 화면이 열립니다.

그 밖의 조회 명령:

```text
/lib search 도시
/lib info LIB-000001
/lib top
/lib top 7
/lib recent
/lib continue
```

- `search`: 제목·저자·카테고리 검색
- `info`: 책 정보와 열람 수 확인
- `top`: 전체 또는 최근 N일 인기 도서
- `recent`: 내가 최근 열람한 책 5권
- `continue`: 마지막으로 열어 본 책 다시 열기(마지막 페이지 위치 자체는 저장하지 않음)

### 책 다시 받기

```text
/lib reissue LIB-000001
```

DB에 보관된 최신판을 책 아이템으로 다시 받습니다.

### 책 개정하기

1. 새 내용을 적은 책을 손에 듭니다.
2. 본인이 발행한 책의 ISBN으로 실행합니다.

```text
/lib revise LIB-000001
```

기존 판본은 삭제되지 않고 v2, v3처럼 새 버전으로 보존됩니다.

## 도서관 운영자 사용법

### 도서관 공간 등록

건물 안의 기준 공간에 서서 실행합니다.

```text
/lib region define 중앙도서관 building
```

기준점에 연결된 공기를 root 공간으로 두고, 문·다락문·울타리 문 반대편의 내부 공간을 재귀적으로
포함합니다. 공간에 방·복도 같은 의미를 임의로 붙이지 않으며, 문이 없는 연결 공간은 하나로 둡니다.

건물 구조가 바뀌었다면 건물 안에 서서 기존 이름을 재판정합니다. 성공한 결과만 기존 영역을 교체하며,
실패하면 이전 영역을 유지합니다.

```text
/lib region rescan 중앙도서관
```

단순한 직육면체 영역이 필요하면:

```text
/lib region define 중앙도서관 box
```

관리 명령:

```text
/lib region list
/lib region remove 중앙도서관
```

재판정할 때는 건물에 필요한 청크를 먼저 로드해야 합니다. 유리 없이 열린 창문은 내부를 외부로
판정할 수 있으며, 포털이 전혀 없는 완전 밀폐 공간과 문 없는 개구부의 별도 분류는 아직 지원하지
않습니다.

### 소장 도서 등록

도서관 안에서 다음처럼 실행합니다.

```text
/lib holding add LIB-000001
/lib holding list
/lib holding remove LIB-000001
```

영역 밖에서 실행할 때는 끝에 도서관 이름을 붙입니다. 한 책은 여러 도서관에 동시에 소장될 수 있습니다.

```text
/lib holding add LIB-000001 중앙도서관
```

### Lectern에 책 비치하기

Lectern을 6블록 안에서 바라본 상태로 실행합니다.

```text
/lib place set LIB-000001
```

이제 그 Lectern을 우클릭하면 책이 바로 열립니다. 연결 해제:

```text
/lib place clear
```

기존 `/lib shelf set|clear`도 호환 별칭으로 계속 동작합니다. `소장`은 도서관의 논리적 목록이고,
`비치`는 특정 독서대에서 곧바로 열 책을 정하는 선택 사항입니다.

### 반출 정책과 관리

```text
/lib takeout LIB-000001 allow
/lib takeout LIB-000001 readonly
/lib disable LIB-000001
/lib enable LIB-000001
/lib author LIB-000001 플레이어이름
```

- `allow`: 도서관 밖으로 가져갈 수 있음
- `readonly`: 도서관 밖으로 가져가면 자동 회수
- `disable`: 검색·열람·재발급에서 숨김
- `author`: 관리자용 저자 귀속 정정

## 저장소 확인

기본 저장소는 별도 DB 서버가 필요 없는 SQLite입니다.

```text
/lib storage status
```

`plugins/Library/config.yml`의 `storage.method`는 `sqlite`, `mariadb`, `postgresql`을 지원합니다.
원격 DB를 사용할 때는 서버별 전용 계정과 제한된 권한을 사용하고, 실제 비밀번호가 포함된 운영
설정 파일을 저장소에 커밋하지 마십시오. 저장소 방식 변경은 정상적인 서버 종료 상태에서 백업과
데이터 검증을 마친 뒤 수행해야 합니다.

MariaDB Connector/J는 LGPL 재배포 경계를 명확히 하기 위해 플러그인 JAR에 포함하지 않습니다.
Paper가 `plugin.yml`의 `libraries` 선언을 통해 Maven Central 호환 저장소에서 별도 JAR로 해석해
플러그인 클래스패스에 추가합니다. 따라서 새 서버의 첫 기동에는 해당 저장소에 접근할 수 있어야
하며, 완전한 오프라인 최초 설치는 현재 지원하지 않습니다.

## 권한

| 권한 | 기본값 | 기능 |
|---|---|---|
| `library.read` | 모든 사용자 | 검색·열람·재발급 |
| `library.publish` | 모든 사용자 | 발행·본인 책 개정 |
| `library.admin` | OP | 영역·소장·비치·검열·저자·저장소 관리 |

## 라이선스

[MIT License](LICENSE)에 따라 배포합니다.
이 라이선스는 Library의 자체 코드와 문서에만 적용됩니다. 빌드 및 실행에 사용되는 제3자 구성요소는
[Third-Party Notices](THIRD_PARTY_NOTICES.md)에 적힌 각 라이선스를 따릅니다.
