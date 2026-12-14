package nl.klrnbk.daan.template.kotlin.hello.api.models.responses

import io.swagger.v3.oas.annotations.media.Schema

/** A greeting. */
data class GreetingResponse(
    @field:Schema(example = "Hello, you!")
    val message: String,
)
