package nl.klrnbk.daan.template.kotlin.hello.api.controller.docs

import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.ExampleObject
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import org.springframework.http.ProblemDetail

// The error answers of the API, for Swagger. The texts are the ones the services throw.

@Target(AnnotationTarget.FUNCTION, AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@ApiResponse(
    responseCode = "400",
    description = "The name is blank",
    content = [
        Content(
            mediaType = "application/problem+json",
            schema = Schema(implementation = ProblemDetail::class),
            examples = [
                ExampleObject(
                    name = "blank name",
                    value = """{"title": "Bad Request", "status": 400, "detail": "name must not be blank", "instance": "/hello"}""",
                ),
            ],
        ),
    ],
)
annotation class BlankNameResponse
