package mt.spring.mos.server.config;

import mt.spring.redis.config.RedisCacheSupport;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * @Author Martin
 * @Date 2023/4/2
 */
@Component
public class RedisCacheSupportImpl implements RedisCacheSupport {
	
	@Override
	public Map<String, RedisCacheConfiguration> getConfigurations(RedisCacheConfiguration config) {
		Map<String, RedisCacheConfiguration> configMap = new HashMap<>();
		configMap.put("permCache", config.entryTtl(Duration.ofDays(7)));
		configMap.put("bucketCache", config.entryTtl(Duration.ofDays(7)));
		configMap.put("accessControlCache", config.entryTtl(Duration.ofDays(7)));
		configMap.put("statisticHourCache", config.entryTtl(Duration.ofHours(2)));
		configMap.put("statisticDayCache", config.entryTtl(Duration.ofDays(1)));
		configMap.put("resourceCache", config.entryTtl(Duration.ofDays(7)));
		// m3u8 播放列表：缓存 1 小时，保证分片 URL 稳定；只缓存签名有效期 >= 2h 的请求
		configMap.put("m3u8Cache", config.entryTtl(Duration.ofHours(1)));
		return configMap;
	}
}
