package mt.spring.mos.server.controller;

import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.OutputStream;

/**
 * @Author Martin
 * @Date 2020/12/19
 */
public class ReadableOutputStream extends OutputStream {
	private final OutputStream outputStream;
	private long readed;
	/**
	 * 已经上报过的字节数。
	 * <p>
	 * 上报采用「增量」而非「累计值」，原因见 {@link #report(long)}：
	 * flush() 与 close() 都会触发上报，若直接上报累计值，同一批字节会被重复累加。
	 */
	private long reported;
	private final ReadEvent readEvent;
	
	public interface ReadEvent {
		void onFlush(long readed);
		
		void onClose(long readed);
		
		void onException(long readed, IOException e);
	}
	
	public ReadableOutputStream(OutputStream outputStream, ReadEvent readEvent) {
		this.outputStream = outputStream;
		this.readEvent = readEvent;
	}
	
	@Override
	public void write(int b) throws IOException {
		try {
			outputStream.write(b);
			readed += b;
		} catch (IOException e) {
			readEvent.onException(readed, e);
			throw e;
		}
	}
	
	@Override
	public void write(@NotNull byte[] b) throws IOException {
		try {
			outputStream.write(b);
			readed += b.length;
		} catch (IOException e) {
			readEvent.onException(readed, e);
			throw e;
		}
	}
	
	@Override
	public void write(@NotNull byte[] b, int off, int len) throws IOException {
		try {
			outputStream.write(b, off, len);
			readed += len;
		} catch (IOException e) {
			readEvent.onException(readed, e);
			throw e;
		}
	}
	
	@Override
	public void flush() throws IOException {
		outputStream.flush();
		report(readed);
	}
	
	@Override
	public void close() throws IOException {
		outputStream.close();
		report(readed);
	}
	
	/**
	 * 上报自上次上报以来新增的字节数。
	 * <p>
	 * 这里必须上报「增量」而不是「累计值」：{@code flush()} 与 {@code close()} 都会走到这里，
	 * 且 {@code MosHitsRecorder.recordHits} 内部是 {@code AtomicLong.getAndAdd}（累加语义）。
	 * 若上报累计值，同一批字节会被重复累加，导致流量统计虚高。
	 * <p>
	 * 改动前的实现正是上报累计值，且 {@code writeResponse} 结尾的 flush() 与 finally 中的 close()
	 * 各触发一次，所以旧版本的流量统计本身就虚高约一倍。
	 *
	 * @param current 当前已写入的总字节数
	 */
	private void report(long current) {
		long delta = current - reported;
		if (delta > 0) {
			reported = current;
			readEvent.onFlush(delta);
		}
	}
}
