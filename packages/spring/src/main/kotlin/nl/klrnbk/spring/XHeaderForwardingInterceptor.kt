package nl.klrnbk.spring

import org.springframework.http.HttpRequest
import org.springframework.http.client.ClientHttpRequestExecution
import org.springframework.http.client.ClientHttpRequestInterceptor
import org.springframework.http.client.ClientHttpResponse
import org.springframework.web.context.request.RequestContextHolder
import org.springframework.web.context.request.ServletRequestAttributes

/**
 * Copies the `x-` headers of the request being handled onto an outgoing call. Add it per client:
 * `builder.requestInterceptor(xHeaderForwardingInterceptor)`. Outside a request it does nothing.
 */
class XHeaderForwardingInterceptor : ClientHttpRequestInterceptor {
    override fun intercept(
        request: HttpRequest,
        body: ByteArray,
        execution: ClientHttpRequestExecution,
    ): ClientHttpResponse {
        val incoming = (RequestContextHolder.getRequestAttributes() as? ServletRequestAttributes)?.request
        incoming?.headerNames?.asSequence()
            ?.filter { it.startsWith("x-", ignoreCase = true) }
            // x-forwarded-* describes the incoming hop; passing it on would mislead the next proxy.
            ?.filterNot { it.startsWith("x-forwarded-", ignoreCase = true) }
            ?.filter { request.headers[it] == null }
            ?.forEach { request.headers.addAll(it, incoming.getHeaders(it).toList()) }

        return execution.execute(request, body)
    }
}
