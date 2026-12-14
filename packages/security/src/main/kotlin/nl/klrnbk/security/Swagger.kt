package nl.klrnbk.security

import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.security.SecurityRequirement
import io.swagger.v3.oas.models.security.SecurityScheme
import org.springdoc.core.customizers.OpenApiCustomizer
import org.springdoc.core.customizers.OperationCustomizer
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.security.access.prepost.PreAuthorize

/** Adds the "Authorize" button to Swagger UI. */
internal fun bearerScheme() = OpenApiCustomizer { api ->
    val components = api.components ?: Components().also { api.components = it }
    components.addSecuritySchemes("bearer", SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer"))
    api.addSecurityItem(SecurityRequirement().addList("bearer"))
}

/** Shows an endpoint's `@PreAuthorize` expression in its description, including meta-annotations. */
internal fun requiredAuthority() = OperationCustomizer { operation, handler ->
    val annotation = AnnotatedElementUtils.findMergedAnnotation(handler.method, PreAuthorize::class.java)
        ?: AnnotatedElementUtils.findMergedAnnotation(handler.beanType, PreAuthorize::class.java)
    if (annotation != null) {
        val required = "Requires: <code>${annotation.value}</code>"
        operation.description = operation.description?.let { "$it<br/>$required" } ?: required
    }
    operation
}
