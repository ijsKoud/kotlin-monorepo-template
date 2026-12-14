package nl.klrnbk.security.testapp

import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.RSASSASigner
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import com.sun.net.httpserver.HttpServer
import nl.klrnbk.security.ServiceAccountOnly
import nl.klrnbk.security.ServiceTokens
import nl.klrnbk.security.UserTokenInterceptor
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.header
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.client.RestClient
import java.net.InetSocketAddress
import java.time.Instant
import java.util.Date
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private const val ISSUER = "https://auth.example/application/o/test/"
private val key = RSAKeyGenerator(2048).keyID("test").generate()
private val tokenRequests = AtomicInteger()

/** Stands in for Authentik: serves the public key and hands out service tokens. */
private val authServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
    fun json(path: String, body: () -> String) = createContext(path) { exchange ->
        val bytes = body().toByteArray()
        exchange.responseHeaders.add("Content-Type", "application/json")
        exchange.sendResponseHeaders(200, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }
    json("/jwks") { JWKSet(key.toPublicJWK()).toString() }
    json("/token") {
        tokenRequests.incrementAndGet()
        """{"access_token":"service-token","token_type":"Bearer","expires_in":3600}"""
    }
    start()
}
private val authUrl = "http://127.0.0.1:${authServer.address.port}"

private fun token(
    issuer: String = ISSUER,
    audience: String = "test-client",
    scope: String = "openid",
    groups: List<String> = emptyList(),
    expires: Instant = Instant.now().plusSeconds(600),
): String {
    val claims = JWTClaimsSet.Builder()
        .subject("alice")
        .issuer(issuer)
        .audience(audience)
        .claim("scope", scope)
        .claim("groups", groups)
        .expirationTime(Date.from(expires))
        .build()
    return SignedJWT(JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.keyID).build(), claims)
        .apply { sign(RSASSASigner(key)) }
        .serialize()
}

@SpringBootApplication
class TestApplication

@RestController
class TestController {
    @GetMapping("/open")
    fun open() = "open"

    @GetMapping("/open-but-guarded")
    @PreAuthorize("hasAuthority('SCOPE_read')")
    fun openButGuarded() = "guarded"

    @GetMapping("/me")
    fun me() = "me"

    @GetMapping("/scoped")
    @PreAuthorize("hasAuthority('SCOPE_read')")
    fun scoped() = "scoped"

    @GetMapping("/admin")
    @PreAuthorize("hasAuthority('GROUP_admins')")
    fun admin() = "admin"

    @GetMapping("/machines")
    @ServiceAccountOnly
    fun machines() = "machines"
}

@SpringBootTest(
    properties = [
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=$ISSUER",
        "spring.security.oauth2.resourceserver.jwt.audiences=test-client",
        "klrnbk.security.unauthenticated-routes=/open,/open-but-guarded",
        "spring.security.oauth2.client.registration.self.client-id=test-client",
        "spring.security.oauth2.client.registration.self.client-secret=test-secret",
        "spring.security.oauth2.client.registration.self.authorization-grant-type=client_credentials",
    ],
)
@AutoConfigureMockMvc
class SecurityPackageTest(
    @Autowired val mvc: MockMvc,
    @Autowired val serviceTokens: ServiceTokens,
    @Autowired val userToken: UserTokenInterceptor,
) {
    private fun call(path: String, token: String? = null) =
        mvc.get(path) { if (token != null) header("Authorization", "Bearer $token") }

    private fun assertStatus(expected: Int, path: String, token: String? = null) =
        assertEquals(expected, call(path, token).andReturn().response.status, path)

    @Test
    fun `a request without a token is a 401 problem`() {
        call("/me").andExpect {
            status { isUnauthorized() }
            header { exists("WWW-Authenticate") }
            content { contentTypeCompatibleWith("application/problem+json") }
            jsonPath("$.instance") { value("/me") }
        }
    }

    @Test
    fun `only tokens from this issuer for this audience that have not expired are accepted`() {
        assertStatus(200, "/me", token())
        assertStatus(401, "/me", token(audience = "another-app"))
        assertStatus(401, "/me", token(issuer = "https://evil.example/"))
        assertStatus(401, "/me", token(expires = Instant.now().minusSeconds(600)))
        assertStatus(401, "/me", token().dropLast(8) + "AAAAAAAA")
    }

    @Test
    fun `scopes, groups and service accounts guard endpoints`() {
        call("/scoped", token()).andExpect {
            status { isForbidden() }
            content { contentTypeCompatibleWith("application/problem+json") }
        }
        assertStatus(200, "/scoped", token(scope = "openid read"))
        assertStatus(403, "/admin", token(groups = listOf("users")))
        assertStatus(200, "/admin", token(groups = listOf("admins")))
        assertStatus(403, "/machines", token())
        assertStatus(200, "/machines", token(scope = "goauthentik.io/service-account"))
    }

    @Test
    fun `open routes need no token, but a guarded method on one still does`() {
        assertStatus(200, "/open")
        assertStatus(401, "/open-but-guarded")
        assertStatus(404, "/actuator/health/nothing-here")
    }

    @Test
    fun `swagger shows how to authorize and what an endpoint requires`() {
        val docs = call("/v3/api-docs").andReturn().response.contentAsString
        assertContains(docs, """"scheme":"bearer"""")
        assertContains(docs, "hasAuthority('SCOPE_goauthentik.io/service-account')")
    }

    @Test
    fun `the caller's token is forwarded by clients that ask for it`() {
        val jwt = token()
        val builder = RestClient.builder().requestInterceptor(userToken)
        val server = MockRestServiceServer.bindTo(builder).build()
        server.expect(header("Authorization", "Bearer $jwt")).andRespond(withSuccess())

        // The context a request would have while it is being handled.
        val decoded = Jwt(jwt, null, null, mapOf("alg" to "RS256"), mapOf("sub" to "alice"))
        SecurityContextHolder.getContext().authentication =
            JwtAuthenticationToken(decoded)
        try {
            builder.build().get().uri("http://downstream").retrieve().toBodilessEntity()
        } finally {
            SecurityContextHolder.clearContext()
        }
        server.verify()
    }

    @Test
    fun `the service's own token is fetched once and reused`() {
        val builder = RestClient.builder().requestInterceptor(serviceTokens.interceptor("self"))
        val server = MockRestServiceServer.bindTo(builder).build()
        repeat(2) { server.expect(header("Authorization", "Bearer service-token")).andRespond(withSuccess()) }
        val client = builder.build()

        repeat(2) { client.get().uri("http://downstream").retrieve().toBodilessEntity() }

        server.verify()
        assertEquals(1, tokenRequests.get())
    }

    companion object {
        @JvmStatic
        @DynamicPropertySource
        fun authServerUrls(registry: DynamicPropertyRegistry) {
            registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri") { "$authUrl/jwks" }
            registry.add("spring.security.oauth2.client.provider.self.token-uri") { "$authUrl/token" }
        }
    }
}

class MisconfiguredSecurityTest {
    @Test
    fun `startup fails without audiences`() {
        val failure = assertFailsWith<Exception> {
            runApplication<TestApplication>(
                "--server.port=0",
                "--spring.security.oauth2.resourceserver.jwt.issuer-uri=$ISSUER",
            )
        }
        assertContains(failure.stackTraceToString(), "jwt.audiences")
    }
}
