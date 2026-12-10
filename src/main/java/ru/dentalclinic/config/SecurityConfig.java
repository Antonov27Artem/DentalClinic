package ru.dentalclinic.config;

import javax.sql.DataSource;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.JdbcUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

@Configuration
public class SecurityConfig {

    @Bean
    JdbcUserDetailsManager jdbcUserDetailsManager(DataSource dataSource) {
        JdbcUserDetailsManager manager = new JdbcUserDetailsManager(dataSource) {
            @Override
            public org.springframework.security.core.userdetails.UserDetails loadUserByUsername(String username) {
                // Use the stored login for roles, patient profiles and session checks.
                // Preserve exact matches for older accounts; do not guess when case variants collide.
                var matches = getJdbcTemplate().queryForList(
                        "select username from users where lower(username) = lower(?)", String.class, username);
                String storedUsername = matches.contains(username) ? username
                        : matches.size() == 1 ? matches.get(0) : null;
                if (storedUsername == null) {
                    throw new org.springframework.security.core.userdetails.UsernameNotFoundException("User not found");
                }
                return super.loadUserByUsername(storedUsername);
            }
        };
        manager.setUsersByUsernameQuery(
                "select username, password, enabled from users where username = ?");
        manager.setAuthoritiesByUsernameQuery(
                "select username, authority from authorities where username = ?");
        return manager;
    }

    @Bean
    AuthenticationSuccessHandler roleBasedSuccessHandler(JdbcUserDetailsManager users) {
        return (request, response, authentication) -> {
            request.getSession().setAttribute("clinic.login.passwordHash", users.loadUserByUsername(authentication.getName()).getPassword());
            boolean patient = authentication.getAuthorities().stream()
                    .anyMatch(authority -> authority.getAuthority().equals("ROLE_PATIENT"));
            response.sendRedirect(request.getContextPath() + (patient ? "/portal" : "/"));
        };
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http, AuthenticationSuccessHandler successHandler, JdbcUserDetailsManager users) throws Exception {
        http.addFilterBefore(new org.springframework.web.filter.OncePerRequestFilter() {
            @Override protected void doFilterInternal(jakarta.servlet.http.HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response, jakarta.servlet.FilterChain chain) throws jakarta.servlet.ServletException, java.io.IOException {
                var session=request.getSession(false);
                var authentication=org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
                // Only real login sessions have this marker; anonymous and test-injected contexts are unaffected.
                if(session!=null && authentication!=null && session.getAttribute("clinic.login.passwordHash") instanceof String hash) {
                    boolean valid;
                    try {
                        var current=users.loadUserByUsername(authentication.getName());
                        valid=current.isEnabled() && hash.equals(current.getPassword()) && new java.util.HashSet<>(current.getAuthorities()).equals(new java.util.HashSet<>(authentication.getAuthorities()));
                    } catch(org.springframework.security.core.userdetails.UsernameNotFoundException ex) { valid=false; }
                    if(!valid) {
                        org.springframework.security.core.context.SecurityContextHolder.clearContext();
                        session.invalidate();
                        response.sendRedirect(request.getContextPath()+"/login?expired"); return;
                    }
                }
                chain.doFilter(request,response);
            }
        }, org.springframework.security.web.access.intercept.AuthorizationFilter.class);
        return http.authorizeHttpRequests(auth -> auth
                        .requestMatchers("/login", "/register", "/css/**", "/js/**", "/images/**",
                                "/uploads/doctors/**", "/error", "/error/**", "/favicon.ico",
                                "/health/database").permitAll()
                        .requestMatchers("/portal/**").hasRole("PATIENT")
                        .requestMatchers("/medical-records/**").hasAnyRole("ADMIN", "REGISTRAR", "DOCTOR", "PATIENT")
                        .requestMatchers("/clinic").authenticated()
                        .requestMatchers(HttpMethod.GET, "/patients/new", "/patients/*/edit", "/patients/*/policy")
                                .hasAnyRole("ADMIN", "REGISTRAR")
                        .requestMatchers(HttpMethod.POST, "/patients", "/patients/*/delete", "/patients/*/policy")
                                .hasAnyRole("ADMIN", "REGISTRAR")
                        .requestMatchers("/reception/**").hasAnyRole("ADMIN", "REGISTRAR")
                        .requestMatchers("/doctor/appointments/**").hasAnyRole("ADMIN", "DOCTOR")
                        .requestMatchers("/admin/**", "/users/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/schedule/**").hasAnyRole("ADMIN", "REGISTRAR", "DOCTOR")
                        .requestMatchers(HttpMethod.POST, "/schedule/**").hasAnyRole("ADMIN", "REGISTRAR", "DOCTOR")
                        // Пациентам доступны публичные каталоги врачей и услуг,
                        // но управление ими остаётся только у администратора.
                        .requestMatchers(HttpMethod.GET, "/", "/doctors", "/services")
                                .authenticated()
                        .requestMatchers("/services", "/services/**").hasRole("ADMIN")
                        .requestMatchers("/doctors", "/doctors/**").hasRole("ADMIN")
                        .requestMatchers("/patients/**", "/appointments/**")
                                .hasAnyRole("ADMIN", "REGISTRAR", "DOCTOR")
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login")
                        .successHandler(successHandler)
                        .failureUrl("/login?error")
                        .permitAll())
                .logout(logout -> logout.logoutSuccessUrl("/login?logout").permitAll())
                .exceptionHandling(ex -> ex.accessDeniedPage("/error/403"))
                .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }
}
