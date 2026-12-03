package mt.spring.mos.server.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.catalina.connector.Connector;
import org.apache.coyote.AbstractProtocol;
import org.apache.coyote.ProtocolHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Tomcat Web 容器参数调优。
 * <p>
 * mos-server 是反向代理：收到请求后从 mos-client 拉文件再吐给客户端，
 * 每个请求会独占一个 Tomcat 工作线程直到整个响应写完。
 * 回源链路（CDN → 本机）丢包时，线程会被拖住十几秒，
 * 默认 200 个线程很快被打满，新请求只能排队，表现为 3~11 秒的响应延迟。
 * <p>
 * ⚠️ Spring Boot 3.0 的线程数属性是 {@code server.tomcat.threads.max}
 * （3.0 改成了嵌套结构，2.x 的 {@code server.tomcat.max-threads} 已失效）。
 * 这里仍然在代码里显式设置一遍，双保险：
 * 属性万一没被正确绑定（bootstrap.properties + Nacos 双数据源下 property source
 * 加载时序敏感），代码里的设置也能保证生效。
 *
 * @Author Martin
 */
@Slf4j
@Configuration
public class TomcatWebServerConfig {

	/**
	 * 工作线程数。回源丢包时单请求会长时间占用线程，这里放宽上限，
	 * 让线程池能扛住 CDN 回源高峰，而不是让请求排队。
	 */
	@Value("${mos.server.tomcat.max-threads:500}")
	private int maxThreads;

	/**
	 * 最大连接数，需 >= maxThreads，否则多出来的线程拿不到连接。
	 */
	@Value("${mos.server.tomcat.max-connections:2000}")
	private int maxConnections;

	/**
	 * keep-alive 连接空闲存活时间（毫秒）。
	 * 客户端/CDN 异常断开后连接若没被及时回收，线程会一直挂在上面。
	 */
	@Value("${mos.server.tomcat.connection-timeout:20000}")
	private int connectionTimeout;

	/**
	 * bean 名不能叫 {@code tomcatWebServerFactoryCustomizer} ——
	 * Spring Boot 自带的 EmbeddedWebServerFactoryCustomizerAutoConfiguration 里
	 * 已经有同名的 bean，重名会直接启动失败（overriding is disabled）。
	 */
	@Bean("mosTomcatWebServerFactoryCustomizer")
	public WebServerFactoryCustomizer<TomcatServletWebServerFactory> tomcatWebServerFactoryCustomizer() {
		return factory -> {
			factory.addConnectorCustomizers((Connector connector) -> {
				// 线程数/最大连接数挂在 ProtocolHandler（AbstractProtocol）上，
				// Connector 本身只有 setProperty 这一个入口，
				// 但 connector.setProperty("maxThreads", ...) 也能透传到 ProtocolHandler，
				// 这里用强转更明确。
				ProtocolHandler handler = connector.getProtocolHandler();
				if (handler instanceof AbstractProtocol) {
					AbstractProtocol<?> protocol = (AbstractProtocol<?>) handler;
					protocol.setMaxThreads(maxThreads);
					protocol.setMaxConnections(maxConnections);
				}
				connector.setProperty("connectionTimeout", String.valueOf(connectionTimeout));
			});
			log.info("Tomcat 配置: maxThreads={}, maxConnections={}, connectionTimeout={}ms",
					maxThreads, maxConnections, connectionTimeout);
		};
	}
}
