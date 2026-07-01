# jwt-auth-practice

Spring Security와 JWT로 **회원가입 · 로그인 · 권한별 접근 제한**을 만든 실습 프로젝트입니다.

![Java](https://img.shields.io/badge/Java-17-007396?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F?logo=springboot&logoColor=white)
![Spring Security](https://img.shields.io/badge/Spring%20Security-6-6DB33F?logo=springsecurity&logoColor=white)
![JWT](https://img.shields.io/badge/jjwt-0.11.5-000000?logo=jsonwebtokens&logoColor=white)
![JUnit](https://img.shields.io/badge/JUnit-5-25A162?logo=junit5&logoColor=white)

> 2026년 7월 수업 실습입니다. 수업 예제(JWT 발급 · 검증 필터 · 사용자 조회)를 바탕으로,
> [주요 기능](#주요-기능)의 회원가입 · 권한별 접근 제한 · 오류 응답 · 보안 · 테스트를 직접 더하고 고쳤습니다.

<br>

## 목차

- [주요 기능](#주요-기능)
- [빠른 시작](#빠른-시작)
- [API](#api)
- [인증 흐름](#인증-흐름)
- [트러블슈팅](#트러블슈팅)
- [프로젝트 구조](#프로젝트-구조)

<br>

## 주요 기능

| 기능 | 내용 |
|---|---|
| **회원가입** | `@Valid` 입력 검증, 중복 아이디 `409`, 가입 권한은 항상 `USER` |
| **로그인** | 비밀번호 확인 후 JWT 발급 |
| **권한별 접근 제한** | `/api/admin`은 `ADMIN`만, 나머지는 로그인한 사용자만 |
| **오류 응답 통일** | 컨트롤러 예외와 접근 제한(401 · 403)을 같은 JSON 모양으로 응답 |
| **보안** | BCrypt 암호화, 비밀키는 환경 변수로만, 응답 시간으로 아이디 존재 여부를 알 수 없게 함 |
| **테스트** | 토큰 · 서비스 단위 테스트 + MockMvc 통합 테스트 (27개) |

> 사용자는 메모리(`ConcurrentHashMap`)에 저장합니다. 서버를 다시 켜면 비워집니다.

<br>

## 빠른 시작

### 1. 환경 변수

| 이름 | 필수 | 설명 |
|---|:---:|---|
| `JWT_SECRET` | ✅ | 토큰 서명 키 (32바이트 이상) |
| `ADMIN_PASSWORD` | | 있으면 서버가 시작할 때 관리자 계정을 만듦 |
| `ADMIN_USERNAME` | | 관리자 아이디 (기본 `admin`) |
| `JWT_EXPIRATION_MS` | | 토큰 유효 시간, 밀리초 (기본 `3600000` = 1시간) |

### 2. 실행

```bash
# macOS / Linux
JWT_SECRET="32바이트-이상의-임의의-문자열" ADMIN_PASSWORD="관리자-비밀번호" ./mvnw spring-boot:run
```

```powershell
# Windows PowerShell
$env:JWT_SECRET = "32바이트-이상의-임의의-문자열"
$env:ADMIN_PASSWORD = "관리자-비밀번호"
./mvnw spring-boot:run
```

### 3. 테스트

```bash
./mvnw test
```

테스트용 값은 `src/test/resources/application-test.yaml`에 있어 환경 변수가 필요 없습니다.

<br>

## API

| 메서드 | 주소 | 권한 | 설명 |
|:---:|---|:---:|---|
| `POST` | `/api/auth/signup` | – | 회원가입 (`201`) |
| `POST` | `/api/auth/login` | – | 로그인, 토큰 발급 |
| `GET` | `/api/users/me` | 로그인 | 내 아이디와 권한 |
| `GET` | `/api/admin` | `ADMIN` | 관리자 전용 |

토큰은 `Authorization: Bearer <accessToken>` 헤더로 보냅니다.

<details>
<summary><b>요청 · 응답 예시</b></summary>

<br>

**회원가입**

```http
POST /api/auth/signup
Content-Type: application/json

{"username": "user1", "password": "password1!"}
```

```json
{"username": "user1"}
```

**로그인**

```http
POST /api/auth/login
Content-Type: application/json

{"username": "user1", "password": "password1!"}
```

```json
{"tokenType": "Bearer", "accessToken": "eyJhbGciOiJIUzI1NiJ9...", "expiresIn": 3600}
```

**내 정보**

```http
GET /api/users/me
Authorization: Bearer eyJhbGciOiJIUzI1NiJ9...
```

```json
{"username": "user1", "roles": ["ROLE_USER"]}
```

</details>

<details>
<summary><b>입력 규칙</b></summary>

<br>

| 항목 | 규칙 |
|---|---|
| 아이디 | 4~20자, 영문 · 숫자 · `_` |
| 비밀번호 | 8~64자, 공백 없는 영문 · 숫자 · 특수문자 (BCrypt가 72바이트까지만 쓰기 때문) |

</details>

<details>
<summary><b>오류 응답</b></summary>

<br>

모든 오류는 같은 모양입니다.

```json
{
  "code": "VALIDATION_FAILED",
  "message": "입력값을 확인하세요.",
  "fieldErrors": {"username": "아이디는 4~20자로 입력하세요."}
}
```

| 상태 | code | 언제 |
|:---:|---|---|
| `400` | `VALIDATION_FAILED` | 입력 검증 실패 (`fieldErrors`에 항목별 이유) |
| `400` | `MALFORMED_REQUEST` | 본문이 없거나 JSON이 아님 |
| `401` | `INVALID_CREDENTIALS` | 아이디 또는 비밀번호가 틀림 |
| `401` | `UNAUTHORIZED` | 토큰이 없거나 만료 · 변조됐거나 사용자가 없음 |
| `403` | `FORBIDDEN` | 로그인은 했지만 권한이 모자람 |
| `409` | `DUPLICATE_USERNAME` | 이미 있는 아이디 |
| `500` | `INTERNAL_ERROR` | 그 밖의 서버 오류 (내부 메시지는 로그에만) |

</details>

<br>

## 인증 흐름

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant F as JwtVerificationFilter
    participant S as SecurityConfig
    participant A as Controller

    C->>A: POST /api/auth/login (아이디, 비밀번호)
    A-->>C: accessToken

    C->>F: GET /api/users/me + Bearer 토큰
    F->>F: 서명 · 만료 검사, 사용자와 권한 다시 읽기
    F->>S: 인증 정보 전달
    alt 인증 · 권한 통과
        S->>A: 요청 전달
        A-->>C: 200
    else 인증 없음 / 권한 부족
        S-->>C: 401 / 403 (JsonSecurityErrorHandler)
    end
```

- **로그인**: `AuthService`가 비밀번호를 `PasswordEncoder.matches`로 확인하고 `JwtTokenProvider`로 토큰을 만듭니다.
- **이후 요청**: 필터는 인증 정보를 넣기만 하고, 막는 일은 `SecurityConfig`의 주소별 규칙이 합니다.
- **권한**: 토큰에는 아이디만 넣고, 권한은 요청마다 저장소에서 다시 읽습니다.

<br>

## 트러블슈팅

첫 버전은 서버는 떴지만 로그인이 한 번도 성공하지 못했습니다. 주요 원인은 다음과 같습니다.

| 증상 | 원인 | 해결 |
|---|---|---|
| 로그인이 항상 `401` | `Map<String, String>`으로 주입받아, Spring이 "String 타입 Bean 모음"으로 해석해 **비어 있는 Map**을 넣음 | 저장소를 `UserStore` 클래스로 감쌈 |
| 관리자도 `/api/admin`에 못 들어감 | 권한을 `ROLE_USER`로 고정 | 저장된 `Role`을 그대로 사용 |
| 토큰 없이 요청하면 `401`이 아니라 `403` | `AuthenticationEntryPoint`를 정하지 않음 | 401 · 403 처리기를 Security 설정에 등록 |
| 가입할 때 `"role":"ROLE_ADMIN"`이면 관리자가 됨 | 요청의 `role`을 그대로 저장 | 요청 DTO에서 `role` 제거 |

증상, 원인, 고친 코드, 왜 되는지는 **[docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md)**에 정리했습니다.

<br>

## 프로젝트 구조

```
src/main/java/com/ysy/jwtauth
├── auth       회원가입 · 로그인 (AuthController, AuthService, 요청 DTO, 예외)
├── user       사용자 · 권한 · 저장소, 관리자 계정 생성, /api/users/me
├── admin      /api/admin
├── security   SecurityConfig, JWT 발급 · 검증 필터, UserDetailsService, 401 · 403 응답
└── common     오류 응답 모양(ApiError), GlobalExceptionHandler
```
