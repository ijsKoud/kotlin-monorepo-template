package nl.klrnbk.spring

import io.swagger.v3.oas.annotations.Hidden
import org.slf4j.LoggerFactory
import org.springframework.core.Ordered
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.core.annotation.Order
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.web.ErrorResponse
import org.springframework.web.bind.annotation.ControllerAdvice
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.context.request.ServletWebRequest
import org.springframework.web.context.request.WebRequest
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler
import java.net.URI

/**
 * Renders every error as a ProblemDetail. The parent class covers Spring MVC's own exceptions (404, 405, ...).
 * An application can take over an exception with its own `@ControllerAdvice`.
 */
@Hidden
@ControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
class ProblemDetailsAdvice : ResponseEntityExceptionHandler() {
    private val log = LoggerFactory.getLogger(javaClass)

    @ExceptionHandler(Exception::class)
    fun handleUnexpected(ex: Exception, request: WebRequest): ResponseEntity<Any> {
        if (ex is ErrorResponse) return createResponseEntity(ex.body, ex.headers, ex.statusCode, request)

        val annotation = AnnotatedElementUtils.findMergedAnnotation(ex.javaClass, ResponseStatus::class.java)
        val status = annotation?.code ?: HttpStatus.INTERNAL_SERVER_ERROR
        if (status.is5xxServerError) log.error("Unhandled exception", ex)

        // Never the exception message: it can hold internals.
        val detail = annotation?.reason?.ifBlank { null }
            ?: if (status.is5xxServerError) "An unexpected error occurred." else status.reasonPhrase
        return createResponseEntity(ProblemDetail.forStatusAndDetail(status, detail), HttpHeaders(), status, request)
    }

    override fun createResponseEntity(
        body: Any?,
        headers: HttpHeaders,
        statusCode: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any> {
        if (body is ProblemDetail && body.instance == null && request is ServletWebRequest) {
            body.instance = URI.create(request.request.requestURI)
        }
        return ResponseEntity(body, headers, statusCode)
    }
}
