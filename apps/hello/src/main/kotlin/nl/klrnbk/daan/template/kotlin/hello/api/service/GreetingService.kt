package nl.klrnbk.daan.template.kotlin.hello.api.service

import nl.klrnbk.common.Greeter
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.web.server.ResponseStatusException

@Service
class GreetingService {
    fun greet(name: String): String {
        if (name.isBlank()) throw ResponseStatusException(HttpStatus.BAD_REQUEST, "name must not be blank")
        return Greeter.greet(name)
    }
}
