package nl.klrnbk.security

import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean
import org.springframework.context.annotation.Bean
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpRequest
import org.springframework.http.client.ClientHttpRequestExecution
import org.springframework.http.client.ClientHttpRequestInterceptor
import org.springframework.http.client.ClientHttpResponse
import org.springframework.security.authentication.AnonymousAuthenticationToken
import org.springframework.security.core.authority.AuthorityUtils
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager
import org.springframework.security.oauth2.client.InMemoryOAuth2AuthorizedClientService
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken

/**
 * Sends the token of the current caller along. Only add it to clients that call your own services:
 * `builder.requestInterceptor(userTokenInterceptor)`.
 */
class UserTokenInterceptor : ClientHttpRequestInterceptor {
    override fun intercept(
        request: HttpRequest,
        body: ByteArray,
        execution: ClientHttpRequestExecution,
    ): ClientHttpResponse {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication is JwtAuthenticationToken && request.headers[HttpHeaders.AUTHORIZATION] == null) {
            request.headers.setBearerAuth(authentication.token.tokenValue)
        }
        return execution.execute(request, body)
    }
}

/**
 * Sends this service's own token, from the `spring.security.oauth2.client` registration with the given id.
 * The token is fetched when first needed and reused until it expires, also outside requests.
 */
class ServiceTokens(registrations: ClientRegistrationRepository) {
    private val manager = AuthorizedClientServiceOAuth2AuthorizedClientManager(
        registrations,
        InMemoryOAuth2AuthorizedClientService(registrations),
    ).apply {
        setAuthorizedClientProvider(OAuth2AuthorizedClientProviderBuilder.builder().clientCredentials().build())
    }

    // A fixed principal: the token belongs to the service, not to whoever is calling it.
    private val service =
        AnonymousAuthenticationToken("service", "service", AuthorityUtils.createAuthorityList("ROLE_SERVICE"))

    fun interceptor(registrationId: String): ClientHttpRequestInterceptor =
        OAuth2ClientHttpRequestInterceptor(manager).apply {
            setClientRegistrationIdResolver { registrationId }
            setPrincipalResolver { service }
        }
}

/** Only active when a client registration is configured. */
@AutoConfiguration(
    afterName = ["org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientAutoConfiguration"],
)
class ServiceTokenAutoConfiguration {
    @Bean
    @ConditionalOnBean(ClientRegistrationRepository::class)
    fun serviceTokens(registrations: ClientRegistrationRepository) = ServiceTokens(registrations)
}
