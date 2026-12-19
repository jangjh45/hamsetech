package com.hamsetech.hamsetech.security;

import com.hamsetech.hamsetech.admin.AdminLogRepository;
import com.hamsetech.hamsetech.admin.AdminLogService;
import com.hamsetech.hamsetech.admin.AdminPasswordResetService;
import com.hamsetech.hamsetech.admin.AdminReadLogRepository;
import com.hamsetech.hamsetech.admin.AdminController;
import com.hamsetech.hamsetech.admin.performance.PerformanceMetricsController;
import com.hamsetech.hamsetech.admin.performance.PerformanceMetricsService;
import com.hamsetech.hamsetech.admin.performance.PerformanceHistoryService;
import com.hamsetech.hamsetech.admin.performance.PerformanceHistoryResponse;
import com.hamsetech.hamsetech.admin.performance.PerformanceAlertSettingsService;
import com.hamsetech.hamsetech.admin.performance.PerformanceAlertService;
import com.hamsetech.hamsetech.admin.performance.PerformanceEndpointHistoryService;
import com.hamsetech.hamsetech.admin.performance.PerformanceEndpointSort;
import com.hamsetech.hamsetech.admin.performance.ApiPerformanceMetric;
import com.hamsetech.hamsetech.admin.performance.PerformanceSnapshot;
import com.hamsetech.hamsetech.admin.performance.PerformanceThresholds;
import com.hamsetech.hamsetech.auth.AuthController;
import com.hamsetech.hamsetech.config.CorsConfig;
import com.hamsetech.hamsetech.config.SecurityConfig;
import com.hamsetech.hamsetech.notice.NoticeController;
import com.hamsetech.hamsetech.notice.NoticeCommentDto;
import com.hamsetech.hamsetech.notice.NoticeService;
import com.hamsetech.hamsetech.user.UserAccountRepository;
import com.hamsetech.hamsetech.user.UserAccount;
import com.hamsetech.hamsetech.user.UserStatus;
import com.hamsetech.hamsetech.user.UserWithdrawalService;
import com.hamsetech.hamsetech.work.OvertimeRecordController;
import com.hamsetech.hamsetech.work.OvertimeRecordService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;
import java.time.Instant;
import java.util.function.Supplier;

import static org.mockito.ArgumentMatchers.anyString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * 인증·인가 규칙의 회귀 테스트.
 *
 * 이 파일이 존재하는 이유는 SecurityConfig의 주석에 적혀 있다 — @EnableMethodSecurity가
 * 빠져 있던 동안 컨트롤러의 @PreAuthorize가 전부 무효였고, 관리자 전용 엔드포인트를
 * 일반 사용자가 그대로 호출할 수 있었다. 그 사고를 다시 잡아낼 장치가 없었다.
 *
 * 진짜 SecurityConfig와 진짜 컨트롤러 매핑을 함께 올려, 필터 체인이 실제 경로에
 * 어떻게 걸리는지를 검증한다. 서비스·리포지토리는 목이라 DB가 필요 없다.
 *
 * 요청에 .with(testSecurityContext()) 를 붙인다. Boot 4에서 @WithMockUser 하나로는
 * MockMvc 요청에 인증이 실리지 않는다. Boot 3.5까지 자동으로 걸려 있던
 * springSecurity() MockMvc 설정이 모듈 분해 과정에서 없어졌고, 시큐리티 필터 체인은
 * 이제 SecurityContextHolder 가 아니라 요청에서 SecurityContext 를 읽는다.
 * testSecurityContext() 가 @WithMockUser 가 심어 둔 인증을 요청으로 옮긴다.
 * 익명 요청을 검증하는 테스트에는 붙이지 않는다.
 */
@WebMvcTest(controllers = {NoticeController.class, AdminController.class, AuthController.class,
        PerformanceMetricsController.class,
        OvertimeRecordController.class})
@Import({SecurityConfig.class, CorsConfig.class, SessionAuthenticationFilter.class})
@ActiveProfiles("test")
class SecurityRulesTest {

    /** 테스트 사용자 인증과 CSRF 토큰을 함께 붙인다. GET에서도 CSRF 토큰은 무해하다. */
    private static RequestPostProcessor testSecurityContext() {
        return request -> {
            var authenticated = org.springframework.security.test.web.servlet.request
                    .SecurityMockMvcRequestPostProcessors.testSecurityContext().postProcessRequest(request);
            return csrf().postProcessRequest(authenticated);
        };
    }

    @Autowired
    private MockMvc mvc;

    // 테스트 컨텍스트 principal은 SessionPrincipal이 아니므로 필터가 DB 재검증을 건너뛴다.
    @MockitoBean private NoticeService noticeService;
    @MockitoBean private OvertimeRecordService overtimeRecordService;
    @MockitoBean private UserAccountRepository userAccountRepository;
    @MockitoBean private AdminLogRepository adminLogRepository;
    @MockitoBean private AdminReadLogRepository adminReadLogRepository;
    @MockitoBean private UserWithdrawalService userWithdrawalService;
    @MockitoBean private AdminPasswordResetService adminPasswordResetService;
    @MockitoBean private AdminLogService adminLogService;
    @MockitoBean private LoginAttemptService loginAttemptService;
    @MockitoBean private PerformanceMetricsService performanceMetricsService;
    @MockitoBean private PerformanceHistoryService performanceHistoryService;
    @MockitoBean private PerformanceEndpointHistoryService performanceEndpointHistoryService;
    @MockitoBean private PerformanceAlertSettingsService performanceAlertSettingsService;
    @MockitoBean private PerformanceAlertService performanceAlertService;
    @MockitoBean private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    @BeforeEach
    void runLoginInsideTestLock() {
        org.mockito.Mockito.when(loginAttemptService.withLoginLock(
                anyString(), org.mockito.ArgumentMatchers.<Supplier<Object>>any()))
                .thenAnswer(invocation -> ((Supplier<?>) invocation.getArgument(1)).get());
    }

    // ── 인증되지 않은 요청 ────────────────────────────────────────────

    @Test
    @DisplayName("익명 요청은 403이 아니라 401을 받는다")
    void anonymousRequestGets401() throws Exception {
        // 기본 동작은 익명 요청에 403을 주는데, 그러면 클라이언트가 "세션 만료"와
        // "권한 거부"를 상태 코드로 구분할 수 없다. HttpStatusEntryPoint 설정이 살아 있어야 한다.
        mvc.perform(get("/api/notices"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("익명 401 응답에도 허용된 Origin의 CORS 헤더가 포함된다")
    void anonymous401IncludesCorsHeaders() throws Exception {
        mvc.perform(get("/api/notices").header("Origin", "http://localhost:5173"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }

    @Test
    @DisplayName("CSRF 실패 403 응답에도 허용된 Origin의 CORS 헤더가 포함된다")
    void csrf403IncludesCorsHeaders() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .header("Origin", "http://localhost:5173")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"kim\",\"password\":\"secret12\"}"))
                .andExpect(status().isForbidden())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }

    @Test
    @DisplayName("익명 요청은 관리자 경로에서도 401을 받는다")
    void anonymousAdminRequestGets401() throws Exception {
        mvc.perform(get("/api/admin/users"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("익명 사용자는 성능 지표를 조회할 수 없다")
    void anonymousUserCannotReadPerformanceMetrics() throws Exception {
        mvc.perform(get("/api/admin/performance"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("익명 사용자는 성능 추이도 조회할 수 없다")
    void anonymousUserCannotReadPerformanceHistory() throws Exception {
        mvc.perform(get("/api/admin/performance/history").param("range", "1h"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("CSRF 토큰 없는 쓰기 요청은 컨트롤러에 도달하지 않는다")
    void rejectsWriteWithoutCsrfToken() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"kim\",\"password\":\"secret12\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }

    // ── 로그인은 됐지만 권한이 없는 요청 ──────────────────────────────

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("일반 사용자의 관리자 경로 접근은 code=FORBIDDEN이 실린 403이다")
    void userCannotReachAdminApi() throws Exception {
        // code를 빼먹으면 client.ts가 이 403을 세션 만료로 오인해
        // 멀쩡히 로그인한 사용자를 로그아웃시킨다.
        mvc.perform(get("/api/admin/users").with(testSecurityContext()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("일반 사용자는 성능 지표를 조회할 수 없다")
    void regularUserCannotReadPerformanceMetrics() throws Exception {
        mvc.perform(get("/api/admin/performance").with(testSecurityContext()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("일반 사용자는 성능 경고 기준을 수정할 수 없다")
    void regularUserCannotUpdatePerformanceThresholds() throws Exception {
        mvc.perform(put("/api/admin/performance/thresholds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"p95LatencyMs":1500,"errorRatePercent":1,"heapUsedPercent":85,
                                 "dbPoolUsedPercent":80,"containerMemoryUsedPercent":85,"systemCpuPercent":90,
                                 "systemMemoryUsedPercent":90,"uploadStorageFreePercent":10}
                                """)
                        .with(testSecurityContext()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("일반 사용자는 성능 추이를 조회할 수 없다")
    void regularUserCannotReadPerformanceHistory() throws Exception {
        mvc.perform(get("/api/admin/performance/history").param("range", "1h")
                        .with(testSecurityContext()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("일반 사용자는 느린 API 이력을 조회할 수 없다")
    void regularUserCannotReadSlowEndpointHistory() throws Exception {
        mvc.perform(get("/api/admin/performance/endpoints").param("range", "24h").param("sort", "errors")
                        .with(testSecurityContext()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("관리자는 기간과 정렬 기준을 지정해 느린 API 이력을 조회할 수 있다")
    void adminCanReadSlowEndpointHistory() throws Exception {
        org.mockito.Mockito.when(performanceEndpointHistoryService.endpoints(
                PerformanceMetricsController.PerformanceRange.ONE_DAY, PerformanceEndpointSort.ERROR_RATE))
                .thenReturn(java.util.List.of(new ApiPerformanceMetric(
                        "GET", "/api/notices/{id}", 12, 2, 16.7, 45.0, 120.0, 150.0)));

        mvc.perform(get("/api/admin/performance/endpoints").param("range", "24h").param("sort", "errors")
                        .with(testSecurityContext()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].path").value("/api/notices/{id}"))
                .andExpect(jsonPath("$[0].errorRatePercent").value(16.7));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("관리자는 성능 지표를 조회할 수 있다")
    void adminCanReadPerformanceMetrics() throws Exception {
        org.mockito.Mockito.when(performanceMetricsService.snapshot()).thenReturn(
                new PerformanceSnapshot(Instant.parse("2026-10-12T00:00:00Z"),
                        5, 20, 1, 1.0, 5.0, 12.0, 10.0, 20.0, 25.0,
                        100.0, 200.0, 2.0, 1.0, 0.0, 5.0,
                        20.0, 40.0, 1.0, 2.0, 128.0, 256.0, 512.0, 1024.0,
                        1000.0, 2000.0));

        mvc.perform(get("/api/admin/performance").with(testSecurityContext()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.current.requestsPerSecond").value(1.0))
                .andExpect(jsonPath("$.current.p95LatencyMs").value(20.0));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("관리자는 성능 경고 기준을 수정할 수 있다")
    void adminCanUpdatePerformanceThresholds() throws Exception {
        PerformanceThresholds expected = new PerformanceThresholds(1500, 1, 85, 80, 85, 90, 90, 10);
        org.mockito.Mockito.when(performanceAlertSettingsService.update(
                org.mockito.ArgumentMatchers.any(PerformanceThresholds.class), anyString()))
                .thenReturn(expected);

        mvc.perform(put("/api/admin/performance/thresholds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"p95LatencyMs":1500,"errorRatePercent":1,"heapUsedPercent":85,
                                 "dbPoolUsedPercent":80,"containerMemoryUsedPercent":85,"systemCpuPercent":90,
                                 "systemMemoryUsedPercent":90,"uploadStorageFreePercent":10}
                                """)
                        .with(testSecurityContext()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.p95LatencyMs").value(1500));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("관리자는 기간별 성능 추이를 조회할 수 있다")
    void adminCanReadPerformanceHistory() throws Exception {
        org.mockito.Mockito.when(performanceHistoryService.history(
                PerformanceMetricsController.PerformanceRange.ONE_HOUR))
                .thenReturn(new PerformanceHistoryResponse("1h", Instant.parse("2026-10-12T01:00:00Z"),
                        Instant.parse("2026-10-12T00:00:00Z"), 30, java.util.List.of()));

        mvc.perform(get("/api/admin/performance/history").param("range", "1h")
                        .with(testSecurityContext()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.range").value("1h"))
                .andExpect(jsonPath("$.retentionDays").value(30));
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("일반 사용자는 공지를 작성할 수 없다 — @EnableMethodSecurity 회귀 방지")
    void userCannotCreateNotice() throws Exception {
        // 이 테스트가 잡는 사고: SecurityConfig에서 @EnableMethodSecurity가 사라지면
        // @PreAuthorize가 조용히 무시된다. 여기서는 경로 규칙이 한 번 더 막지만,
        // 두 겹이 모두 살아 있는지 확인하는 것이 목적이다.
        mvc.perform(post("/api/notices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"t\",\"content\":\"c\"}")
                        .with(testSecurityContext()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("일반 사용자는 공지를 삭제할 수 없다")
    void userCannotDeleteNotice() throws Exception {
        mvc.perform(delete("/api/notices/1").with(testSecurityContext()))
                .andExpect(status().isForbidden());
    }

    // ── @PreAuthorize만으로 보호되는 곳 ──────────────────────────────

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("일반 사용자는 잔업 전체 목록을 볼 수 없다 — @EnableMethodSecurity 회귀 방지")
    void userCannotListAllOvertimeRecords() throws Exception {
        // 이 경로는 SecurityConfig에 규칙이 없다. 오직 컨트롤러의 @PreAuthorize만이
        // 막고 있으므로, @EnableMethodSecurity가 빠지면 이 테스트가 바로 깨진다.
        // (공지 작성은 경로 규칙이 이중으로 막고 있어 같은 사고를 잡지 못한다.)
        mvc.perform(get("/api/overtime-records").with(testSecurityContext()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("일반 사용자는 잔업을 일괄 등록할 수 없다")
    void userCannotBulkCreateOvertimeRecords() throws Exception {
        mvc.perform(post("/api/overtime-records/bulk")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\":[1],\"workDate\":\"2026-08-31\",\"type\":\"OVERTIME\"}")
                        .with(testSecurityContext()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("관리자는 잔업 전체 목록을 볼 수 있다")
    void adminCanListAllOvertimeRecords() throws Exception {
        // 위 두 테스트가 "전부 막혀서" 통과하는 것이 아님을 확인한다.
        mvc.perform(get("/api/overtime-records").with(testSecurityContext()))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("관리자는 사용자 로그인 잠금을 해제할 수 있다")
    void adminCanUnlockLogin() throws Exception {
        UserAccount target = new UserAccount();
        target.setUsername("kim");
        target.setStatus(UserStatus.APPROVED);
        org.mockito.Mockito.when(userAccountRepository.findById(1L)).thenReturn(Optional.of(target));
        org.mockito.Mockito.when(loginAttemptService.unlock("kim")).thenReturn(true);

        mvc.perform(post("/api/admin/users/1/unlock-login").with(testSecurityContext()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unlocked").value(true));

        org.mockito.Mockito.verify(loginAttemptService).unlock("kim");
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("일반 사용자는 관리자 로그인 잠금 해제 API를 호출할 수 없다")
    void userCannotUnlockLogin() throws Exception {
        mvc.perform(post("/api/admin/users/1/unlock-login").with(testSecurityContext()))
                .andExpect(status().isForbidden());
    }

    // ── 경로 매처의 경계 ──────────────────────────────────────────────

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("댓글 삭제는 공지 삭제 규칙에 걸리지 않는다")
    void userCanReachCommentDeletion() throws Exception {
        // SecurityConfig의 "/api/notices/*"는 한 세그먼트만 매치해야 한다.
        // 이게 "/**"로 바뀌면 일반 사용자가 자기 댓글도 못 지운다.
        org.mockito.Mockito.doNothing().when(noticeService).deleteComment(1L, 2L);

        mvc.perform(delete("/api/notices/1/comments/2").with(testSecurityContext()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(true));
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("일반 사용자는 인증된 댓글 수정 API까지 도달한다")
    void userCanReachCommentUpdate() throws Exception {
        org.mockito.Mockito.when(noticeService.updateComment(1L, 2L, "수정된 댓글"))
                .thenReturn(new NoticeCommentDto(2L, "수정된 댓글", "kim", "김철수", null,
                        null, java.time.Instant.parse("2026-10-10T10:00:00Z"),
                        java.time.Instant.parse("2026-10-10T11:00:00Z")));

        mvc.perform(put("/api/notices/1/comments/2")
                        .with(testSecurityContext())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"수정된 댓글\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("수정된 댓글"));
    }

    // ── 인증 없이 열려 있어야 하는 곳 ─────────────────────────────────

    @Test
    @DisplayName("로그인 엔드포인트는 인증 없이 도달한다")
    void loginIsPubliclyReachable() throws Exception {
        // 401/403이 아니면 시큐리티를 통과해 컨트롤러까지 갔다는 뜻이다.
        // 본문까지 확인해야 "시큐리티가 막은 401"과 구분된다. 이 메시지는
        // 컨트롤러까지 도달했을 때만 나온다.
        mvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"kim\",\"password\":\"secret12\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("아이디 또는 비밀번호가 올바르지 않습니다."));
    }

    // ── 제거된 엔드포인트 ─────────────────────────────────────────────

    @Test
    @DisplayName("아이디+이메일만으로 비밀번호를 바꾸던 엔드포인트는 존재하지 않는다")
    void identityResetEndpointIsGone() throws Exception {
        // 인증 없이 호출 가능하고 이메일 소유를 확인하지 않아 계정 탈취 경로였다.
        // 되살아나면 이 테스트가 깨진다.
        mvc.perform(post("/api/auth/reset-by-identity")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"kim\",\"email\":\"kim@example.com\",\"newPassword\":\"newpass12\"}"))
                .andExpect(status().isNotFound());
    }
}
