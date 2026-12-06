package mt.spring.mos.server.service.resource.render;

import mt.spring.mos.server.config.aop.MosContext;
import mt.spring.mos.server.entity.po.Resource;
import mt.spring.mos.server.service.ResourceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.ModelAndView;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * @Author Martin
 * @Date 2021/2/2
 */
@Component
public class M3u8Render implements ResourceRender {
	@Autowired
	private ResourceService resourceService;
	@Autowired
	private M3u8PlaylistService m3u8PlaylistService;
	
	@Override
	public boolean shouldRend(HttpServletRequest request, Content content) {
		Resource resource = content.getResource();
		if (content.getRender() || !resource.getName().trim().toLowerCase().endsWith(".m3u8")) {
			return false;
		}
		MosContext context = MosContext.getContext();
		return context.getOpenId() != null;
	}
	
	@Override
	public ModelAndView rend(ModelAndView modelAndView, HttpServletRequest request, HttpServletResponse response, Content content) throws Exception {
		String pathname = resourceService.getPathname(content.getResource());
		MosContext context = MosContext.getContext();
		// 整份 playlist 走缓存：TTL 内分片 URL 保持不变
		String m3u8 = m3u8PlaylistService.render(context.getOpenId(), content.getBucket().getBucketName(),
			pathname, content.getDesUrl(), context.getExpireSeconds());
		String contentType = getContentType(content.getResource());
		response.setContentType(contentType);
		response.getWriter().write(m3u8);
		return null;
	}
	
	@Override
	public String getContentType(Resource resource) {
//		httpServletResponse.setContentType("application/vnd.apple.mpegURL");
		return "application/vnd.apple.mpegURL";
	}
	
	@Override
	public int getOrder() {
		return -20;
	}
}
