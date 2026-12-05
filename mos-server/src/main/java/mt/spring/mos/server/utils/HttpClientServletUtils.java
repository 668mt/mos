package mt.spring.mos.server.utils;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.classic.methods.*;
import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.core5.http.*;
import org.apache.hc.core5.http.io.entity.InputStreamEntity;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.http.message.BasicClassicHttpRequest;
import org.apache.hc.core5.http.message.BasicHeader;
import org.apache.tomcat.util.http.fileupload.IOUtils;
import org.jetbrains.annotations.Nullable;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.DefaultUriBuilderFactory;

import java.io.*;
import java.net.URI;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.GZIPInputStream;

@Slf4j
public class HttpClientServletUtils {
	
	public static CloseableHttpResponse httpClientUploadFile(CloseableHttpClient httpClient, String url, InputStream inputStream, String pathname) throws IOException {
		HttpPost httpPost = new HttpPost(url);
		MultipartEntityBuilder builder = MultipartEntityBuilder.create();
		ContentType contentType = ContentType.create("multipart/form-data", StandardCharsets.UTF_8);
		builder.setContentType(contentType);
		builder.addBinaryBody("file", inputStream, contentType, "file");// 文件流
		builder.addTextBody("pathname", pathname, contentType);// 类似浏览器表单提交，对应input的name和value
		HttpEntity entity = builder.build();
		httpPost.setEntity(entity);
		try {
			return httpClient.execute(httpPost);
		} finally {
			if (inputStream != null) {
				inputStream.close();
			}
		}
	}
	
	public static CloseableHttpResponse httpClientUploadFiles(CloseableHttpClient httpClient, String url, InputStream[] inputStreams, String[] pathnames) throws IOException {
		HttpPost httpPost = new HttpPost(url);
		MultipartEntityBuilder builder = MultipartEntityBuilder.create();
		ContentType contentType = ContentType.create("multipart/form-data", StandardCharsets.UTF_8);
		builder.setContentType(contentType);
		for (InputStream inputStream : inputStreams) {
			builder.addBinaryBody("files", inputStream, contentType, "files");// 文件流
		}
		for (String pathname : pathnames) {
			builder.addTextBody("pathnames", pathname, contentType);// 类似浏览器表单提交，对应input的name和value
		}
		HttpEntity entity = builder.build();
		httpPost.setEntity(entity);
		try {
			return httpClient.execute(httpPost);
		} finally {
			for (InputStream inputStream : inputStreams) {
				IOUtils.closeQuietly(inputStream);
			}
		}
	}
	
	public static CloseableHttpResponse forward(CloseableHttpClient httpclient, String method, String uri, HttpServletRequest request, MultiValueMap<String, String> headers, MultiValueMap<String, String> params, InputStream requestEntity) throws Exception {
		long contentLength = request.getContentLength();
		ContentType contentType = null;
		if (request.getContentType() != null) {
			contentType = ContentType.parse(request.getContentType());
		}
		InputStreamEntity entity = new InputStreamEntity(requestEntity, contentLength, contentType);
		ClassicHttpRequest httpRequest = buildHttpRequest(method, uri, entity, headers, params, request);
		HttpHost httpHost = getHttpHost(new URL(uri));
		return forwardRequest(httpclient, httpHost, httpRequest);
	}
	
	public static MultiValueMap<String, String> getRequestHeaders(HttpServletRequest request) {
		MultiValueMap<String, String> headers = new LinkedMultiValueMap<>();
		Enumeration<String> headerNames = request.getHeaderNames();
		while (headerNames.hasMoreElements()) {
			String name = headerNames.nextElement();
			if (!isIncludedHeader(name.toLowerCase(), true)) {
				continue;
			}
			Enumeration<String> headerValues = request.getHeaders(name);
			while (headerValues.hasMoreElements()) {
				String value = headerValues.nextElement();
				headers.add(name, value);
			}
		}
		return headers;
	}
	
	public static MultiValueMap<String, String> getQueryParams(HttpServletRequest request) {
		MultiValueMap<String, String> queryParams = new LinkedMultiValueMap<>();
		if (request.getQueryString() != null) {
			StringTokenizer st = new StringTokenizer(request.getQueryString(), "&");
			int i;
			while (st.hasMoreTokens()) {
				String s = st.nextToken();
				i = s.indexOf("=");
				if (i > 0 && s.length() >= i + 1) {
					String name = s.substring(0, i);
					String value = s.substring(i + 1);
					try {
						name = URLDecoder.decode(name, StandardCharsets.UTF_8);
					} catch (Exception ignored) {
					}
					try {
						value = URLDecoder.decode(value, StandardCharsets.UTF_8);
					} catch (Exception ignored) {
					}
					queryParams.add(name, value);
				} else if (i == -1) {
					String name = s;
					String value = "";
					try {
						name = URLDecoder.decode(name, StandardCharsets.UTF_8);
					} catch (Exception ignored) {
					}
					queryParams.add(name, value);
				}
			}
		}
		return queryParams;
	}
	
	public static CloseableHttpResponse get(CloseableHttpClient httpClient, String url) throws IOException {
		return httpClient.execute(getHttpHost(new URL(url)), new HttpGet(url));
	}
	
	public static CloseableHttpResponse delete(CloseableHttpClient httpClient, String url) throws IOException {
		HttpDelete httpDelete = new HttpDelete(url);
		return httpClient.execute(getHttpHost(new URL(url)), httpDelete);
	}
	
	public static MultiValueMap<String, String> getFormParams(HttpServletRequest request, MultiValueMap<String, String> queryParams) {
		MultiValueMap<String, String> formParams = new LinkedMultiValueMap<>();
		Enumeration<String> parameterNames = request.getParameterNames();
		while (parameterNames.hasMoreElements()) {
			String name = parameterNames.nextElement();
			boolean isQueryParam = false;
			for (Map.Entry<String, List<String>> queryParamEntry : queryParams.entrySet()) {
				if (name.equals(queryParamEntry.getKey())) {
					isQueryParam = true;
					break;
				}
			}
			if (isQueryParam) {
				continue;
			}
			String[] parameterValues = request.getParameterValues(name);
			for (String parameterValue : parameterValues) {
				formParams.add(name, parameterValue);
			}
		}
		return formParams;
	}
	
	public static String concatPostBody(MultiValueMap<String, String> formParams, boolean isUrlEncode) throws UnsupportedEncodingException {
		if (formParams == null || formParams.size() == 0) {
			return "";
		}
		StringBuilder body = new StringBuilder();
		for (Map.Entry<String, List<String>> stringListEntry : formParams.entrySet()) {
			List<String> values = stringListEntry.getValue();
			for (String value : values) {
				body.append("&").append(stringListEntry.getKey()).append("=");
				if (isUrlEncode) {
					body.append(URLEncoder.encode(value, "UTF-8"));
				} else {
					body.append(value);
				}
			}
		}
		return body.substring(1);
	}
	
	private static final DefaultUriBuilderFactory uriFactory = new DefaultUriBuilderFactory();
	
	public static void forward(CloseableHttpClient httpclient, String url, HttpServletRequest request, HttpServletResponse response, OutputStream outputStream, @Nullable Map<String, String> responseHeaders) throws Exception {
		forward(httpclient, url, request, response, outputStream, null, responseHeaders);
	}
	
	public static void forward(CloseableHttpClient httpclient, String url, HttpServletRequest request, HttpServletResponse response, OutputStream outputStream, @Nullable Map<String, String> requestHeaders, @Nullable Map<String, String> responseHeaders) throws Exception {
		uriFactory.setEncodingMode(DefaultUriBuilderFactory.EncodingMode.URI_COMPONENT);
		URI uri = uriFactory.expand(url);
		forward(httpclient, uri, request, response, outputStream, requestHeaders, responseHeaders);
	}
	
	public static void forward(CloseableHttpClient httpclient, URI uri, HttpServletRequest request, HttpServletResponse response, OutputStream outputStream, @Nullable Map<String, String> requestHeaders, @Nullable Map<String, String> responseHeaders) throws Exception {
		ContentType contentType = null;
		if (request.getContentType() != null) {
			contentType = ContentType.parse(request.getContentType());
		}
		HttpEntity entity = new InputStreamEntity(request.getInputStream(), request.getContentLength(), contentType);
		MultiValueMap<String, String> headers = getRequestHeaders(request);
		MultiValueMap<String, String> queryParams = getQueryParams(request);
		MultiValueMap<String, String> formParams = getFormParams(request, queryParams);
		if (requestHeaders != null) {
			for (Map.Entry<String, String> stringStringEntry : requestHeaders.entrySet()) {
				// HTTP header 名大小写不敏感，但 LinkedMultiValueMap 的 key 区分大小写。
				// getRequestHeaders() 用的是浏览器发来的原始大小写（如 If-Modified-Since），
				// 而这里传入的是小写 key，直接 set() 会产生两个并存的 key，导致覆盖失效。
				// 所以先按大小写不敏感地移除已有的同名 header，再设置新值。
				String lowerKey = stringStringEntry.getKey().toLowerCase();
				headers.keySet().removeIf(k -> k.equalsIgnoreCase(lowerKey));
				headers.set(lowerKey, stringStringEntry.getValue());
			}
		}
		if (!formParams.isEmpty()) {
			entity = new StringEntity(concatPostBody(formParams, true), contentType);
		}
		try {
			Collection<Part> parts = request.getParts();
			if (!parts.isEmpty()) {
				MultipartEntityBuilder builder = MultipartEntityBuilder.create();
				builder.setContentType(contentType);
				for (Part part : parts) {
					builder.addBinaryBody(part.getName(), part.getInputStream(), contentType, part.getSubmittedFileName());
				}
				if (!formParams.isEmpty()) {
					for (Map.Entry<String, List<String>> stringListEntry : formParams.entrySet()) {
						List<String> values = stringListEntry.getValue();
						for (String value : values) {
							builder.addTextBody(stringListEntry.getKey(), value, contentType);
						}
					}
				}
				entity = builder.build();
			}
		} catch (Exception ignored) {
		}
		ClassicHttpRequest httpRequest = buildHttpRequest(request.getMethod().toUpperCase(), uri, entity, headers, queryParams, request);
		HttpHost httpHost = getHttpHost(uri.toURL());
		try (CloseableHttpResponse closeableHttpResponse = forwardRequest(httpclient, httpHost, httpRequest)) {
			writeResponse(closeableHttpResponse, request, response, outputStream, responseHeaders);
		}
	}
	
	private static boolean isIgnoreHeader(String name) {
		List<String> ignoreList = Arrays.asList("Content-Encoding");
//		List<String> ignoreList = Arrays.asList("Access-Control-Allow-Origin",
//				"Access-Control-Request-Method",
//				"Access-Control-Request-Headers",
//				"Access-Control-Max-Age",
//				"Access-Control-Allow-Credentials",
//				"Content-Encoding", "Transfer-Encoding");
		for (String ignore : ignoreList) {
			if (ignore.equalsIgnoreCase(name)) {
				return true;
			}
		}
		return false;
	}
	
	public static void writeResponse(CloseableHttpResponse closeableHttpResponse, HttpServletRequest request, HttpServletResponse response, OutputStream outputStream, @Nullable Map<String, String> responseHeaders) throws Exception {
		Header[] allHeaders = closeableHttpResponse.getHeaders();
		for (Header header : allHeaders) {
			if (isIgnoreHeader(header.getName())) {
				continue;
			}
			response.setHeader(header.getName(), header.getValue());
		}
		response.setStatus(closeableHttpResponse.getCode());
		if (responseHeaders != null) {
			for (Map.Entry<String, String> stringStringEntry : responseHeaders.entrySet()) {
				response.setHeader(stringStringEntry.getKey(), stringStringEntry.getValue());
			}
		}
		HttpEntity entity = closeableHttpResponse.getEntity();
		if (entity != null) {
			InputStream content = entity.getContent();
			try {
				if (isGzipRequest(request)) {
					content = handleGzipStream(content);
				}
				if (response.getCharacterEncoding() == null) {
					response.setCharacterEncoding("UTF-8");
				}
//				Header header = closeableHttpResponse.getFirstHeader("content-length");
//				if (header == null && closeableHttpResponse.getHeaders("Transfer-Encoding") == null) {
//					response.setHeader("Transfer-Encoding", "chunked");
//				}
				writeResponse(content, outputStream);
				outputStream.flush();
			} finally {
				if (content != null) {
					content.close();
				}
				if (outputStream != null) {
					outputStream.close();
				}
			}
		}
	}
	
	public static InputStream handleGzipStream(InputStream in) throws Exception {
		// Record bytes read during GZip initialization to allow to rewind the stream if
		// needed
		//
		RecordingInputStream stream = new RecordingInputStream(in);
		try {
			return new GZIPInputStream(stream);
		} catch (java.util.zip.ZipException | java.io.EOFException ex) {
			if (stream.getBytesRead() == 0) {
				// stream was empty, return the original "empty" stream
				return in;
			} else {
				stream.reset();
				return stream;
			}
		} finally {
			stream.stopRecording();
		}
	}
	
	/**
	 * InputStream recording bytes read to allow for a reset() until recording is stopped.
	 */
	private static class RecordingInputStream extends InputStream {
		
		private InputStream delegate;
		
		private ByteArrayOutputStream buffer = new ByteArrayOutputStream();
		
		RecordingInputStream(InputStream delegate) {
			super();
			this.delegate = Objects.requireNonNull(delegate);
		}
		
		@Override
		public int read() throws IOException {
			int read = delegate.read();
			
			if (buffer != null && read != -1) {
				buffer.write(read);
			}
			
			return read;
		}
		
		@Override
		public int read(byte[] b, int off, int len) throws IOException {
			int read = delegate.read(b, off, len);
			
			if (buffer != null && read != -1) {
				buffer.write(b, off, read);
			}
			
			return read;
		}
		
		@Override
		public void reset() {
			if (buffer == null) {
				throw new IllegalStateException("Stream is not recording");
			}
			
			this.delegate = new SequenceInputStream(
				new ByteArrayInputStream(buffer.toByteArray()), delegate);
			this.buffer = new ByteArrayOutputStream();
		}
		
		public int getBytesRead() {
			return (buffer == null) ? -1 : buffer.size();
		}
		
		public void stopRecording() {
			this.buffer = null;
		}
		
		@Override
		public void close() throws IOException {
			this.delegate.close();
		}
		
	}
	
	public static boolean isGzipRequest(HttpServletRequest request) {
		String characterEncoding = request.getHeader("accept-encoding");
		return characterEncoding != null && characterEncoding.contains("gzip");
	}
	
	public static boolean isIncludedHeader(String headerName, boolean addHost) {
		switch (headerName) {
			case "host":
				if (addHost) {
					return true;
				}
			case "connection":
			case "content-length":
			case "server":
			case "transfer-encoding":
			case "x-application-context":
				return false;
			default:
				return true;
		}
	}
	
	public static void writeResponse(InputStream zin, OutputStream out) throws Exception {
		byte[] bytes = new byte[65536];
		int bytesRead;
		while ((bytesRead = zin.read(bytes)) != -1) {
			out.write(bytes, 0, bytesRead);
			// 每块都刷出，避免数据滞留在缓冲区。
			// 视频拖动（Range 请求）依赖小块数据及时到达，攒在缓冲里会导致播放器长时间拿不到数据而卡住。
			out.flush();
		}
	}
	
	public static HttpHost getHttpHost(URL host) {
		return new HttpHost(host.getProtocol(), host.getHost(), host.getPort());
	}
	
	public static CloseableHttpResponse forwardRequest(CloseableHttpClient httpclient, HttpHost httpHost, ClassicHttpRequest httpRequest) throws IOException {
		return httpclient.execute(httpHost, httpRequest);
	}
	
	private static String buildQueryParam(MultiValueMap<String, String> params) {
		if (params.isEmpty()) {
			return "";
		}
		StringBuilder sb = new StringBuilder();
		for (Map.Entry<String, List<String>> stringListEntry : params.entrySet()) {
			List<String> values = stringListEntry.getValue();
			for (String value : values) {
				sb.append("&").append(stringListEntry.getKey()).append("=").append(URLEncoder.encode(value, StandardCharsets.UTF_8));
			}
		}
		return sb.substring(1);
	}
	
	public static ClassicHttpRequest buildHttpRequest(String method, String uri, HttpEntity entity, MultiValueMap<String, String> headers, MultiValueMap<String, String> queryParams, HttpServletRequest request) {
		if (!queryParams.isEmpty()) {
			uri += "?" + buildQueryParam(queryParams);
		}
		try {
			return buildHttpRequest(method, new URL(uri).toURI(), entity, headers, queryParams, request);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}
	
	public static ClassicHttpRequest buildHttpRequest(String method, URI uri, HttpEntity entity, MultiValueMap<String, String> headers, MultiValueMap<String, String> queryParams, HttpServletRequest request) {
		ClassicHttpRequest httpRequest;
		switch (method.toUpperCase()) {
			case "POST":
				HttpPost httpPost = new HttpPost(uri);
				httpRequest = httpPost;
				httpPost.setEntity(entity);
				break;
			case "PUT":
				HttpPut httpPut = new HttpPut(uri);
				httpRequest = httpPut;
				httpPut.setEntity(entity);
				break;
			case "PATCH":
				HttpPatch httpPatch = new HttpPatch(uri);
				httpRequest = httpPatch;
				httpPatch.setEntity(entity);
				break;
			case "DELETE":
				HttpDelete httpDelete = new HttpDelete(uri);
				httpRequest = httpDelete;
				httpDelete.setEntity(entity);
				break;
			default:
				httpRequest = new BasicClassicHttpRequest(method, uri.toString());
		}
		
		httpRequest.setHeaders(convertHeaders(headers));
		return httpRequest;
	}
	
	public static Header[] convertHeaders(MultiValueMap<String, String> headers) {
		List<Header> list = new ArrayList<>();
		for (String name : headers.keySet()) {
			for (String value : headers.get(name)) {
				list.add(new BasicHeader(name, value));
			}
		}
		return list.toArray(new Header[0]);
	}
	
}