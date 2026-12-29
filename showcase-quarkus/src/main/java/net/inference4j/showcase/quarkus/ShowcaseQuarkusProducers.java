package net.inference4j.showcase.quarkus;

import java.time.Duration;

import io.github.inference4j.audio.VoiceActivityDetector;
import io.github.inference4j.model.ModelSource;
import io.quarkus.arc.DefaultBean;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.Produces;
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
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class ShowcaseQuarkusProducers {

	private LoadedModelCache modelCache;
	private TextToSpeechService textToSpeech;

	@Produces
	@ApplicationScoped
	@DefaultBean
	LoadedModelCache loadedModelCache(Instance<ModelSource> modelSource,
			@ConfigProperty(name = "showcase.model-cache.idle-timeout", defaultValue = "10m") Duration idleTimeout) {
		ModelSource source = modelSource.isResolvable() ? modelSource.get() : null;
		this.modelCache = new LoadedModelCache(source, idleTimeout);
		return this.modelCache;
	}

	@Produces
	@ApplicationScoped
	Accelerators accelerators() {
		return new Accelerators();
	}

	@Produces
	@ApplicationScoped
	InferenceTimer inferenceTimer(@ConfigProperty(name = "showcase.timing.enabled", defaultValue = "true") boolean enabled) {
		return new InferenceTimer(enabled);
	}

	@Produces
	@ApplicationScoped
	ChinookDatabase chinookDatabase() {
		return new ChinookDatabase();
	}

	@Produces
	@ApplicationScoped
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

	@Produces
	@ApplicationScoped
	SentimentService sentimentService(LoadedModelCache cache, InferenceTimer timer) {
		return new SentimentService(cache, timer);
	}

	@Produces
	@ApplicationScoped
	GrammarService grammarService(LoadedModelCache cache, InferenceTimer timer) {
		return new GrammarService(cache, timer);
	}

	@Produces
	@ApplicationScoped
	PromptInjectionService promptInjectionService(LoadedModelCache cache, InferenceTimer timer) {
		return new PromptInjectionService(cache, timer);
	}

	@Produces
	@ApplicationScoped
	NerService nerService(LoadedModelCache cache, InferenceTimer timer) {
		return new NerService(cache, timer);
	}

	@Produces
	@ApplicationScoped
	PiiService piiService(LoadedModelCache cache, InferenceTimer timer) {
		return new PiiService(cache, timer);
	}

	@Produces
	@ApplicationScoped
	ZeroShotService zeroShotService(LoadedModelCache cache, InferenceTimer timer) {
		return new ZeroShotService(cache, timer);
	}

	@Produces
	@ApplicationScoped
	DecisionService decisionService(LoadedModelCache cache, InferenceTimer timer) {
		return new DecisionService(cache, timer);
	}

	@Produces
	@ApplicationScoped
	RerankService rerankService(LoadedModelCache cache, InferenceTimer timer) {
		return new RerankService(cache, timer);
	}

	@Produces
	@ApplicationScoped
	Gpt2Service gpt2Service(LoadedModelCache cache, InferenceTimer timer) {
		return new Gpt2Service(cache, timer);
	}

	@Produces
	@ApplicationScoped
	SummarizationService summarizationService(LoadedModelCache cache, InferenceTimer timer) {
		return new SummarizationService(cache, timer);
	}

	@Produces
	@ApplicationScoped
	TranslationService translationService(LoadedModelCache cache, InferenceTimer timer) {
		return new TranslationService(cache, timer);
	}

	@Produces
	@ApplicationScoped
	Text2SqlService text2SqlService(LoadedModelCache cache, InferenceTimer timer, ChinookDatabase db) {
		return new Text2SqlService(cache, timer, db);
	}

	@Produces
	@ApplicationScoped
	ImageClassificationService imageClassificationService(LoadedModelCache cache, InferenceTimer timer) {
		return new ImageClassificationService(cache, timer);
	}

	@Produces
	@ApplicationScoped
	DepthEstimationService depthEstimationService(LoadedModelCache cache, InferenceTimer timer) {
		return new DepthEstimationService(cache, timer);
	}

	@Produces
	@ApplicationScoped
	TextDetectionService textDetectionService(LoadedModelCache cache, InferenceTimer timer,
			Accelerators accelerators) {
		return new TextDetectionService(cache, timer, accelerators);
	}

	@Produces
	@ApplicationScoped
	VisualSearchService visualSearchService(LoadedModelCache cache, InferenceTimer timer) {
		return new VisualSearchService(cache, timer);
	}

	@Produces
	@ApplicationScoped
	ObjectDetectionService objectDetectionService(LoadedModelCache cache, InferenceTimer timer,
			Accelerators accelerators) {
		return new ObjectDetectionService(cache, timer, accelerators);
	}

	@Produces
	@ApplicationScoped
	OcrService ocrService(LoadedModelCache cache, InferenceTimer timer, Accelerators accelerators) {
		return new OcrService(cache, timer, accelerators);
	}

	@Produces
	@ApplicationScoped
	PoseDetectionService poseDetectionService(LoadedModelCache cache, InferenceTimer timer) {
		return new PoseDetectionService(cache, timer);
	}

	@Produces
	@ApplicationScoped
	SegmentationService segmentationService(LoadedModelCache cache, InferenceTimer timer) {
		return new SegmentationService(cache, timer);
	}

	@Produces
	@ApplicationScoped
	SpeechToTextService speechToTextService(LoadedModelCache cache, InferenceTimer timer, GenaiGateway genai) {
		return new SpeechToTextService(cache, timer, genai);
	}

	@Produces
	@ApplicationScoped
	VoiceActivityService voiceActivityService(LoadedModelCache cache, InferenceTimer timer,
			Instance<VoiceActivityDetector> vad) {
		return new VoiceActivityService(cache, timer, () -> vad.isResolvable() ? vad.get() : null);
	}

	@Produces
	@ApplicationScoped
	TextToSpeechService textToSpeechService(LoadedModelCache cache, InferenceTimer timer) {
		this.textToSpeech = new TextToSpeechService(cache, timer);
		return this.textToSpeech;
	}

	@Produces
	@ApplicationScoped
	LiveTranscriptionService liveTranscriptionService(LoadedModelCache cache, InferenceTimer timer) {
		return new LiveTranscriptionService(cache, timer);
	}

	@PreDestroy
	void close() {
		if (textToSpeech != null) {
			textToSpeech.close();
		}
		if (modelCache != null) {
			modelCache.close();
		}
	}

}
