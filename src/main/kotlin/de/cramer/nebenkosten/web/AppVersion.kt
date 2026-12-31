package de.cramer.nebenkosten.web

import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.info.BuildProperties
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Version of the application for the footer, available in the templates as `${@appVersion}`: build time and commit from
 * META-INF/build-info.properties, which only exists in the jar (see jarBuildInfo in build.gradle.kts). Without the file
 * (bootRun) or one of the values [known] is false.
 */
@Component("appVersion")
class AppVersion(
    buildProperties: ObjectProvider<BuildProperties>,
    private val clock: Clock,
) {
    private val properties: BuildProperties? = buildProperties.ifAvailable
    private val time: Instant? = properties?.time

    /** Short hash, followed by `+` if there were uncommitted changes. */
    val commit: String? = properties?.get("commit")?.takeIf { it.isNotBlank() }

    val known: Boolean = commit != null && time != null

    /** Build time in the time zone of the server. */
    fun formatTime(locale: Locale): String =
        time?.atZone(clock.zone)?.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale)).orEmpty()
}
