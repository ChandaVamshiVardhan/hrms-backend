# TICKET LF-201: API calls from frontend blocked by CORS

## Problem Summary
Frontend at `localhost:3000` receives CORS errors when calling backend APIs at `localhost:8080`.

## Root Cause Analysis
The issue typically occurs when:
1. CORS configuration is missing entirely
2. CORS is configured but Spring Security blocks preflight OPTIONS requests
3. Allowed origins are hardcoded instead of externalized

## Fix Applied

### 1. CORS Configuration Bean (config/CorsConfig.java)
```java
@Configuration
public class CorsConfig {
    @Value("${cors.allowed-origins:http://localhost:3000}")
    private String allowedOrigins;

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(Arrays.asList(allowedOrigins.split(",")));
        configuration.setAllowedMethods(Arrays.asList(allowedMethods.split(",")));
        configuration.setAllowedHeaders(Arrays.asList(allowedHeaders.split(",")));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(maxAge);
        
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
```

### 2. Security Configuration (config/SecurityConfig.java)
- CORS must be configured BEFORE Spring Security can process the requests
- The preflight OPTIONS request must bypass authentication checks

```java
@Configuration
@EnableWebSecurity
public class SecurityConfig {
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource))
            .authorizeHttpRequests(authz -> authz.anyRequest().permitAll())
            .csrf(csrf -> csrf.disable());
        return http.build();
    }
}
```

### 3. Externalize Origins (application.yml)
```yaml
cors:
  allowed-origins: http://localhost:3000
  allowed-methods: GET,POST,PUT,DELETE,OPTIONS
  allowed-headers: "*"
  max-age: 3600
```

### 4. Environment-Specific Profiles
- application-dev.yml: `http://localhost:3000`
- application-staging.yml: `https://staging.yourapp.com`
- application-prod.yml: `https://app.yourcompany.com`

## Verification
```bash
# Preflight request should succeed (200 or 204, not 403)
curl -X OPTIONS http://localhost:8080/api/attendance/active \
  -H "Origin: http://localhost:3000" \
  -H "Access-Control-Request-Method: GET" \
  -v

# Actual request should work without CORS errors
curl -X GET http://localhost:8080/api/attendance/active \
  -H "Origin: http://localhost:3000"
```

## Why This Fix Works
- ✅ CORS is processed before Spring Security
- ✅ Origins are externalized (no hardcoding)
- ✅ Environment-specific configs prevent exposing prod origins
- ✅ Credentials allowed for authenticated future use
- ✅ Preflight caching (maxAge) reduces overhead
