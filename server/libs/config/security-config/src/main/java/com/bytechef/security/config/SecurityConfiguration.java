/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.security.config;

import static org.springframework.security.config.Customizer.withDefaults;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.config.ApplicationProperties.Security;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.web.authentication.CredentialType;
import com.bytechef.platform.security.web.config.AuthorizeHttpRequestContributor;
import com.bytechef.platform.security.web.config.OAuth2LoginCustomizer;
import com.bytechef.platform.security.web.config.Saml2LoginCustomizer;
import com.bytechef.platform.security.web.config.SecurityConfigurerContributor;
import com.bytechef.platform.security.web.config.SpaWebFilterContributor;
import com.bytechef.platform.security.web.configurer.ApiKeyAuthenticationManagerFactory;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.web.filter.CookieCsrfFilter;
import com.bytechef.security.web.filter.CsrfCookieIssuingFilter;
import com.bytechef.security.web.filter.DeactivatedUserFilter;
import com.bytechef.security.web.filter.SpaWebFilter;
import com.bytechef.security.web.filter.TwoFactorVerificationFilter;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.micrometer.observation.ObservationRegistry;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.apache.commons.lang3.Strings;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationEventPublisher;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.authentication.builders.AuthenticationManagerBuilder;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.access.CompositeAccessDeniedHandler;
import org.springframework.security.web.access.ObservationMarkingAccessDeniedHandler;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.rememberme.RememberMeAuthenticationFilter;
import org.springframework.security.web.authentication.www.BasicAuthenticationEntryPoint;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.HeaderWriter;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.security.web.header.writers.frameoptions.XFrameOptionsHeaderWriter;
import org.springframework.security.web.header.writers.frameoptions.XFrameOptionsHeaderWriter.XFrameOptionsMode;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * @author Ivica Cardic
 */
@Configuration
@EnableMethodSecurity(securedEnabled = true)
@Profile("!liquibase")
public class SecurityConfiguration {

    private static final String CSRF_REJECTED_HEADER = "X-CSRF-Rejected";

    private final AuthenticationFailureHandler authenticationFailureHandler;
    private final AuthenticationSuccessHandler authenticationSuccessHandler;
    private final boolean loginEnabled;
    private final CookieCsrfTokenRepository csrfTokenRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
    private final List<OAuth2LoginCustomizer> oAuth2LoginCustomizers;
    private final PasswordEncoder passwordEncoder;
    private final RememberMeKey rememberMeKey;
    private final RememberMeServices rememberMeServices;
    private final List<Saml2LoginCustomizer> saml2LoginCustomizers;
    private final Security security;
    private final ObjectProvider<TwoFactorVerificationFilter> twoFactorVerificationFilterProvider;
    private final ObjectProvider<UserService> userServiceProvider;

    @SuppressFBWarnings("CT_CONSTRUCTOR_THROW")
    public SecurityConfiguration(
        ApplicationProperties applicationProperties,
        @Value("${bytechef.security.login.enabled:true}") boolean loginEnabled,
        ObjectProvider<AuthenticationFailureHandler> authenticationFailureHandlerProvider,
        ObjectProvider<AuthenticationSuccessHandler> authenticationSuccessHandlerProvider,
        ObjectProvider<List<OAuth2LoginCustomizer>> oAuth2LoginCustomizersProvider, PasswordEncoder passwordEncoder,
        RememberMeKey rememberMeKey, ObjectProvider<RememberMeServices> rememberMeServicesProvider,
        ObjectProvider<List<Saml2LoginCustomizer>> saml2LoginCustomizersProvider,
        ObjectProvider<TwoFactorVerificationFilter> twoFactorVerificationFilterProvider,
        ObjectProvider<UserService> userServiceProvider) {

        this.loginEnabled = loginEnabled;
        this.security = applicationProperties.getSecurity();

        if (loginEnabled) {
            this.authenticationFailureHandler = authenticationFailureHandlerProvider.getObject();
            this.authenticationSuccessHandler = authenticationSuccessHandlerProvider.getObject();
            this.oAuth2LoginCustomizers = oAuth2LoginCustomizersProvider.getIfAvailable(List::of);
            this.rememberMeServices = rememberMeServicesProvider.getObject();
            this.saml2LoginCustomizers = saml2LoginCustomizersProvider.getIfAvailable(List::of);
        } else {
            this.authenticationFailureHandler = null;
            this.authenticationSuccessHandler = null;
            this.oAuth2LoginCustomizers = List.of();
            this.rememberMeServices = null;
            this.saml2LoginCustomizers = List.of();
        }

        this.passwordEncoder = passwordEncoder;
        this.rememberMeKey = rememberMeKey;
        this.twoFactorVerificationFilterProvider = twoFactorVerificationFilterProvider;
        this.userServiceProvider = userServiceProvider;
    }

    /**
     * Configures the security filter chain for the actuator endpoints, specifying authorization rules, authentication
     * mechanisms, and exception handling.
     *
     * @param http the {@link HttpSecurity} object used to customize security settings for the actuator endpoints
     * @param mvc  a {@link PathPatternRequestMatcher.Builder} used to create matchers for specific URI patterns
     * @return a configured {@link SecurityFilterChain} to handle security for actuator endpoints
     * @throws Exception if an error occurs while configuring the security filter chain
     */
    @Bean
    @Order(2)
    public SecurityFilterChain actuatorFilterChain(
        HttpSecurity http, PathPatternRequestMatcher.Builder mvc) throws Exception {

        http
            .securityMatcher("/actuator/**")
            .cors(withDefaults())
            .csrf(AbstractHttpConfigurer::disable)
            .authorizeHttpRequests(authz -> authz
                .requestMatchers(mvc.matcher("/actuator/health"))
                .permitAll()
                .requestMatchers(mvc.matcher("/actuator/health/**"))
                .permitAll()
                .requestMatchers(mvc.matcher("/actuator/info"))
                .permitAll()
                .requestMatchers(mvc.matcher("/actuator/metrics"))
                .permitAll()
                .requestMatchers(mvc.matcher("/actuator/metrics/**"))
                .permitAll()
                .requestMatchers(mvc.matcher("/actuator/prometheus"))
                .permitAll()
                .requestMatchers(mvc.matcher("/actuator/**"))
                .hasAuthority(AuthorityConstants.SYSTEM_ADMIN))
            .httpBasic(withDefaults())
            .exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint(new UnauthorizedBasicAuthenticationEntryPoint()));

        AuthenticationProvider authenticationProvider = getSystemAuthenticationProvider(security.getSystem());

        if (authenticationProvider != null) {
            http.authenticationProvider(authenticationProvider);

            AuthenticationEventPublisher authenticationEventPublisher =
                ApiKeyAuthenticationManagerFactory.createAuthenticationEventPublisher(
                    http, CredentialType.HTTP_BASIC);

            if (authenticationEventPublisher != null) {
                AuthenticationManagerBuilder authenticationManagerBuilder =
                    http.getSharedObject(AuthenticationManagerBuilder.class);

                authenticationManagerBuilder.authenticationEventPublisher(authenticationEventPublisher);
            }
        }

        return http.build();
    }

    /**
     * Configures the security filter chain for API endpoints and GraphQL requests, defining authorization,
     * authentication, CSRF settings, and headers for securing requests.
     *
     * @param http                             the {@link HttpSecurity} object used to customize the security settings
     *                                         for the application.
     * @param mvc                              a {@link PathPatternRequestMatcher.Builder} used to build request
     *                                         matchers.
     * @param authorizeHttpRequestContributors a list of {@link AuthorizeHttpRequestContributor} instances providing
     *                                         paths to be configured as permit-all in the API security configuration.
     * @param environment                      the {@link Environment} object used to retrieve profiles and environment
     *                                         properties.
     * @param observationRegistryProvider      provides the {@link ObservationRegistry} that records denied requests.
     * @param spaWebFilterContributors         a list of {@link SpaWebFilterContributor} instances contributing to the
     *                                         customization of SPA-specific filters.
     * @return a configured {@link SecurityFilterChain} for securing API and GraphQL endpoints.
     * @throws Exception if an error occurs while configuring the security filter chain.
     */
    @Bean
    @Order(3)
    public SecurityFilterChain apiFilterChain(
        HttpSecurity http, PathPatternRequestMatcher.Builder mvc,
        List<AuthorizeHttpRequestContributor> authorizeHttpRequestContributors, Environment environment,
        ObjectProvider<ObservationRegistry> observationRegistryProvider,
        List<SecurityConfigurerContributor> securityConfigurerContributors,
        List<SpaWebFilterContributor> spaWebFilterContributors)
        throws Exception {

        AccessDeniedHandler csrfAccessDeniedHandler = new CompositeAccessDeniedHandler(
            (request, response, accessDeniedException) -> response.setHeader(CSRF_REJECTED_HEADER, "true"),
            new ObservationMarkingAccessDeniedHandler(
                observationRegistryProvider.getIfAvailable(() -> ObservationRegistry.NOOP)),
            new AccessDeniedHandlerImpl());

        if (!oAuth2LoginCustomizers.isEmpty() || !saml2LoginCustomizers.isEmpty()) {
            List<String> matchers = new ArrayList<>(List.of("/api/**", "/graphql"));

            if (!oAuth2LoginCustomizers.isEmpty()) {
                matchers.addAll(List.of("/oauth2/**", "/login/oauth2/**"));
            }

            if (!saml2LoginCustomizers.isEmpty()) {
                matchers.addAll(List.of("/saml2/**", "/login/saml2/**"));
            }

            http.securityMatcher(matchers.toArray(new String[0]));
        } else {
            http.securityMatcher("/api/**", "/graphql");
        }

        http
            .cors(withDefaults())
            .csrf(csrf -> {
                csrf
                    .csrfTokenRepository(csrfTokenRepository)
                    // See https://stackoverflow.com/q/74447118/65681
                    .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler())
                    // For CORS requests
                    .ignoringRequestMatchers(request -> Objects.equals(request.getMethod(), "OPTIONS"))
                    // For internal calls from the swagger UI in the dev profile
                    .ignoringRequestMatchers(request -> environment.acceptsProfiles(Profiles.of("dev")) &&
                        Strings.CS.contains(request.getHeader("Referer"), "/swagger-ui/"))
                    .withObjectPostProcessor(new ObjectPostProcessor<CsrfFilter>() {

                        @Override
                        public <O extends CsrfFilter> O postProcess(O csrfFilter) {
                            csrfFilter.setAccessDeniedHandler(csrfAccessDeniedHandler);

                            return csrfFilter;
                        }
                    });
            });

        http.addFilterAfter(new SpaWebFilter(spaWebFilterContributors), BasicAuthenticationFilter.class)
            .addFilterAfter(new DeactivatedUserFilter(userServiceProvider), RememberMeAuthenticationFilter.class)
            .addFilterAfter(new CookieCsrfFilter(), RememberMeAuthenticationFilter.class);

        TwoFactorVerificationFilter twoFactorVerificationFilter =
            twoFactorVerificationFilterProvider.getIfAvailable();

        if (twoFactorVerificationFilter != null) {
            http.addFilterAfter(twoFactorVerificationFilter, BasicAuthenticationFilter.class);
        }

        http
            .headers(headers -> headers
                .contentSecurityPolicy(csp -> csp.policyDirectives(security.getContentSecurityPolicy()))
                .frameOptions(HeadersConfigurer.FrameOptionsConfig::sameOrigin)
                .referrerPolicy(referrer -> referrer
                    .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                .permissionsPolicyHeader(permissions -> permissions
                    .policy(
                        "camera=(), fullscreen=(self), geolocation=(), gyroscope=(), magnetometer=(), microphone=(), midi=(), payment=(), sync-xhr=()")))
            .authorizeHttpRequests(authz -> {
                for (AuthorizeHttpRequestContributor authorizeHttpRequestContributor : authorizeHttpRequestContributors) {
                    for (String path : authorizeHttpRequestContributor.getApiPermitAllRequestMatcherPaths()) {
                        authz
                            .requestMatchers(mvc.matcher(path))
                            .permitAll();
                    }
                }

                authz
                    .requestMatchers(mvc.matcher("/api/**"))
                    .authenticated()
                    .requestMatchers(mvc.matcher("/graphql"))
                    .authenticated();
            })
            .exceptionHandling(exceptionHanding -> exceptionHanding
                .defaultAuthenticationEntryPointFor(
                    new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                    new OrRequestMatcher(mvc.matcher("/api/**"), mvc.matcher("/graphql"))));

        if (loginEnabled) {
            applyLogin(http);
        }

        for (SecurityConfigurerContributor securityConfigurerContributor : securityConfigurerContributors) {

            http.with(securityConfigurerContributor.getSecurityConfigurerAdapter(), withDefaults());
        }

        return http.build();
    }

    private void applyLogin(HttpSecurity http) throws Exception {
        http
            .rememberMe(rememberMe -> rememberMe
                .rememberMeServices(rememberMeServices)
                .rememberMeParameter("remember-me")
                .key(rememberMeKey.getKey()))
            .formLogin(formLogin -> formLogin
                .loginPage("/")
                .loginProcessingUrl("/api/authentication")
                .successHandler(authenticationSuccessHandler)
                .failureHandler(authenticationFailureHandler)
                .permitAll())
            .logout(logout -> logout
                .logoutUrl("/api/logout")
                .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler())
                .permitAll());

        for (OAuth2LoginCustomizer oAuth2LoginCustomizer : oAuth2LoginCustomizers) {
            oAuth2LoginCustomizer.customize(http);
        }

        for (Saml2LoginCustomizer saml2LoginCustomizer : saml2LoginCustomizers) {
            saml2LoginCustomizer.customize(http);
        }
    }

    /**
     * Configures the security filter chain for the web application, defining authorization, authentication, and the
     * integration of SPA-specific and permit-all contributors.
     *
     * @param http                             the {@link HttpSecurity} object used to customize security settings for
     *                                         the application
     * @param mvc                              a {@link PathPatternRequestMatcher.Builder} used to create request
     *                                         matchers for specific URI patterns
     * @param authorizeHttpRequestContributors a list of {@link AuthorizeHttpRequestContributor} instances providing
     *                                         paths to be configured as permit-all in the security configuration
     *
     * @param spaWebFilterContributors         a list of {@link SpaWebFilterContributor} instances contributing to the
     *                                         customization of SPA-specific filters
     * @return a configured {@link SecurityFilterChain} for managing security in the application
     * @throws Exception if an error occurs while configuring the security filter chain
     */
    @Bean
    @Order(4)
    public SecurityFilterChain filterChain(
        HttpSecurity http, PathPatternRequestMatcher.Builder mvc,
        List<AuthorizeHttpRequestContributor> authorizeHttpRequestContributors,
        List<SpaWebFilterContributor> spaWebFilterContributors) throws Exception {

        List<RequestMatcher> frameableRequestMatchers = new ArrayList<>();
        List<HeaderWriter> contentSecurityPolicyHeaderWriters = new ArrayList<>();
        List<RequestMatcher> contentSecurityPolicyRequestMatchers = new ArrayList<>();
        Map<String, String> contentSecurityPolicyContributorNames = new HashMap<>();

        for (AuthorizeHttpRequestContributor authorizeHttpRequestContributor : authorizeHttpRequestContributors) {
            Map<String, String> contributedContentSecurityPolicies =
                authorizeHttpRequestContributor.getContentSecurityPolicies();

            for (Map.Entry<String, String> entry : contributedContentSecurityPolicies.entrySet()) {
                Class<?> contributorClass = authorizeHttpRequestContributor.getClass();

                String previousContributorName = contentSecurityPolicyContributorNames.put(
                    entry.getKey(), contributorClass.getName());

                if (previousContributorName != null) {
                    throw new IllegalStateException(
                        "Content-Security-Policy for the path %s is contributed by both %s and %s".formatted(
                            entry.getKey(), previousContributorName, contributorClass.getName()));
                }

                RequestMatcher contentSecurityPolicyRequestMatcher = mvc.matcher(entry.getKey());

                contentSecurityPolicyRequestMatchers.add(contentSecurityPolicyRequestMatcher);
                contentSecurityPolicyHeaderWriters.add(
                    new DelegatingRequestMatcherHeaderWriter(
                        contentSecurityPolicyRequestMatcher,
                        new StaticHeadersWriter("Content-Security-Policy", entry.getValue())));
            }
        }

        RequestMatcher withoutContentSecurityPolicyRequestMatcher = contentSecurityPolicyRequestMatchers.isEmpty()
            ? AnyRequestMatcher.INSTANCE
            : new NegatedRequestMatcher(new OrRequestMatcher(contentSecurityPolicyRequestMatchers));

        List<HeaderWriter> frameAncestorsHeaderWriters = new ArrayList<>();

        for (AuthorizeHttpRequestContributor authorizeHttpRequestContributor : authorizeHttpRequestContributors) {
            List<RequestMatcher> contributorFrameableRequestMatchers = new ArrayList<>();

            for (String path : authorizeHttpRequestContributor.getFrameablePermitAllRequestMatcherPaths()) {
                contributorFrameableRequestMatchers.add(mvc.matcher(path));
            }

            frameableRequestMatchers.addAll(contributorFrameableRequestMatchers);

            List<String> frameAncestors = authorizeHttpRequestContributor.getFrameAncestors();

            if (!contributorFrameableRequestMatchers.isEmpty() && !frameAncestors.isEmpty()) {
                frameAncestorsHeaderWriters.add(
                    new DelegatingRequestMatcherHeaderWriter(
                        new AndRequestMatcher(
                            new OrRequestMatcher(contributorFrameableRequestMatchers),
                            withoutContentSecurityPolicyRequestMatcher),
                        new StaticHeadersWriter(
                            "Content-Security-Policy", "frame-ancestors " + String.join(" ", frameAncestors))));
            }
        }

        if (!contentSecurityPolicyHeaderWriters.isEmpty()) {
            http.headers(headers -> {
                for (HeaderWriter contentSecurityPolicyHeaderWriter : contentSecurityPolicyHeaderWriters) {
                    headers.addHeaderWriter(contentSecurityPolicyHeaderWriter);
                }
            });
        }

        if (!frameableRequestMatchers.isEmpty()) {
            RequestMatcher nonFrameableRequestMatcher = new NegatedRequestMatcher(
                new OrRequestMatcher(frameableRequestMatchers));

            http.headers(headers -> {
                headers
                    .frameOptions(HeadersConfigurer.FrameOptionsConfig::disable)
                    .addHeaderWriter(
                        new DelegatingRequestMatcherHeaderWriter(
                            nonFrameableRequestMatcher, new XFrameOptionsHeaderWriter(XFrameOptionsMode.DENY)));

                for (HeaderWriter frameAncestorsHeaderWriter : frameAncestorsHeaderWriters) {
                    headers.addHeaderWriter(frameAncestorsHeaderWriter);
                }
            });
        }

        http
            .addFilterBefore(new CsrfCookieIssuingFilter(csrfTokenRepository), BasicAuthenticationFilter.class)
            .addFilterAfter(new SpaWebFilter(spaWebFilterContributors), BasicAuthenticationFilter.class)
            .cors(withDefaults())
            .csrf(AbstractHttpConfigurer::disable)
            .authorizeHttpRequests(authz -> {
                for (AuthorizeHttpRequestContributor authorizeHttpRequestContributor : authorizeHttpRequestContributors) {
                    for (String path : authorizeHttpRequestContributor.getPermitAllRequestMatcherPaths()) {
                        authz
                            .requestMatchers(mvc.matcher(path))
                            .permitAll();
                    }
                }

                for (RequestMatcher frameableRequestMatcher : frameableRequestMatchers) {
                    authz
                        .requestMatchers(frameableRequestMatcher)
                        .permitAll();
                }

                authz
                    .dispatcherTypeMatchers(DispatcherType.ERROR)
                    .permitAll()
                    .requestMatchers(mvc.matcher("/*.ico"), mvc.matcher("/*.png"), mvc.matcher("/*.svg"))
                    .permitAll()
                    .requestMatchers(mvc.matcher("/assets/**"))
                    .permitAll()
                    .requestMatchers(mvc.matcher("/i18n/**"))
                    .permitAll()
                    .requestMatchers(mvc.matcher("/icons/**"))
                    .permitAll()
                    .requestMatchers(mvc.matcher("/index.html"))
                    .permitAll()
                    .requestMatchers(mvc.matcher("/swagger-ui/**"))
                    .permitAll()
                    .requestMatchers(mvc.matcher("/swagger-ui.html"))
                    .permitAll()
                    .requestMatchers(mvc.matcher("/v3/api-docs/**"))
                    .permitAll()
                    .anyRequest()
                    .denyAll();
            });

        return http.build();
    }

    /**
     * Configures the security filter chain for the GraphiQL dev UI and HTTP-Basic-authenticated GraphiQL POSTs to
     * {@code /graphql}. The chain intentionally does not match {@code /graphql} requests carrying a Bearer token or
     * relying on session-cookie auth — those fall through to {@link #apiFilterChain} where the JWT contributor and
     * form-login session handlers live.
     *
     * @param http the {@link HttpSecurity} object used to customize security settings for the GraphiQL endpoints
     * @return a configured {@link SecurityFilterChain} for serving GraphiQL and accepting its Basic-auth GraphQL calls
     */
    @Bean
    @Profile("dev")
    @Order(1)
    public SecurityFilterChain graphqlDevFilterChain(HttpSecurity http) {
        http
            .securityMatcher(SecurityConfiguration::isGraphiqlBasicAuthRequest)
            .csrf(AbstractHttpConfigurer::disable)
            .addFilterAfter(new DeactivatedUserFilter(userServiceProvider), RememberMeAuthenticationFilter.class)
            .authorizeHttpRequests(auth -> auth.anyRequest()
                .authenticated())
            .httpBasic(withDefaults())
            .exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint(new UnauthorizedBasicAuthenticationEntryPoint()));

        return http.build();
    }

    @Bean
    PathPatternRequestMatcher.Builder mvc() {
        return PathPatternRequestMatcher.withDefaults();
    }

    private DaoAuthenticationProvider getSystemAuthenticationProvider(Security.System system) {
        String password = system.getPassword();
        String username = system.getUsername();

        if (password == null || password.isBlank() || username == null || username.isBlank()) {
            return null;
        }

        UserDetails user = User.withUsername(system.getUsername())
            .password(passwordEncoder.encode(system.getPassword()))
            .authorities(AuthorityConstants.SYSTEM_ADMIN)
            .build();

        DaoAuthenticationProvider daoAuthenticationProvider = new DaoAuthenticationProvider(
            new InMemoryUserDetailsManager(user));

        daoAuthenticationProvider.setPasswordEncoder(passwordEncoder);

        return daoAuthenticationProvider;
    }

    private static boolean isGraphiqlBasicAuthRequest(HttpServletRequest request) {
        String uri = request.getRequestURI();

        if ("/graphiql".equals(uri)) {
            return true;
        }

        if ("/graphql".equals(uri)) {
            String authorization = request.getHeader("Authorization");

            return authorization != null && authorization.regionMatches(true, 0, "Basic ", 0, 6);
        }

        return false;
    }

    /**
     * Custom CSRF handler to provide BREACH protection.
     *
     * @see <a href=
     *      "https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html#csrf-integration-javascript-spa">Spring
     *      Security Documentation - Integrating with CSRF Protection</a>
     * @see <a href="https://github.com/jhipster/generator-jhipster/pull/25907">JHipster - use customized
     *      SpaCsrfTokenRequestHandler to handle CSRF token</a>
     * @see <a href="https://stackoverflow.com/q/74447118/65681">CSRF protection not working with Spring Security 6</a>
     */
    private static final class SpaCsrfTokenRequestHandler extends CsrfTokenRequestAttributeHandler {

        private final CsrfTokenRequestHandler delegate = new XorCsrfTokenRequestAttributeHandler();

        @Override
        public void handle(HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> csrfToken) {
            /*
             * Always use XorCsrfTokenRequestAttributeHandler to provide BREACH protection of the CsrfToken when it is
             * rendered in the response body.
             */
            this.delegate.handle(request, response, csrfToken);
        }

        @Override
        public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
            /*
             * If the request contains a request header, use CsrfTokenRequestAttributeHandler to resolve the CsrfToken.
             * This applies when a single-page application includes the header value automatically, which was obtained
             * via a cookie containing the raw CsrfToken.
             */
            if (org.springframework.util.StringUtils.hasText(request.getHeader(csrfToken.getHeaderName()))) {
                return super.resolveCsrfTokenValue(request, csrfToken);
            }
            /*
             * In all other cases (e.g. if the request contains a request parameter), use
             * XorCsrfTokenRequestAttributeHandler to resolve the CsrfToken. This applies when a server-side rendered
             * form includes the _csrf request parameter as a hidden input.
             */
            return this.delegate.resolveCsrfTokenValue(request, csrfToken);
        }
    }

    /**
     * A custom implementation of {@link BasicAuthenticationEntryPoint} used to handle unauthorized access attempts when
     * basic authentication is required. This class extends the default functionality of
     * {@link BasicAuthenticationEntryPoint} to customize the behavior for responding to unauthorized requests. It
     * specifically defines the response headers and status code returned to the client upon an authentication failure.
     * Key functionality: - Sets the "WWW-Authenticate" response header to indicate the required basic authentication
     * with a realm. - Responds with the HTTP 401 (Unauthorized) status code to indicate that the request requires
     * authentication. Method: {@link #commence(HttpServletRequest, HttpServletResponse, AuthenticationException)}: -
     * Handles the response when an {@link AuthenticationException} occurs, customizing the headers and status code.
     */
    private static final class UnauthorizedBasicAuthenticationEntryPoint extends BasicAuthenticationEntryPoint {

        @Override
        public void commence(
            HttpServletRequest request, HttpServletResponse response, AuthenticationException authException) {

            response.setHeader("WWW-Authenticate", "Basic realm=\"Protected Endpoints\"");
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        }
    }
}
