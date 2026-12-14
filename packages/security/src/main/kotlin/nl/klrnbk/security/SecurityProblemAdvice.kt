package nl.klrnbk.security

import io.swagger.v3.oas.annotations.Hidden
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.authentication.AnonymousAuthenticationToken
import org.springframework.security.core.AuthenticationException
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.core.OAuth2AuthenticationException
import org.springframework.security.oauth2.server.resource.BearerTokenError
import org.springframework.web.bind.annotation.ControllerAdvice
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.context.request.ServletWebRequest
import java.net.URI

/** 401 and 403 as ProblemDetail. Ranked just above the catch-all, which would turn them into a 500. */
@Hidden
@ControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE - 1)
class SecurityProblemAdvice {
    @ExceptionHandler(AuthenticationException::class)
    fun unauthenticated(ex: AuthenticationException, request: ServletWebRequest): ResponseEntity<ProblemDetail> {
        val bearerError = (ex as? OAuth2AuthenticationException)?.error as? BearerTokenError
        return problem(bearerError?.httpStatus ?: HttpStatus.UNAUTHORIZED, "A valid bearer token is required.", request)
    }

    @ExceptionHandler(AccessDeniedException::class)
    fun denied(request: ServletWebRequest): ResponseEntity<ProblemDetail> {
        val authentication = SecurityContextHolder.getContext().authentication
        return if (authentication == null || authentication is AnonymousAuthenticationToken) {
            problem(HttpStatus.UNAUTHORIZED, "A valid bearer token is required.", request)
        } else {
            problem(HttpStatus.FORBIDDEN, "You do not have permission to perform this operation.", request)
        }
    }

    private fun problem(status: HttpStatusCode, detail: String, request: ServletWebRequest): ResponseEntity<ProblemDetail> {
        val body = ProblemDetail.forStatusAndDetail(status, detail)
        body.instance = URI.create(request.request.requestURI)
        return ResponseEntity.status(status).body(body)
    }
}
