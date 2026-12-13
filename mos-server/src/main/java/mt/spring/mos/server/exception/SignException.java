package mt.spring.mos.server.exception;

import lombok.EqualsAndHashCode;

/**
 * 签名校验相关异常（签名缺失 / 过期 / 无权限 / 校验失败）。
 * <p>
 * 单独抛这个异常是为了让 {@code ExceptionHandle} 返回 <b>HTTP 403</b>，
 * 而不是默认的 200 —— 200 的 JSON 错误体会被 CDN / 浏览器当成正常资源缓存。
 *
 * @Author Martin
 */
@EqualsAndHashCode(callSuper = false)
public class SignException extends RuntimeException {
	private static final long serialVersionUID = 8457203123456789012L;

	public SignException(String message) {
		super(message);
	}

	public SignException(String message, Throwable cause) {
		super(message, cause);
	}
}
