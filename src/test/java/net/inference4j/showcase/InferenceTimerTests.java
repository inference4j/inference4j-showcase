package net.inference4j.showcase;

import java.util.List;
import java.util.function.Consumer;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.InstanceOfAssertFactories.STRING;

class InferenceTimerTests {

	private final ListAppender<ILoggingEvent> logs = new ListAppender<>();

	private final Logger logger = (Logger) LoggerFactory.getLogger(InferenceTimer.class);

	@BeforeEach
	void captureLogs() {
		logs.start();
		logger.addAppender(logs);
	}

	@AfterEach
	void releaseLogs() {
		logger.detachAppender(logs);
		RequestContextHolder.resetRequestAttributes();
	}

	@Test
	void measureReturnsTheResultAndLogsOneLine() {
		var timed = new InferenceTimer(true).measure("sentiment", "distilbert-sentiment", () -> "POSITIVE");

		assertThat(timed.value()).isEqualTo("POSITIVE");
		assertThat(timed.nanos()).isPositive();
		assertThat(messages()).singleElement(STRING)
			.matches("inference task=sentiment model=distilbert-sentiment ms=\\d+\\.\\d");
	}

	@Test
	void callsOnARequestThreadAreKeptForServerTiming() {
		var request = new MockHttpServletRequest();
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
		var timer = new InferenceTimer(true);

		timer.time("segmentation-detect", "detector", () -> 1);
		timer.time("segmentation-encode", "sam \"tiny\"", () -> 2);

		@SuppressWarnings("unchecked")
		var timings = (List<InferenceTimer.Timing>) request.getAttribute(InferenceTimer.TIMINGS_ATTRIBUTE);
		assertThat(ServerTimingAdvice.header(timings)).matches(
				"segmentation-detect;dur=\\d+\\.\\d;desc=\"detector\", segmentation-encode;dur=\\d+\\.\\d;desc=\"sam \\\\\"tiny\\\\\"\"");
	}

	@Test
	void disabledTimerStillMeasuresButLogsAndKeepsNothing() {
		var request = new MockHttpServletRequest();
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
		var timer = new InferenceTimer(false);

		var timed = timer.measure("ocr", "ocr-paddle", () -> "text");
		var stream = timer.stream("gpt2", "gpt2", "tokens");
		stream.wrap(token -> {
		}).accept("a");
		stream.done();
		var session = timer.session("live-transcription", "moonshine-small");
		session.time(1.0, () -> {
		});
		session.close();

		assertThat(timed.value()).isEqualTo("text");
		assertThat(messages()).isEmpty();
		assertThat(request.getAttribute(InferenceTimer.TIMINGS_ATTRIBUTE)).isNull();
	}

	@Test
	void streamLogsTimeToFirstItemAndRate() {
		var timer = new InferenceTimer(true);
		var stream = timer.stream("text-generation", "phi3", "tokens");
		Consumer<String> callback = stream.wrap(token -> {
		});

		callback.accept("Hello");
		callback.accept(" world");
		stream.done(3);

		assertThat(messages()).singleElement(STRING)
			.matches("inference task=text-generation model=phi3 first_ms=\\d+\\.\\d ms=\\d+\\.\\d tokens=3 tokens_per_s=\\d+\\.\\d");
	}

	@Test
	void streamWithoutItemsHasNoFirstTime() {
		var stream = new InferenceTimer(true).stream("text-to-speech", "tts-kitten", "chunks");

		stream.done();

		assertThat(messages()).singleElement(STRING)
			.contains("first_ms=- ")
			.contains("chunks=0");
	}

	@Test
	void sessionLogsOneSummaryWithTheRealTimeFactor() {
		var session = new InferenceTimer(true).session("live-transcription", "moonshine-small");

		for (int i = 0; i < 20; i++) {
			session.time(0.5, () -> {
			});
		}
		session.time(0, () -> {
		});
		session.close();

		assertThat(messages()).singleElement(STRING)
			.matches("inference task=live-transcription model=moonshine-small session calls=21 ms=\\d+\\.\\d "
					+ "mean_ms=\\d+\\.\\d p95_ms=\\d+\\.\\d max_ms=\\d+\\.\\d audio_s=10\\.0 rtf=\\d+\\.\\d{3}");
	}

	@Test
	void sessionWithoutCallsLogsNothing() {
		new InferenceTimer(true).session("live-transcription", "moonshine-tiny").close();

		assertThat(messages()).isEmpty();
	}

	private List<String> messages() {
		return logs.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
	}

}
