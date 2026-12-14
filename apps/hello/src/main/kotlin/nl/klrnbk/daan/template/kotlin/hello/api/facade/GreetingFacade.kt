package nl.klrnbk.daan.template.kotlin.hello.api.facade

import nl.klrnbk.daan.template.kotlin.hello.api.models.requests.GreetingRequest
import nl.klrnbk.daan.template.kotlin.hello.api.models.responses.GreetingResponse
import nl.klrnbk.daan.template.kotlin.hello.api.service.GreetingService
import org.springframework.stereotype.Service

@Service
class GreetingFacade(private val greetings: GreetingService) {
    fun greet(request: GreetingRequest) = GreetingResponse(greetings.greet(request.name))
}
