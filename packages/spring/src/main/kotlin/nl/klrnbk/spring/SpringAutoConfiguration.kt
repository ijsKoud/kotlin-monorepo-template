package nl.klrnbk.spring

import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.info.Info
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.core.env.Environment
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

@ConfigurationProperties("klrnbk.swagger")
data class SwaggerProperties(val title: String? = null, val description: String? = null)

@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableConfigurationProperties(SwaggerProperties::class)
class SpringAutoConfiguration : WebMvcConfigurer {
    override fun addViewControllers(registry: ViewControllerRegistry) {
        registry.addRedirectViewController("/", "/swagger-ui.html")
    }

    @Bean
    fun problemDetailsAdvice() = ProblemDetailsAdvice()

    @Bean
    fun xHeaderForwardingInterceptor() = XHeaderForwardingInterceptor()

    @Bean
    @ConditionalOnMissingBean
    fun openApi(properties: SwaggerProperties, environment: Environment): OpenAPI = OpenAPI().info(
        Info()
            .title(properties.title ?: environment.getProperty("spring.application.name", "API"))
            .description(properties.description),
    )
}
