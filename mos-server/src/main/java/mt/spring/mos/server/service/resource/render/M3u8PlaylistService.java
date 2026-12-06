package mt.spring.mos.server.service.resource.render;

import mt.spring.mos.server.service.AccessControlService;
import mt.spring.mos.server.service.DirService;
import mt.spring.mos.server.service.ResourceService;
import mt.utils.common.Assert;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * m3u8 播放列表渲染（带缓存）
 * <p>
 * 缓存整份渲染结果，使分片 URL 在 TTL 内保持不变 —— 浏览器/CDN 才能命中缓存。
 * 只缓存签名剩余有效期足够长的请求（>= 2 小时），避免缓存到快过期的签名。
 * <p>
 * 注意：必须由外部 bean 调用（M3u8Render），类内自调用不会走 Spring 代理、缓存不生效。
 *
 * @Author Martin
 */
@Service
public class M3u8PlaylistService {
	@Autowired
	@Qualifier("httpRestTemplate")
	private RestTemplate httpRestTemplate;
	@Autowired
	private DirService dirService;
	@Autowired
	private AccessControlService accessControlService;
	
	@Cacheable(value = "m3u8Cache",
		key = "#openId + ':' + #bucketName + ':' + #pathname + ':' + #expireSeconds",
		condition = "#expireSeconds != null && #expireSeconds >= 172800")
	public String render(Long openId, String bucketName, String pathname, String desUrl, Long expireSeconds) {
		String m3u8 = httpRestTemplate.getForObject(desUrl, String.class);
		Assert.notNull(m3u8, "资源访问错误：" + desUrl);
		String parentPath = dirService.getParentPath(pathname);
		return accessControlService.useMosSdk(openId, bucketName, mosSdk ->
			Stream.of(m3u8.split("\n"))
				.map(s -> {
					if (!s.startsWith("#") && s.endsWith(".ts")) {
						String tsPathname = s.startsWith("/") ? s : "/" + s;
						tsPathname = parentPath + tsPathname;
						String sign = mosSdk.getSign(tsPathname, expireSeconds, TimeUnit.SECONDS);
						return s + "?sign=" + sign;
					} else {
						return s;
					}
				})
				.collect(Collectors.joining("\n")));
	}
}
