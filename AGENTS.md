# 백엔드 작업

이 저장소는 Spring Boot 4·Java 21·Gradle Kotlin DSL을 사용하며 운영 DB는 MySQL, 테스트 DB는 H2입니다. 워크스페이스에서 작업할 때는 루트 `../../AGENTS.md`와 `../../.agents/skills/matchuri-backend-scope/SKILL.md`를 따릅니다. 독립 작업의 Gemini 진입점은 `GEMINI.md`입니다.

- 기능·리팩터링은 해당 유스케이스, 호출자, 가까운 테스트부터 확인합니다. 패키지·DTO 책임은 `../../docs/backend/guide.md`, 의존·이벤트 경계는 `../../docs/backend/architecture.md`를 필요한 절에서 확인합니다. 런타임 payload와 Swagger 문서용 wrapper는 분리합니다.
- 기존 계약은 해당 도메인의 `../../docs/api/` 문서와 Controller·DTO에서 확인합니다. BE 계약 변경은 `../../.agents/skills/matchuri-backend-api-change/SKILL.md`를 사용합니다. 양쪽 요청은 루트의 읽기·수정 권한 구분을 따릅니다.
- 리뷰는 diff·관련 테스트에서 시작합니다. 인증·인가·시크릿은 `matchuri-backend-security-review`, 배포·복구·신뢰성은 `matchuri-backend-reliability-review`, 종합 품질 평가·우선순위는 `matchuri-backend-quality-review`를 선택합니다. 각 Skill은 루트 `.agents/skills/` 아래에 있습니다.

## 검증

- 개발 루프: 변경 영향에 가장 가까운 테스트를 `./gradlew fastTest --tests "패키지.테스트클래스" --quiet`로 우선 실행합니다.
- Controller·Security·JPA 경계를 바꿨다면 관련 `*IntegrationTest` 또는 `*RepositoryTest`를 `./gradlew test --tests "패키지.테스트클래스" --quiet`로 개발 중에도 실행합니다.
- 통합 테스트는 OWNER·인증/인가, HTTP request/response 계약, JPA unique/lock, 대표 정상·실패 흐름에만 둡니다.
- 정책 분기와 상태 계산은 Spring context 없이 service/support/entity 테스트로 검증하고 같은 분기를 통합 테스트에 반복하지 않습니다.
- Spring context·WebMvc 테스트는 `*IntegrationTest`, JPA slice는 `*RepositoryTest`로 이름을 끝내 `fastTest` 제외 규칙을 유지합니다.
- 전체 suite: 마지막 동작 변경 후 `./gradlew test --quiet`를 1회 이상 성공시킵니다. 실패를 고친 뒤에는 다시 실행합니다.
- 패키징: `./gradlew bootJar`로 `build/libs/backend-<version>.jar` 하나를 생성합니다. 로컬 실행은 `./gradlew bootRun --args='...'`을 사용합니다.
- 실패 원인 분석에 상세 로그가 필요할 때만 해당 테스트를 `--quiet` 없이 다시 실행합니다.
- API registry drift: `python scripts/audit_api_contract.py --root . --strict`
- JPA mapping drift: `python scripts/audit_jpa_schema.py --root . --strict`
- 위 두 검사의 정상·실패 픽스처: `python -B -m unittest discover -s scripts/tests -v`. FE 소비 계약 대조는 양쪽 저장소를 읽는 작업에서 수행합니다.
- API 계약 변경 시 OpenAPI metadata, Swagger 산출물, 관련 `../../docs/api/` 문서를 함께 확인합니다.
- Swagger/OpenAPI 산출물 전용 테스트는 작성하지 않습니다. API 변경은 service/domain 테스트나 필요한 controller 통합 테스트로 검증합니다.
- 데이터 모델 변경 시 엔티티와 테스트를 기준으로 검증하고, 구조가 아닌 정책이 바뀐 경우에만 `../../docs/data/policies.md`를 수정합니다.
