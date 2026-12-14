package nl.klrnbk.security

import org.springframework.security.access.prepost.PreAuthorize

/** Only for tokens of an Authentik service account. */
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@PreAuthorize("hasAuthority('SCOPE_goauthentik.io/service-account')")
annotation class ServiceAccountOnly
