package com.hamsetech.hamsetech.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
public class CorsConfig {

    private final List<String> allowedOriginPatterns;

    public CorsConfig(@Value("${app.cors.allowed-origins:http://localhost:*,http://127.0.0.1:*}") String allowedOrigins) {
        this.allowedOriginPatterns = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();
    }

    /**
     * WebMvcConfigurer 대신 CorsConfigurationSource 빈으로 등록한다.
     *
     * MVC 설정에만 두면 컨트롤러까지 내려간 요청(200/OPTIONS)에는 CORS 헤더가 붙지만,
     * SecurityFilterChain이 먼저 끊는 401/403(예: 비로그인 /api/users/me) 응답에는
     * Access-Control-Allow-Origin이 빠져 브라우저가 CORS 오류로 처리한다.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        // 로컬 개발 서버의 포트는 매번 달라질 수 있으므로 localhost만
        // 포트 와일드카드를 허용한다. LAN 주소는 설정에 정확히 추가해야 한다.
        configuration.setAllowedOriginPatterns(allowedOriginPatterns);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(1800L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }
}


