package nl.klrnbk.spring.testapp

import nl.klrnbk.spring.XHeaderForwardingInterceptor
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.HttpStatus
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.header
import org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.client.RestClient
import org.springframework.web.context.request.RequestContextHolder
import org.springframework.web.context.request.ServletRequestAttributes
import kotlin.test.AfterTest
import kotlin.test.Test

@ResponseStatus(HttpStatus.CONFLICT)
class AlreadyThere : RuntimeException("internal id 42")

@SpringBootApplication
class TestApplication

@RestController
class FailingController {
    @GetMapping("/boom")
    fun boom(): String = error("password=hunter2")

    @GetMapping("/conflict")
    fun conflict(): String = throw AlreadyThere()
}

@SpringBootTest(properties = ["spring.application.name=test-app"])
@AutoConfigureMockMvc
class SpringPackageTest(@Autowired val mvc: MockMvc) {
    @AfterTest
    fun reset() = RequestContextHolder.resetRequestAttributes()

    @Test
    fun `unexpected errors are a 500 that does not leak the message`() {
        mvc.get("/boom").andExpect {
            status { isInternalServerError() }
            content { contentTypeCompatibleWith("application/problem+json") }
            jsonPath("$.detail") { value("An unexpected error occurred.") }
            jsonPath("$.instance") { value("/boom") }
        }
    }

    @Test
    fun `framework errors and annotated exceptions keep their status`() {
        mvc.get("/nope").andExpect { status { isNotFound() } }
        mvc.post("/boom").andExpect { status { isMethodNotAllowed() } }
        mvc.get("/conflict").andExpect {
            status { isConflict() }
            jsonPath("$.detail") { value("Conflict") }
        }
    }

    @Test
    fun `swagger is served and the root redirects to it`() {
        mvc.get("/").andExpect { redirectedUrl("/swagger-ui.html") }
        mvc.get("/v3/api-docs").andExpect { jsonPath("$.info.title") { value("test-app") } }
    }

    @Test
    fun `x headers are copied to outgoing calls`() {
        val incoming = MockHttpServletRequest().apply {
            addHeader("X-Request-Id", "abc")
            addHeader("X-Forwarded-Host", "public.example")
            addHeader("Cookie", "secret")
        }
        RequestContextHolder.setRequestAttributes(ServletRequestAttributes(incoming))

        val builder = RestClient.builder().requestInterceptor(XHeaderForwardingInterceptor())
        val server = MockRestServiceServer.bindTo(builder).build()
        server.expect(header("X-Request-Id", "abc"))
            .andExpect(headerDoesNotExist("X-Forwarded-Host"))
            .andExpect(headerDoesNotExist("Cookie"))
            .andRespond(withSuccess())

        builder.build().get().uri("http://downstream").retrieve().toBodilessEntity()
        server.verify()
    }
}
