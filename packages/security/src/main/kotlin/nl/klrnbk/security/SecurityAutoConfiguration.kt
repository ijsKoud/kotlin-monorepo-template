package nl.klrnbk.security

import jakarta.servlet.DispatcherType
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerProperties
import org.springframework.context.annotation.Bean
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.annotation.web.invoke
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.core.GrantedAuthority
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.access.AccessDeniedHandler
import org.springframework.security.web.util.matcher.DispatcherTypeRequestMatcher
import org.springframework.web.servlet.HandlerExceptionResolver

@ConfigurationProperties("klrnbk.security")
data class KlrnbkSecurityProperties(
    /** Paths that need no token, on top of the health and Swagger ones. */
    val unauthenticatedRoutes: List<String> = emptyList(),
)

private val ALWAYS_UNAUTHENTICATED = listOf(
    "/",
    "/actuator/health/**",
    "/v3/api-docs",
    "/v3/api-docs.yaml",
    "/v3/api-docs/**",
    "/swagger-ui.html",
    "/swagger-ui/**",
    "/favicon.ico",
)

// Ordered before Boot's own filter chains so that they back off.
@AutoConfiguration(
    beforeName = [
        "org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration",
        "org.springframework.boot.security.autoconfigure.actuate.web.servlet.ManagementWebSecurityAutoConfiguration",
        "org.springframework.boot.security.oauth2.server.resource.autoconfigure.web.OAuth2ResourceServerWebSecurityAutoConfiguration",
        "org.springframework.boot.security.oauth2.client.autoconfigure.servlet.OAuth2ClientWebSecurityAutoConfiguration",
    ],
)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableWebSecurity
@EnableMethodSecurity
@EnableConfigurationProperties(KlrnbkSecurityProperties::class, OAuth2ResourceServerProperties::class)
class SecurityAutoConfiguration(resourceServer: OAuth2ResourceServerProperties) {
    init {
        // Without an issuer nothing is accepted; without audiences a token meant for another application is.
        require(!resourceServer.jwt.issuerUri.isNullOrBlank()) {
            "Set spring.security.oauth2.resourceserver.jwt.issuer-uri"
        }
        require(resourceServer.jwt.audiences.any { it.isNotBlank() }) {
            "Set spring.security.oauth2.resourceserver.jwt.audiences"
        }
    }

    @Bean
    @ConditionalOnMissingBean(SecurityFilterChain::class)
    fun securityFilterChain(
        http: HttpSecurity,
        properties: KlrnbkSecurityProperties,
        @Qualifier("handlerExceptionResolver") resolver: HandlerExceptionResolver,
    ): SecurityFilterChain {
        // The Bearer classes set the status and WWW-Authenticate header, SecurityProblemAdvice writes the body.
        val bearerEntryPoint = BearerTokenAuthenticationEntryPoint()
        val entryPoint = AuthenticationEntryPoint { request, response, ex ->
            bearerEntryPoint.commence(request, response, ex)
            resolver.resolveException(request, response, null, ex)
        }
        val bearerDeniedHandler = BearerTokenAccessDeniedHandler()
        val deniedHandler = AccessDeniedHandler { request, response, ex ->
            bearerDeniedHandler.handle(request, response, ex)
            resolver.resolveException(request, response, null, ex)
        }

        http {
            authorizeHttpRequests {
                authorize(DispatcherTypeRequestMatcher(DispatcherType.ERROR), permitAll)
                (ALWAYS_UNAUTHENTICATED + properties.unauthenticatedRoutes).forEach { authorize(it, permitAll) }
                authorize(anyRequest, authenticated)
            }
            // Tokens travel in a header the browser never adds by itself, so CSRF does not apply.
            csrf { disable() }
            sessionManagement { sessionCreationPolicy = SessionCreationPolicy.STATELESS }
            oauth2ResourceServer {
                authenticationEntryPoint = entryPoint
                accessDeniedHandler = deniedHandler
                jwt { jwtAuthenticationConverter = authenticationConverter() }
            }
            exceptionHandling {
                authenticationEntryPoint = entryPoint
                accessDeniedHandler = deniedHandler
            }
        }
        return http.build()
    }

    /** Scopes become `SCOPE_<name>`, groups become `GROUP_<name>`. */
    private fun authenticationConverter(): JwtAuthenticationConverter {
        val scopes = JwtGrantedAuthoritiesConverter()
        return JwtAuthenticationConverter().apply {
            setJwtGrantedAuthoritiesConverter { jwt ->
                val groups = jwt.getClaimAsStringList("groups").orEmpty()
                scopes.convert(jwt).orEmpty() + groups.map<String, GrantedAuthority> { SimpleGrantedAuthority("GROUP_$it") }
            }
        }
    }

    @Bean
    fun securityProblemAdvice() = SecurityProblemAdvice()

    @Bean
    fun bearerSchemeCustomizer() = bearerScheme()

    @Bean
    fun requiredAuthorityCustomizer() = requiredAuthority()

    @Bean
    fun userTokenInterceptor() = UserTokenInterceptor()
}
