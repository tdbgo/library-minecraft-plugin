# Library

**Library by PLAYCITY BLOCK**

[English](README.md)

Library는 마인크래프트에서 쓴 책을 안전하게 보관하고 ISBN으로 검색·열람·재발급하는 서버
플러그인입니다. Library 0.3.5는 **Paper 26.2 build 112 / Java 25**만 지원합니다. 플레이어가
클라이언트에 별도로 설치할 것은 없습니다.

## 설치

1. `Library-0.3.5.jar`를 Paper 서버의 `plugins` 폴더에 넣습니다.
2. 서버를 정상적으로 시작합니다.
3. 원격 DB를 사용한다면 `plugins/Library/config.yml`을 검토합니다.

`/reload`나 플러그인 핫리로드는 지원하지 않습니다. MariaDB Connector/J는 플러그인 JAR에
포함되지 않으며 Paper가 별도 라이브러리로 불러옵니다. 새 서버의 첫 실행에는 Maven Central
호환 저장소로의 HTTPS 접근이 필요할 수 있고, 이후에는 Paper 캐시를 사용할 수 있습니다.

기본 저장소는 별도 DB 서버가 필요 없는 SQLite입니다.

## 책 발행과 열람

책과 깃펜에 내용을 쓰고 손에 든 뒤 실행합니다.

```text
/lib publish <책제목> [카테고리]
```

현재 제목과 카테고리는 공백 없는 한 단어로 입력하는 것이 안전합니다.

```text
/lib browse
/lib search <검색어>
/lib info <ISBN>
/lib top [일수]
/lib recent
/lib continue
/lib reissue <ISBN>
```

새 내용을 적은 책을 손에 들고 다음 명령으로 개정합니다. 기존 판본도 보존됩니다.

```text
/lib revise <ISBN>
```

## 도서관 운영

건물 안에서 영역을 정의하거나 구조 변경 후 다시 판정합니다.

```text
/lib region define <도서관> building
/lib region rescan <도서관>
/lib region list
/lib region remove <도서관>
```

영역 판정은 연결된 내부 공기에서 시작해 문·다락문·울타리 문 뒤의 닫힌 공간을 재귀적으로
포함합니다. 열린 창문, 문 없는 개구부, 완전히 밀폐된 공간은 알려진 한계입니다. 판정 실패 시
이전의 유효한 영역을 보존합니다.

소장 도서를 관리합니다. 한 책은 여러 도서관에 소장될 수 있습니다.

```text
/lib holding add <ISBN> [도서관]
/lib holding list [도서관]
/lib holding remove <ISBN> [도서관]
```

6블록 안의 독서대를 바라보고 책을 연결하거나 해제합니다.

```text
/lib place set <ISBN>
/lib place clear
```

기존 `/lib shelf set|clear`도 호환 별칭으로 동작합니다.

## 저장소

```text
/lib storage status
```

`storage.method`는 `sqlite`, `mariadb`, `postgresql`을 지원합니다. 원격 DB를 선택하면 책 내용,
플레이어 UUID, 도서관·소장 정보와 열람·관리 로그가 관리자가 지정한 DB 서버로 전송될 수 있습니다.
대상 DB 설정과 양쪽 백업을 준비한 뒤 다음 명령으로 전체 데이터를 복사할 수 있습니다.

```text
/lib storage migrate <sqlite|mariadb|postgresql> [--force]
```

요약과 SHA-256 검증이 성공한 경우에만 `storage.method`가 바뀝니다. 성공 후에는 서버를 재시작할
때까지 쓰기가 잠깁니다. `--force`는 대상 저장소의 기존 데이터를 교체할 때만 사용하십시오.

`web` 설정은 예약 항목이며 Library 0.3.5는 공개 웹 API를 시작하지 않습니다.

## 빌드와 라이선스

```powershell
.\gradlew.bat clean build --console=plain
```

자체 코드와 문서는 [MIT License](LICENSE)를 따릅니다. 제3자 구성요소는
[Third-Party Notices](THIRD_PARTY_NOTICES.md)를 확인하십시오.
