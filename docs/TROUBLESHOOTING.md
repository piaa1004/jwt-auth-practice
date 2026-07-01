# 무엇이 틀렸고, 이제는 왜 되는가

수업 예제를 바탕으로 만든 첫 버전은 서버는 떴지만 **로그인이 한 번도 성공하지 못했습니다**. 그 원인과 함께 권한 · 예외 처리 · 보안에서 틀렸던 점을 정리합니다.
각 항목은 **증상 → 원인 → 고친 방법 → 왜 되는가** 순서이고, 마지막 줄에 그 동작을 지키는 테스트를 적었습니다.

---

## 1. 로그인이 항상 401

### 증상

미리 넣어 둔 `user1` / `1234`도, 방금 가입한 계정도 로그인하면 항상 이렇게 답했습니다.

```
POST /api/auth/login  →  401 {"error":"로그인 실패: 아이디 또는 비밀번호가 틀렸습니다."}
```

### 원인

사용자 저장소는 `Map<String, User>` Bean으로 만들었는데, 사용자를 읽는 쪽은 `Map<String, String>`으로 받고 있었습니다.

```java
// 저장소 Bean
@Bean
public Map<String, User> memoryUserDb(PasswordEncoder passwordEncoder) { ... }

// 읽는 쪽 (CustomUserDetailsService)
public CustomUserDetailsService(Map<String, String> memoryUserDb) { ... }
```

처음에는 `User`를 `String`으로 바꾸다 `ClassCastException`이 날 것이라고 생각했습니다. 하지만 예외를 출력해 보니 실제 예외는 이것이었습니다.

```
UsernameNotFoundException: 사용자를 찾을 수 없습니다: user1
```

주입된 Map을 출력해 보니 **비어 있는 `LinkedHashMap`**이었습니다.

```
INJECTED-MAP java.util.LinkedHashMap size=0 hasUser1=false
```

Spring은 생성자 인자가 `Map<String, X>`이면, 그 이름의 Map Bean을 찾는 것이 아니라 **"X 타입 Bean을 모두 모아 Bean 이름을 키로 한 Map"**을 만들어 넣습니다. 여기서 X는 `String`이고, `String` 타입 Bean은 하나도 없으니 비어 있는 Map이 들어간 것입니다.
그래서 저장소에는 사용자가 있는데도 로그인할 때 보는 Map은 늘 비어 있었습니다.

이 예외가 겉으로 드러나지 않은 이유도 있습니다. `AuthService.login`이 모든 예외를 잡아 `null`을 돌려줬기 때문입니다.

```java
} catch (Exception e) {
    return null;   // 어떤 예외든 "로그인 실패"로 보임
}
```

### 고친 방법

- Map Bean을 직접 주고받지 않고, 저장소를 클래스 하나(`UserStore`)로 감쌌습니다. 쓰는 쪽은 모두 `UserStore`를 주입받습니다.
- 로그인 실패는 `null` 대신 `InvalidCredentialsException`으로 알리고, 그 밖의 예외는 잡지 않습니다.

```java
@Repository
public class UserStore {
    private final Map<String, User> users = new ConcurrentHashMap<>();
    public Optional<User> findByUsername(String username) { ... }
    public boolean saveIfAbsent(User user) { ... }
}
```

### 왜 되는가

`UserStore`는 그 타입의 Bean이 하나뿐이라 Spring이 헷갈릴 일이 없습니다. 가입한 곳과 로그인하는 곳이 **같은 객체**를 봅니다.
예상하지 못한 예외는 더 이상 "비밀번호가 틀림"으로 숨지 않고 500으로 드러나며, 원인은 로그에 남습니다.

테스트: `AuthServiceTest.비밀번호가_맞으면_그_사용자의_토큰을_준다`, `AuthApiTest.로그인하면_토큰을_준다`

---

## 2. 관리자도 관리자 페이지에 못 들어감

### 원인

사용자를 Spring Security 형식(`UserDetails`)으로 바꿀 때 권한을 `ROLE_USER`로 고정해 두었습니다. 저장된 `role`은 쓰지 않았습니다.

```java
.authorities(new SimpleGrantedAuthority("ROLE_USER"))
```

### 고친 방법

권한을 `enum Role { USER, ADMIN }`으로 저장하고, 저장된 값을 그대로 넘깁니다.

```java
return User.withUsername(user.username())
        .password(user.passwordHash())
        .roles(user.role().name())   // → ROLE_USER 또는 ROLE_ADMIN
        .build();
```

### 왜 되는가

`.roles("ADMIN")`은 `ROLE_ADMIN` 권한을 만들고, `hasRole("ADMIN")`은 바로 그 권한을 확인합니다.
권한을 문자열 대신 `enum`으로 두었기 때문에 `"ROLE_ADMN"` 같은 오타가 컴파일 단계에서 걸립니다.

테스트: `AuthApiTest.관리자는_관리자_페이지에_들어간다`, `AuthApiTest.일반_사용자가_관리자_페이지에_가면_403`

---

## 3. 로그인하지 않았는데 401이 아니라 403

### 증상

토큰 없이 `/api/users/me`를 부르면 "로그인이 필요함(401)"이 아니라 "권한 없음(403)"이 왔습니다. 응답 모양도 Spring 기본 오류 JSON이었습니다.

### 원인

인증이 없을 때 무엇을 답할지는 `AuthenticationEntryPoint`가 정합니다. 폼 로그인과 HTTP Basic을 모두 끄고 이것을 따로 정하지 않으면, Spring Security는 그냥 403을 돌려주는 기본값(`Http403ForbiddenEntryPoint`)을 씁니다.

또 이 단계는 **컨트롤러에 닿기 전**, 필터에서 일어납니다. 그래서 `@RestControllerAdvice`에 넣어 둔 `AccessDeniedException` 처리기는 여기서 한 번도 불리지 않았습니다.

### 고친 방법

`JsonSecurityErrorHandler` 하나가 `AuthenticationEntryPoint`(401)와 `AccessDeniedHandler`(403)를 함께 맡고, `SecurityConfig`에 등록했습니다.

```java
.exceptionHandling(exception -> exception
        .authenticationEntryPoint(securityErrorHandler)   // 인증 없음 → 401
        .accessDeniedHandler(securityErrorHandler))       // 권한 모자람 → 403
```

### 왜 되는가

필터 단계에서 막힌 요청은 이제 이 처리기가 직접 JSON으로 답합니다. 컨트롤러 예외를 맡는 `GlobalExceptionHandler`와 응답 모양(`ApiError`)이 같습니다.

```json
{"code":"UNAUTHORIZED","message":"로그인이 필요합니다."}
```

테스트: `AuthApiTest.토큰_없이_내_정보를_보면_401`, `AuthApiTest.틀린_토큰으로_내_정보를_보면_401`

---

## 4. 토큰 필터에서 예외가 그대로 밖으로 나감

### 원인

토큰은 올바른데 그 사용자가 저장소에 없으면(가입 뒤 지워진 경우 등) `loadUserByUsername`이 `UsernameNotFoundException`을 던집니다. 필터는 이 예외를 잡지 않았습니다.
JWT 필터는 Spring Security의 예외 변환 필터(`ExceptionTranslationFilter`)보다 앞에 있어서, 이 예외는 401로 바뀌지 않고 그대로 밖으로 나갑니다.
1번 문제 때문에 Map이 늘 비어 있었으니, 실제로는 **올바른 토큰을 가진 모든 요청**이 여기에 걸렸을 것입니다.

### 고친 방법

필터는 인증을 **넣어 주기만** 하고 막지는 않게 바꿨습니다. 사용자가 없으면 인증 없이 다음 필터로 넘깁니다.

```java
try {
    UserDetails user = userDetailsService.loadUserByUsername(username);
    ... // 인증 정보를 넣음
} catch (UsernameNotFoundException e) {
    SecurityContextHolder.clearContext();   // 인증 없이 통과
}
```

토큰 검사도 예외 대신 `Optional`을 돌려줍니다. 만료 · 변조 · 형식 오류이면 비어 있는 `Optional`입니다.

### 왜 되는가

필터는 "인증 정보를 넣을지 말지"만 정하고, 막는 일은 주소별 규칙(`authorizeHttpRequests`)이 맡습니다. 인증 없이 넘어간 요청은 3번의 처리기에 걸려 401이 됩니다.

쓰지 않던 인증 클래스 3개(`AuthenticationManagerImpl`, `AuthenticationProviderImpl`, `CustomAuthenticationProvider`)는 지웠습니다. 이 클래스들을 거치던 경로를 필터가 `UserDetailsService`를 직접 부르는 경로 하나로 줄였습니다. `AuthenticationProviderImpl.supports()`가 `false`를 돌려주는 등 뜻이 맞지 않는 코드도 함께 사라졌습니다.

테스트: `AuthApiTest.토큰은_맞지만_없는_사용자면_401`

---

## 5. 예외 처리기가 거의 쓰이지 않았고, 내부 메시지를 내보냄

### 원인

| 처리기 | 문제 |
|---|---|
| `IllegalArgumentException` | 코드 어디에서도 던지지 않음. 중복 가입은 `false`를 돌려줌 |
| `AccessDeniedException` | 403은 필터에서 나므로 여기 오지 않음(3번) |
| `Exception` | `e.getMessage()`를 응답에 그대로 넣음. 없는 주소(404)나 허용하지 않는 메서드(405)도 500으로 바뀜 |

### 고친 방법

- 실제로 나는 상황마다 예외를 정하고 상태 코드를 맞췄습니다.
  - 중복 가입: `DuplicateUsernameException` → 409
  - 로그인 실패: `InvalidCredentialsException` → 401
  - 입력 검증 실패: `MethodArgumentNotValidException` → 400, 항목별 이유 포함
  - JSON 형식 오류: `HttpMessageNotReadableException` → 400
- 그 밖의 예외는 로그에만 남기고, 응답에는 "서버 오류가 발생했습니다."만 넣습니다.
- 404 · 405 같은 Spring MVC 예외(`ErrorResponse`를 구현한 예외)는 원래 상태 코드를 지킵니다.

### 왜 되는가

던지는 쪽(서비스)과 받는 쪽(처리기)이 같은 예외 타입으로 이어집니다. 그래서 서비스는 "무엇이 잘못됐는지"만 알리고, HTTP 상태 코드는 처리기 한 곳에서 정합니다.

테스트: `AuthApiTest.같은_아이디로_가입하면_409`, `입력값이_틀리면_400과_항목별_이유`, `본문이_JSON이_아니면_400`, `로그인한_사용자가_없는_주소에_가면_404`

---

## 6. 보안

| 문제 | 위험 | 고친 방법 | 왜 안전한가 |
|---|---|---|---|
| `NoOpPasswordEncoder`로 비밀번호를 그대로 저장 | 저장소가 새면 비밀번호가 그대로 보임 | `BCryptPasswordEncoder` | 단방향 해시에 사용자마다 다른 salt가 붙어, 같은 비밀번호도 다른 값으로 저장됨 |
| JWT 비밀키가 `application.yaml`에 그대로 | 코드를 본 누구나 아무 사용자의 토큰을 만들 수 있음 | `${JWT_SECRET}` 환경 변수. 값이 없으면 서버가 시작하지 않음 | 키가 저장소 · Git 기록에 남지 않음 |
| 가입 요청의 `role`을 그대로 저장 | 누구나 `"role":"ROLE_ADMIN"`으로 관리자 가입 | 요청 DTO에서 `role`을 없애고, 가입은 항상 `USER` | 받지 않는 값은 바꿀 수 없음 |
| 관리자 `admin` / `1234`를 코드로 생성 | 비밀번호가 공개됨 | `ADMIN_PASSWORD` 환경 변수가 있을 때만 생성 | 코드에 비밀번호가 없음 |
| `anyRequest().permitAll()` | 새 API를 만들면 기본으로 열림 | `anyRequest().authenticated()` | 기본이 "막힘"이라, 여는 주소만 따로 적으면 됨 |
| `Map<String, String>`으로 아무 값이나 받음 | 비어 있는 아이디, 1자 비밀번호로 가입 | 요청 DTO + `@Valid`(길이 · 허용 문자) | 컨트롤러에 들어오기 전에 걸러짐 |
| `secretKey.getBytes()` | 서버마다 기본 문자 집합이 다르면 키가 달라짐 | `getBytes(StandardCharsets.UTF_8)` | 어디서나 같은 키 |
| `HashMap` 저장소 | 동시에 가입하면 깨지거나 같은 아이디가 두 번 저장될 수 있음 | `ConcurrentHashMap.putIfAbsent` | "없을 때만 저장"이 한 번에 일어남 |
| 없는 아이디는 비밀번호 비교 없이 바로 실패 | BCrypt 비교가 빠지는 만큼 응답이 빨라서, 응답 시간으로 가입된 아이디를 알아낼 수 있음 | 없는 아이디도 가짜 해시와 한 번 비교한 뒤 실패 | 아이디가 있든 없든 걸리는 시간이 비슷함. 오류 메시지도 "아이디 또는 비밀번호가 틀렸습니다" 하나로 같음 |

비밀번호는 8~64자, 공백 없는 영문 · 숫자 · 특수문자로 제한했습니다. BCrypt가 입력의 앞 72바이트만 쓰기 때문입니다. 한글처럼 한 글자가 여러 바이트인 문자를 허용하면 64자 안에서도 이 한계를 넘을 수 있습니다.

테스트: `AuthServiceTest.가입하면_USER_권한과_암호화한_비밀번호로_저장한다`, `AuthServiceTest.없는_사용자도_비밀번호_비교를_한다`, `AuthApiTest.가입할_때_role을_보내도_관리자가_되지_않는다`, `AuthApiTest.정하지_않은_주소도_토큰이_없으면_401`, `JwtTokenProviderTest`(만료 · 다른 키 · 내용 변조 · 형식 오류)

---

## 배운 것

- **`catch (Exception e) { return null; }`은 버그를 숨긴다.** 1번은 "비밀번호가 틀림"처럼 보였지만, 실제로는 의존성 주입 문제였습니다. 예상한 실패만 잡고 나머지는 드러나게 둬야 합니다.
- **Spring은 `Map<String, X>` 주입을 "X 타입 Bean 모음"으로 해석한다.** Map 자체를 Bean으로 주고받는 대신 저장소 클래스로 감싸면 이런 오해가 생기지 않습니다.
- **필터에서 막힌 요청은 `@RestControllerAdvice`에 오지 않는다.** 401 · 403 응답은 Security 설정에서 따로 정해야 합니다.
- **테스트가 있었다면 1번은 첫날 잡혔다.** 지금은 "가입 → 로그인 → 토큰으로 접근" 흐름을 `AuthApiTest`가 매번 확인합니다.
