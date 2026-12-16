package nl.klrnbk.daan.template.kotlin.hello.api.models.requests

import io.swagger.v3.oas.annotations.media.Schema

/** Who to greet. */
data class GreetingRequest(
    @field:Schema(example = "you")
    val name: String,
)
