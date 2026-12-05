package mt.spring.mos.server.service.resource.render;

import lombok.extern.slf4j.Slf4j;
import mt.spring.mos.server.entity.po.Resource;
import mt.spring.mos.server.service.AuditService;
import mt.spring.mos.server.service.CacheControlService;
import mt.spring.mos.server.utils.HttpClientServletUtils;
import org.apache.commons.lang.StringUtils;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.http.ConnectionClosedException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.servlet.ModelAndView;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * @Author Martin
 * @Date 2020/10/31
 */
@Slf4j
public abstract class AbstractRender implements ResourceRender {
	@Autowired
	protected CloseableHttpClient httpClient;
	@Autowired
	protected AuditService auditService;
	@Autowired
	private CacheControlService cacheControlService;
	
	protected final AntPathMatcher antPathMatcher = new AntPathMatcher("/");
	
	public abstract void addSuffixPatterns(Set<String> suffixPatterns);
	
	@Override
	public String getContentType(Resource resource) {
		if (StringUtils.isNotBlank(resource.getContentType())) {
			return resource.getContentType();
		}
		return getDefaultContentType(resource);
	}
	
	protected abstract String getDefaultContentType(Resource resource);
	
	
	@Override
	public boolean shouldRend(HttpServletRequest request, Content content) {
		Resource resource = content.getResource();
		if (resource == null) {
			return false;
		}
		Set<String> suffixs = new HashSet<>();
		addSuffixPatterns(suffixs);
		String fileName = resource.getName();
		
		for (String suffix : suffixs) {
			if (antPathMatcher.match(suffix, fileName) || antPathMatcher.match(suffix.toUpperCase(), fileName)) {
				return true;
			}
		}
		return false;
	}
	
	@Override
	public ModelAndView rend(ModelAndView modelAndView, HttpServletRequest request, HttpServletResponse response, Content content) throws Exception {
		Map<String, String> requestHeaders = new HashMap<>();
		Map<String, String> responseHeaders = new HashMap<>();
		Resource resource = content.getResource();
		Long bucketId = content.getBucket().getId();
		String desUrl = content.getDesUrl();
		responseHeaders.put("content-type", getContentType(resource));
		if (cacheControlService.needNoCache(resource.getId(), content.isThumb())) {
			requestHeaders.put("if-modified-since", "-1");
			cacheControlService.clearNoCache(resource.getId(), content.isThumb());
		}
		// Range 请求必须剥掉 If-Modified-Since，否则后端会返回 304 且不给任何数据。
		//
		// RFC 7232 §3.2：If-Modified-Since 只对「无条件 GET」有意义，当请求包含 Range 时应当被忽略；
		// RFC 7233 §3.1：含 Range 的 GET 应返回 206 Partial Content。
		//
		// 现象：视频拖动进度条时，浏览器因为已缓存文件头会自动带上 If-Modified-Since，
		// 后端（Spring ResourceHttpRequestHandler）先判断该头并返回 304，浏览器拿不到新数据，视频卡住。
		// 这里用 "-1" 覆盖掉（与上方 no-cache 逻辑同一做法），强制后端按 Range 返回 206。
		if (request.getHeader("Range") != null) {
			requestHeaders.put("if-modified-since", "-1");
		}
		OutputStream auditStream = auditService.createReadAuditStream(response.getOutputStream(), bucketId);
		try {
			HttpClientServletUtils.forward(httpClient, desUrl, request, response, auditStream, requestHeaders, responseHeaders);
		} catch (ConnectionClosedException e) {
			log.warn("连接已关闭：{}", e.getMessage());
		}
		return null;
	}
}
