# 클래스 다이어그램 (SSAFY 챗봇 백엔드)

`src/main/java/com/ssafy/bot` 아래 모든 `.java` 파일을 박스 하나씩으로 표현한 클래스 다이어그램입니다.
레이어(패키지)별로 namespace로 묶었으며, 호출 의존성(Controller → Service → DAO → Domain)과
도메인 간 연관관계(FK 기반)를 함께 표시했습니다.

- 실선 화살표 `-->` : 객체 의존 / 호출 관계
- 점선 화살표 `..>` : 사용 · 반환 관계
- 다이아몬드 숫자 `"1" --> "0..*"` : 도메인 간 1:N 연관
- 스테레오타입 : `<<interface>>`, `<<enum>>`, `<<record>>`

```mermaid
classDiagram
    direction TB

    %% ================= ROOT =================
    class BotApplication {
        +main(String[] args)$
    }

    %% ================= CONTROLLER =================
    namespace controller {
        class AuthController {
            -AuthService authService
            +signup(SignupRequest) AuthResponse
            +login(LoginRequest) AuthResponse
            +kakaoAuthorizeUrl(String) KakaoAuthorizeUrlResponse
            +kakaoLogin(KakaoLoginRequest) AuthResponse
            +kakaoCallback(...) AuthResponse
            +refresh(RefreshTokenRequest) AuthResponse
            +logout(LogoutRequest) void
            +withdraw(String) void
        }
        class BotController {
            -BotService botService
            -JwtService jwtService
            -ChatSessionDao chatSessionDao
            -ChatMessagDao chatMessageDao
            -FeedbackDao feedbackDao
            -SuggestionDao suggestionDao
            +ask(...) AskResponse
            +sessions(...) List~ChatSessionResponse~
            +createSession(...) ChatSessionResponse
            +sessionMessages(...) List~ChatMessageResponse~
            +deleteSession(...) void
            +submitFeedback(FeedbackRequest) void
            +submitSuggestion(SuggestionRequest) void
            +clear(...) String
        }
    }

    %% ================= SERVICE =================
    namespace service {
        class AuthService {
            +signup(SignupRequest) AuthResponse
            +login(LoginRequest) AuthResponse
            +createKakaoAuthorizationUrl(String) String
            +loginWithKakao(String, String) AuthResponse
            +refresh(String) AuthResponse
            +logout(String) void
            +withdraw(String) void
        }
        class BotService {
            -ChatClient chatClient
            -DbChatMemory dbChatMemory
            +ask(String, Long, String) AskResponse
        }
        class UserService {
            -UserDao userDao
            -PasswordEncoder passwordEncoder
            +signup(SignupRequest) User
            +authenticate(String, String) User
            +findOrCreateKakaoUser(...) User
            +findActiveById(String) User
            +withdraw(String) void
        }
        class JwtService {
            +createAccessToken(User) String
            +verifyAndGetUserId(String) String
            +accessTokenExpirationSeconds() long
        }
        class RefreshTokenService {
            -RefreshTokenDao refreshTokenDao
            +issue(String) String
            +verifyAndGetUserId(String) String
            +revoke(String) void
            +revokeAllForUser(String) void
        }
        class KakaoOAuthService {
            -RestClient restClient
            -UserService userService
            +createAuthorizationUrl(String) String
            +login(String, String) User
        }
        class DbChatMemory {
            <<ChatMemory>>
            +add(String, List~Message~) void
            +get(String) List~Message~
            +clear(String) void
        }
        class GmsGeminiChatModel {
            <<ChatModel>>
            +call(Prompt) ChatResponse
        }
        class RagRetrievalService {
            +retrieve(String, int) List~RagReference~
        }
        class SsafyCrawlService {
            +crawl() String
        }
        class WebSearchService {
            +search(String) String
        }
    }

    %% ================= DAO (MyBatis) =================
    namespace dao {
        class UserDao {
            <<interface>>
            +insert(User) int
            +findActiveByEmail(String) Optional~User~
            +findActiveById(String) Optional~User~
            +softDelete(String) int
        }
        class SocialAccountDao {
            <<interface>>
            +insert(SocialAccount) int
            +findByUserId(String) List~SocialAccount~
            +updateTokens(SocialAccount) int
            +deleteById(Long) int
        }
        class RefreshTokenDao {
            <<interface>>
            +insert(RefreshToken) int
        }
        class ChatSessionDao {
            <<interface>>
            +insert(ChatSession) int
            +findById(Long) Optional~ChatSession~
            +findByUserId(String) List~ChatSession~
            +touch(Long) int
            +softDelete(Long) int
        }
        class ChatMessagDao {
            <<interface>>
            +insert(ChatMessage) int
            +findById(Long) Optional~ChatMessage~
            +findBySessionId(Long) List~ChatMessage~
            +findBySessionIdWithFeedback(Long) List~ChatMessage~
            +findByUserId(String) List~ChatMessage~
            +findOrphanByUserId(String) List~ChatMessage~
        }
        class FeedbackDao {
            <<interface>>
            +upsert(Feedback) int
            +findByMessageId(Long) List~Feedback~
        }
        class FeedbackStatsDao {
            <<interface>>
            +clearKindStats() void
            +aggregateByKind() int
            +clearSimilarityStats() void
            +aggregateBySimilarity() int
        }
        class QaReferenceDao {
            <<interface>>
            +insert(QaReference) int
            +insertBatch(List~QaReference~) int
            +findByMessageId(Long) List~QaReference~
            +deleteByMessageId(Long) int
        }
        class SuggestionDao {
            <<interface>>
            +insert(Suggestion) int
        }
    }

    %% ================= DOMAIN =================
    namespace domain {
        class User {
            +String userId
            +String password
            +String email
            +String nickname
            +AuthProvider authProvider
            +Instant createdAt
            +Instant deletedAt
            +isDeleted() boolean
        }
        class SocialAccount {
            +Long id
            +String userId
            +SocialProvider provider
            +String providerUserId
            +String accessToken
            +String refreshToken
            +Instant connectedAt
        }
        class RefreshToken {
            +Long tokenId
            +String userId
            +String tokenHash
            +Instant expiresAt
            +Instant createdAt
            +Instant revokedAt
        }
        class ChatSession {
            +Long sessionId
            +String userId
            +String title
            +Instant createdAt
            +Instant updatedAt
            +Instant deletedAt
        }
        class ChatMessage {
            +Long messageId
            +Long sessionId
            +String userId
            +MessageRole role
            +String content
            +String modelName
            +Float similarityScore
            +Instant createdAt
            +FeedbackRating feedbackRating
            +FeedbackReason feedbackReason
        }
        class Feedback {
            +Long id
            +Long messageId
            +String userId
            +FeedbackRating rating
            +FeedbackReason reason
            +String comment
            +Instant createdAt
        }
        class QaReference {
            +Long id
            +Long messageId
            +String source
            +ReferenceKind kind
            +String question
            +String answer
            +String answerSpeaker
            +String answerTime
            +String cohort
            +Float similarity
            +Short rank
        }
        class Suggestion {
            +Long id
            +String userId
            +SuggestionCategory category
            +String content
            +String contact
            +SuggestionStatus status
            +Instant createdAt
        }
        class AuthProvider {
            <<enum>>
            LOCAL
            KAKAO
            HYBRID
        }
        class SocialProvider {
            <<enum>>
            KAKAO
        }
        class MessageRole {
            <<enum>>
            USER
            MODEL
            SYSTEM
        }
        class FeedbackRating {
            <<enum>>
            LIKE
            DISLIKE
        }
        class FeedbackReason {
            <<enum>>
            NOT_FOUND
            WRONG_ANSWER
            UNCLEAR_SOURCE
            LOW_TRUST
        }
        class ReferenceKind {
            <<enum>>
            CRAWL
            QA
            DOC
            WEB
            LLM
        }
        class SuggestionCategory {
            <<enum>>
            FEATURE
            BUG
            CONTENT
            ETC
        }
        class SuggestionStatus {
            <<enum>>
            OPEN
            REVIEWED
            DONE
        }
    }

    %% ================= DTO =================
    namespace dto {
        class SignupRequest {
            <<record>>
            +String email
            +String password
            +String nickname
        }
        class LoginRequest {
            <<record>>
            +String email
            +String password
        }
        class KakaoLoginRequest {
            <<record>>
            +String code
            +String redirectUri
        }
        class LogoutRequest {
            <<record>>
            +String refreshToken
        }
        class RefreshTokenRequest {
            <<record>>
            +String refreshToken
        }
        class FeedbackRequest {
            <<record>>
            +Long messageId
            +String rating
            +String reason
            +String comment
        }
        class SuggestionRequest {
            <<record>>
            +String category
            +String content
            +String contact
        }
        class RagRequest {
            <<record>>
            +String query
            +int nResults
        }
        class AuthResponse {
            <<record>>
            +String userId
            +String email
            +String nickname
            +String authProvider
            +Instant createdAt
            +String tokenType
            +String accessToken
            +String refreshToken
            +long accessTokenExpiresIn
            +long refreshTokenExpiresIn
            +from(...)$ AuthResponse
        }
        class SignupResponse {
            <<record>>
            +String userId
            +String email
            +String nickname
            +String authProvider
            +Instant createdAt
            +String tokenType
            +String accessToken
            +from(User, String)$ SignupResponse
        }
        class AskResponse {
            <<record>>
            +Long messageId
            +String answer
            +String source
        }
        class ChatSessionResponse {
            <<record>>
            +Long sessionId
            +String title
            +Instant createdAt
            +Instant updatedAt
            +from(ChatSession)$ ChatSessionResponse
        }
        class ChatMessageResponse {
            <<record>>
            +Long messageId
            +Long sessionId
            +String role
            +String content
            +String rating
            +String reason
            +Instant createdAt
            +from(ChatMessage)$ ChatMessageResponse
        }
        class KakaoAuthorizeUrlResponse {
            <<record>>
            +String authorizationUrl
        }
        class RagReference {
            <<record>>
            +String kind
            +String source
            +Double similarity
            +String question
            +String answer
            +String answerSpeaker
        }
        class RetrieveResponse {
            <<record>>
            +List~RagReference~ candidates
        }
    }

    %% ================= CONFIG =================
    namespace config {
        class AiConfig {
            +chatClient(GmsGeminiChatModel) ChatClient
        }
        class RestClientConfig {
            +customRestClient() RestClient
        }
        class WebConfig {
            <<WebMvcConfigurer>>
            +addViewControllers(ViewControllerRegistry) void
            +addCorsMappings(CorsRegistry) void
        }
    }

    %% ================= BATCH =================
    namespace batch {
        class FeedbackAggregationBatchConfig {
            +feedbackAggregationJob(...) Job
            +aggregateFeedbackStatsStep(...) Step
        }
        class FeedbackAggregationScheduler {
            -JobLauncher jobLauncher
            -Job feedbackAggregationJob
            +runDaily() void
            +run() void
        }
        class FeedbackAggregationTasklet {
            <<Tasklet>>
            -FeedbackStatsDao feedbackStatsDao
            +execute(...) RepeatStatus
        }
    }

    %% ================= EXCEPTION =================
    namespace exception {
        class ApiExceptionHandler {
            +handleDuplicateEmail(...) ErrorResponse
            +handleInvalidCredentials(...) ErrorResponse
            +handleInvalidRefreshToken(...) ErrorResponse
            +handleUnauthorized(...) ErrorResponse
            +handleKakaoLogin(...) ErrorResponse
            +handleValidation(...) ErrorResponse
        }
        class DuplicateEmailException
        class InvalidCredentialsException
        class InvalidRefreshTokenException
        class KakaoLoginException
        class UnauthorizedException
    }

    %% ===== Controller -> Service / DAO =====
    AuthController --> AuthService
    BotController --> BotService
    BotController --> JwtService
    BotController --> ChatSessionDao
    BotController --> ChatMessagDao
    BotController --> FeedbackDao
    BotController --> SuggestionDao

    %% ===== Service -> Service / DAO =====
    AuthService --> UserService
    AuthService --> UserDao
    AuthService --> JwtService
    AuthService --> RefreshTokenService
    AuthService --> KakaoOAuthService
    UserService --> UserDao
    RefreshTokenService --> RefreshTokenDao
    KakaoOAuthService --> UserService
    BotService --> DbChatMemory
    BotService --> SsafyCrawlService
    BotService --> RagRetrievalService
    BotService --> WebSearchService
    BotService --> ChatMessagDao
    BotService --> QaReferenceDao
    BotService --> ChatSessionDao
    DbChatMemory --> ChatMessagDao

    %% ===== Config / Batch =====
    AiConfig ..> GmsGeminiChatModel
    FeedbackAggregationBatchConfig --> FeedbackAggregationTasklet
    FeedbackAggregationScheduler --> FeedbackAggregationBatchConfig
    FeedbackAggregationTasklet --> FeedbackStatsDao

    %% ===== DAO -> Domain =====
    UserDao ..> User
    SocialAccountDao ..> SocialAccount
    RefreshTokenDao ..> RefreshToken
    ChatSessionDao ..> ChatSession
    ChatMessagDao ..> ChatMessage
    FeedbackDao ..> Feedback
    QaReferenceDao ..> QaReference
    SuggestionDao ..> Suggestion

    %% ===== Domain associations (FK) =====
    User "1" --> "0..*" SocialAccount
    User "1" --> "0..*" RefreshToken
    User "1" --> "0..*" ChatSession
    User "1" --> "0..*" Suggestion
    User "1" --> "0..*" Feedback
    ChatSession "1" --> "0..*" ChatMessage
    ChatMessage "1" --> "0..1" Feedback
    ChatMessage "1" --> "0..*" QaReference

    %% ===== Exception hierarchy =====
    RuntimeException <|-- DuplicateEmailException
    RuntimeException <|-- InvalidCredentialsException
    RuntimeException <|-- InvalidRefreshTokenException
    RuntimeException <|-- KakaoLoginException
    RuntimeException <|-- UnauthorizedException
```

## 클래스 목록 (패키지별)

| 패키지 | 클래스 |
|--------|--------|
| (root) | BotApplication |
| controller | AuthController, BotController |
| service | AuthService, BotService, UserService, JwtService, RefreshTokenService, KakaoOAuthService, DbChatMemory, GmsGeminiChatModel, RagRetrievalService, SsafyCrawlService, WebSearchService |
| dao | UserDao, SocialAccountDao, RefreshTokenDao, ChatSessionDao, ChatMessagDao, FeedbackDao, FeedbackStatsDao, QaReferenceDao, SuggestionDao |
| domain | User, SocialAccount, RefreshToken, ChatSession, ChatMessage, Feedback, QaReference, Suggestion |
| domain (enum) | AuthProvider, SocialProvider, MessageRole, FeedbackRating, FeedbackReason, ReferenceKind, SuggestionCategory, SuggestionStatus |
| dto | SignupRequest, LoginRequest, KakaoLoginRequest, LogoutRequest, RefreshTokenRequest, FeedbackRequest, SuggestionRequest, RagRequest, AuthResponse, SignupResponse, AskResponse, ChatSessionResponse, ChatMessageResponse, KakaoAuthorizeUrlResponse, RagReference, RetrieveResponse |
| config | AiConfig, RestClientConfig, WebConfig |
| batch | FeedbackAggregationBatchConfig, FeedbackAggregationScheduler, FeedbackAggregationTasklet |
| exception | ApiExceptionHandler, DuplicateEmailException, InvalidCredentialsException, InvalidRefreshTokenException, KakaoLoginException, UnauthorizedException |
