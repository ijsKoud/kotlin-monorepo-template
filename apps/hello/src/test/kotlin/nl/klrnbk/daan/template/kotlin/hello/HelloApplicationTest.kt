package nl.klrnbk.daan.template.kotlin.hello

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import kotlin.test.Test

@SpringBootTest
@AutoConfigureMockMvc
class HelloApplicationTest {
    @Autowired
    lateinit var mvc: MockMvc

    private fun hello(name: String) = mvc.post("/hello") {
        contentType = MediaType.APPLICATION_JSON
        content = """{"name": "$name"}"""
    }

    @Test
    fun `greets by name`() {
        hello("you").andExpect { jsonPath("$.message") { value("Hello, you!") } }
    }

    @Test
    fun `rejects a blank name`() {
        hello(" ").andExpect {
            status { isBadRequest() }
            jsonPath("$.detail") { value("name must not be blank") }
        }
    }

    @Test
    fun `swagger shows the success and the error answer`() {
        mvc.get("/v3/api-docs").andExpect {
            jsonPath("$.paths['/hello'].post.responses['200']") { exists() }
            jsonPath("$.paths['/hello'].post.responses['400']") { exists() }
        }
    }
}
