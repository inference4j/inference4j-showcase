package net.inference4j.showcase.core.audio;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.function.Supplier;

import io.github.inference4j.audio.SileroVadDetector;
import io.github.inference4j.audio.VoiceActivityDetector;
import io.github.inference4j.audio.VoiceSegment;
import io.github.inference4j.preprocessing.audio.AudioData;
import io.github.inference4j.preprocessing.audio.AudioLoader;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;

/**
 * Voice activity detection using the framework's {@link VoiceActivityDetector} bean when supplied, falling back to
 * {@link LoadedModelCache}. Uses pure-Java {@link AudioLoader} so no {@code javax.sound.sampled} dependency remains.
 */
public class VoiceActivityService {

	public record VadResult(float totalDuration, List<VoiceSegment> segments) {
	}

	private final LoadedModelCache cache;
	private final InferenceTimer timer;
	private final Supplier<VoiceActivityDetector> defaultDetector;

	public VoiceActivityService(LoadedModelCache cache, InferenceTimer timer) {
		this(cache, timer, null);
	}

	public VoiceActivityService(LoadedModelCache cache, InferenceTimer timer,
			Supplier<VoiceActivityDetector> defaultDetector) {
		this.cache = cache;
		this.timer = timer;
		this.defaultDetector = defaultDetector;
	}

	public VadResult detect(InputStream audioStream) throws IOException {
		Path tmp = Files.createTempFile("vad-", ".wav");
		try {
			Files.copy(audioStream, tmp, StandardCopyOption.REPLACE_EXISTING);
			float duration = audioDuration(tmp);
			VoiceActivityDetector detector = detector();
			List<VoiceSegment> segments = timer.time("voice-activity", "silero-vad", () -> detector.detect(tmp));
			return new VadResult(duration, segments);
		}
		finally {
			Files.deleteIfExists(tmp);
		}
	}

	private VoiceActivityDetector detector() {
		if (defaultDetector != null) {
			VoiceActivityDetector supplied = defaultDetector.get();
			if (supplied != null) {
				return supplied;
			}
		}
		return cache.get("silero-vad", () -> SileroVadDetector.builder().modelSource(cache.modelSource()).build());
	}

	private static float audioDuration(Path path) {
		try {
			AudioData data = AudioLoader.load(path);
			if (data.sampleRate() <= 0) {
				throw new BadRequestException("Unsupported audio format");
			}
			return (float) data.samples().length / data.sampleRate();
		}
		catch (RuntimeException e) {
			throw new BadRequestException("Unsupported audio format", e);
		}
	}

}
