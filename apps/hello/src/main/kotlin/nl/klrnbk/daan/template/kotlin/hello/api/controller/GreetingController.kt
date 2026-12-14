package nl.klrnbk.daan.template.kotlin.hello.api.controller

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import nl.klrnbk.daan.template.kotlin.hello.api.controller.docs.BlankNameResponse
import nl.klrnbk.daan.template.kotlin.hello.api.facade.GreetingFacade
import nl.klrnbk.daan.template.kotlin.hello.api.models.requests.GreetingRequest
import nl.klrnbk.daan.template.kotlin.hello.api.models.responses.GreetingResponse
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController

@RestController
@Tag(name = "Greetings")
class GreetingController(private val facade: GreetingFacade) {
    @PostMapping("/hello")
    @Operation(summary = "Greet someone")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true) // springdoc drops it once any response is declared
    @BlankNameResponse
    fun hello(@RequestBody request: GreetingRequest): GreetingResponse = facade.greet(request)
}
