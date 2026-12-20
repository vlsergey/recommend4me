package io.github.vlsergey.recommend4me.access

import io.github.vlsergey.recommend4me.launcher.handOverPort
import java.net.InetAddress
import org.apache.catalina.Lifecycle
import org.apache.catalina.connector.Connector
import org.apache.tomcat.util.threads.VirtualThreadExecutor
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory
import org.springframework.boot.web.server.WebServerFactoryCustomizer
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(Listeners::class.java)

/**
 * THE SERVER LISTENS ON EXACTLY THESE ADDRESSES: the loopback of both families and this machine's own addresses inside
 * the networks the personal configuration opens it to — not on 0.0.0.0, which would hand the application to every
 * network the machine is on. The addresses are those of the moment of the start. Every address's connector serves its
 * requests as the first one does: on virtual threads when the application runs on them (`spring.threads.virtual
 * .enabled`) — Spring Boot gives them to the first connector alone.
 */
@Component
class Listeners(
    settings: AccessSettings,
    @Value("\${spring.threads.virtual.enabled:false}") private val virtualThreads: Boolean,
) : WebServerFactoryCustomizer<TomcatServletWebServerFactory> {

    private val addresses = Addresses(settings.networks.map(::Network))
    private val opened = settings.networks.isNotEmpty()

    override fun customize(factory: TomcatServletWebServerFactory) {
        val own = addresses.own()
        if (opened && own.isEmpty())
            log.warn("this machine has no address in the networks it is opened to: it is open to itself only")
        val all = listOf(InetAddress.getByName("127.0.0.1"), InetAddress.getByName("::1")) + own
        factory.setAddress(all.first())
        // Keep the launcher's page available while Spring creates the beans and opens the databases.
        factory.addConnectorCustomizers({ connector ->
            connector.setProperty("bindOnInit", "false")
            connector.addLifecycleListener { event ->
                if (event.type == Lifecycle.BEFORE_START_EVENT) handOverPort()
            }
        })
        all.drop(1).forEach { address ->
            factory.addAdditionalConnectors(
                Connector("HTTP/1.1").apply {
                    port = factory.port
                    setProperty("bindOnInit", "false")
                    setProperty("address", address.hostAddress.substringBefore('%'))
                    if (virtualThreads) protocolHandler.executor = VirtualThreadExecutor("tomcat-handler-")
                }
            )
        }
        log.info("listening on {}, port {}", all.joinToString { it.hostAddress.substringBefore('%') }, factory.port)
    }
}
