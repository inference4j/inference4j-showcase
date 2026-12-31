package net.inference4j.showcase.micronaut;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.inference4j.audio.VoiceActivityDetector;
import io.github.inference4j.model.ModelSource;
import io.micronaut.context.BeanProvider;
import io.micronaut.context.annotation.Bean;
import io.micronaut.context.annotation.Factory;
import io.micronaut.context.annotation.Value;
import jakarta.inject.Named;
import jakarta.inject.Singleton;
import net.inference4j.showcase.core.Accelerators;
import net.inference4j.showcase.core.ChinookDatabase;
import net.inference4j.showcase.core.GenaiGateway;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.UnsupportedGenaiGateway;
import net.inference4j.showcase.core.audio.LiveTranscriptionService;
import net.inference4j.showcase.core.audio.SpeechToTextService;
import net.inference4j.showcase.core.audio.TextToSpeechService;
import net.inference4j.showcase.core.audio.VoiceActivityService;
import net.inference4j.showcase.core.nlp.DecisionService;
import net.inference4j.showcase.core.nlp.Gpt2Service;
import net.inference4j.showcase.core.nlp.GrammarService;
import net.inference4j.showcase.core.nlp.NerService;
import net.inference4j.showcase.core.nlp.PiiService;
import net.inference4j.showcase.core.nlp.PromptInjectionService;
import net.inference4j.showcase.core.nlp.RerankService;
import net.inference4j.showcase.core.nlp.SentimentService;
import net.inference4j.showcase.core.nlp.SummarizationService;
import net.inference4j.showcase.core.nlp.Text2SqlService;
import net.inference4j.showcase.core.nlp.TranslationService;
import net.inference4j.showcase.core.nlp.ZeroShotService;
import net.inference4j.showcase.core.vision.DepthEstimationService;
import net.inference4j.showcase.core.vision.ImageClassificationService;
import net.inference4j.showcase.core.vision.ObjectDetectionService;
import net.inference4j.showcase.core.vision.OcrService;
import net.inference4j.showcase.core.vision.PoseDetectionService;
import net.inference4j.showcase.core.vision.SegmentationService;
import net.inference4j.showcase.core.vision.TextDetectionService;
import net.inference4j.showcase.core.vision.VisualSearchService;

@Factory
public class ShowcaseMicronautFactory {

	@Singleton
	@Bean(preDestroy = "close")
	LoadedModelCache loadedModelCache(BeanProvider<ModelSource> modelSource,
			@Value("${showcase.model-cache.idle-timeout:10m}") Duration idleTimeout) {
		return new LoadedModelCache(modelSource.isUnique() ? modelSource.get() : null, idleTimeout);
	}

	@Singleton
	Accelerators accelerators() {
		return new Accelerators();
	}

	@Singleton
	InferenceTimer inferenceTimer(@Value("${showcase.timing.enabled:true}") boolean enabled) {
		return new InferenceTimer(enabled);
	}

	@Singleton
	ChinookDatabase chinookDatabase() {
		return new ChinookDatabase();
	}

	@Singleton
	GenaiGateway genaiGateway(LoadedModelCache cache, InferenceTimer timer) {
		try {
			Class<?> impl = Class.forName("net.inference4j.showcase.genai.OnnxGenaiGateway");
			return (GenaiGateway) impl.getConstructor(LoadedModelCache.class, InferenceTimer.class)
				.newInstance(cache, timer);
		}
		catch (ClassNotFoundException e) {
			return new UnsupportedGenaiGateway();
		}
		catch (ReflectiveOperationException e) {
			throw new IllegalStateException("Failed to initialize OnnxGenaiGateway", e);
		}
	}

	@Singleton
	@Named("showcase-sse")
	@Bean(preDestroy = "shutdownNow")
	ExecutorService sseExecutor() {
		return Executors.newCachedThreadPool(r -> {
			Thread t = new Thread(r, "showcase-sse");
			t.setDaemon(true);
			return t;
		});
	}

	@Singleton
	SentimentService sentimentService(LoadedModelCache cache, InferenceTimer timer) {
		return new SentimentService(cache, timer);
	}

	@Singleton
	GrammarService grammarService(LoadedModelCache cache, InferenceTimer timer) {
		return new GrammarService(cache, timer);
	}

	@Singleton
	PromptInjectionService promptInjectionService(LoadedModelCache cache, InferenceTimer timer) {
		return new PromptInjectionService(cache, timer);
	}

	@Singleton
	NerService nerService(LoadedModelCache cache, InferenceTimer timer) {
		return new NerService(cache, timer);
	}

	@Singleton
	PiiService piiService(LoadedModelCache cache, InferenceTimer timer) {
		return new PiiService(cache, timer);
	}

	@Singleton
	ZeroShotService zeroShotService(LoadedModelCache cache, InferenceTimer timer) {
		return new ZeroShotService(cache, timer);
	}

	@Singleton
	DecisionService decisionService(LoadedModelCache cache, InferenceTimer timer) {
		return new DecisionService(cache, timer);
	}

	@Singleton
	RerankService rerankService(LoadedModelCache cache, InferenceTimer timer) {
		return new RerankService(cache, timer);
	}

	@Singleton
	Gpt2Service gpt2Service(LoadedModelCache cache, InferenceTimer timer) {
		return new Gpt2Service(cache, timer);
	}

	@Singleton
	SummarizationService summarizationService(LoadedModelCache cache, InferenceTimer timer) {
		return new SummarizationService(cache, timer);
	}

	@Singleton
	TranslationService translationService(LoadedModelCache cache, InferenceTimer timer) {
		return new TranslationService(cache, timer);
	}

	@Singleton
	Text2SqlService text2SqlService(LoadedModelCache cache, InferenceTimer timer, ChinookDatabase db) {
		return new Text2SqlService(cache, timer, db);
	}

	@Singleton
	ImageClassificationService imageClassificationService(LoadedModelCache cache, InferenceTimer timer) {
		return new ImageClassificationService(cache, timer);
	}

	@Singleton
	DepthEstimationService depthEstimationService(LoadedModelCache cache, InferenceTimer timer) {
		return new DepthEstimationService(cache, timer);
	}

	@Singleton
	TextDetectionService textDetectionService(LoadedModelCache cache, InferenceTimer timer,
			Accelerators accelerators) {
		return new TextDetectionService(cache, timer, accelerators);
	}

	@Singleton
	VisualSearchService visualSearchService(LoadedModelCache cache, InferenceTimer timer) {
		return new VisualSearchService(cache, timer);
	}

	@Singleton
	ObjectDetectionService objectDetectionService(LoadedModelCache cache, InferenceTimer timer,
			Accelerators accelerators) {
		return new ObjectDetectionService(cache, timer, accelerators);
	}

	@Singleton
	OcrService ocrService(LoadedModelCache cache, InferenceTimer timer, Accelerators accelerators) {
		return new OcrService(cache, timer, accelerators);
	}

	@Singleton
	PoseDetectionService poseDetectionService(LoadedModelCache cache, InferenceTimer timer) {
		return new PoseDetectionService(cache, timer);
	}

	@Singleton
	SegmentationService segmentationService(LoadedModelCache cache, InferenceTimer timer) {
		return new SegmentationService(cache, timer);
	}

	@Singleton
	SpeechToTextService speechToTextService(LoadedModelCache cache, InferenceTimer timer, GenaiGateway genai) {
		return new SpeechToTextService(cache, timer, genai);
	}

	@Singleton
	VoiceActivityService voiceActivityService(LoadedModelCache cache, InferenceTimer timer,
			BeanProvider<VoiceActivityDetector> vad) {
		// Resolve lazily so the Micronaut VAD bean is created only when /api/audio/voice-activity is called
		return new VoiceActivityService(cache, timer, () -> vad.isUnique() ? vad.get() : null);
	}

	@Singleton
	@Bean(preDestroy = "close")
	TextToSpeechService textToSpeechService(LoadedModelCache cache, InferenceTimer timer) {
		return new TextToSpeechService(cache, timer);
	}

	@Singleton
	LiveTranscriptionService liveTranscriptionService(LoadedModelCache cache, InferenceTimer timer) {
		return new LiveTranscriptionService(cache, timer);
	}

}
