package devintel.config;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {
  @Bean
  PasswordEncoder passwordEncoder() {
    return Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
  }

  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    http.authorizeHttpRequests(
            access ->
                access
                    .dispatcherTypeMatchers(DispatcherType.ERROR)
                    .permitAll()
                    .requestMatchers(
                        "/login.html",
                        "/login.css",
                        "/login.js",
                        "/devintel.svg",
                        "/auth/csrf",
                        "/auth/register")
                    .permitAll()
                    .anyRequest()
                    .authenticated())
        .sessionManagement(session -> session.sessionFixation(fixation -> fixation.newSession()))
        .requestCache(cache -> cache.disable())
        .exceptionHandling(
            errors ->
                errors.authenticationEntryPoint(
                    (request, response, failure) -> {
                      if (request.getRequestURI().startsWith("/api/")) {
                        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                      } else {
                        response.sendRedirect("/login.html");
                      }
                    }))
        .formLogin(
            login ->
                login
                    .loginPage("/login.html")
                    .loginProcessingUrl("/auth/login")
                    .successHandler(
                        (request, response, user) ->
                            response.setStatus(HttpServletResponse.SC_NO_CONTENT))
                    .failureHandler(
                        (request, response, failure) ->
                            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED))
                    .permitAll())
        .logout(
            logout ->
                logout
                    .logoutUrl("/auth/logout")
                    .deleteCookies("JSESSIONID")
                    .logoutSuccessHandler(
                        (request, response, user) ->
                            response.setStatus(HttpServletResponse.SC_NO_CONTENT)));
    return http.build();
  }
}
