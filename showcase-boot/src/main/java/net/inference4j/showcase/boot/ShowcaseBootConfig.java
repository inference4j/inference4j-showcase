package net.inference4j.showcase.boot;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.inference4j.audio.VoiceActivityDetector;
import io.github.inference4j.model.ModelSource;
import net.inference4j.showcase.core.Accelerators;
import net.inference4j.showcase.core.ChinookDatabase;
import net.inference4j.showcase.core.GenaiGateway;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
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
import net.inference4j.showcase.core.vision.DepthEstimationService;
import net.inference4j.showcase.core.vision.ImageClassificationService;
import net.inference4j.showcase.core.vision.ObjectDetectionService;
import net.inference4j.showcase.core.vision.OcrService;
import net.inference4j.showcase.core.vision.PoseDetectionService;
import net.inference4j.showcase.core.vision.SegmentationService;
import net.inference4j.showcase.core.vision.TextDetectionService;
import net.inference4j.showcase.core.vision.VisualSearchService;
import net.inference4j.showcase.genai.OnnxGenaiGateway;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ShowcaseBootConfig {

	@Bean(destroyMethod = "close")
	LoadedModelCache loadedModelCache(ObjectProvider<ModelSource> modelSource,
			@Value("${showcase.model-cache.idle-timeout:10m}") Duration idleTimeout) {
		return new LoadedModelCache(modelSource.getIfAvailable(), idleTimeout);
	}

	@Bean
	Accelerators accelerators() {
		return new Accelerators();
	}

	@Bean
	InferenceTimer inferenceTimer(@Value("${showcase.timing.enabled:true}") boolean enabled) {
		return new InferenceTimer(enabled);
	}

	@Bean
	ChinookDatabase chinookDatabase() {
		return new ChinookDatabase();
	}

	@Bean
	GenaiGateway genaiGateway(LoadedModelCache cache, InferenceTimer timer) {
		return new OnnxGenaiGateway(cache, timer);
	}

	@Bean(destroyMethod = "shutdownNow")
	ExecutorService sseExecutor() {
		return Executors.newCachedThreadPool(r -> {
			Thread t = new Thread(r, "showcase-sse");
			t.setDaemon(true);
			return t;
		});
	}

	@Bean
	SentimentService sentimentService(LoadedModelCache cache, InferenceTimer timer) {
		return new SentimentService(cache, timer);
	}

	@Bean
	GrammarService grammarService(LoadedModelCache cache, InferenceTimer timer) {
		return new GrammarService(cache, timer);
	}

	@Bean
	PromptInjectionService promptInjectionService(LoadedModelCache cache, InferenceTimer timer) {
		return new PromptInjectionService(cache, timer);
	}

	@Bean
	NerService nerService(LoadedModelCache cache, InferenceTimer timer) {
		return new NerService(cache, timer);
	}

	@Bean
	PiiService piiService(LoadedModelCache cache, InferenceTimer timer) {
		return new PiiService(cache, timer);
	}

	@Bean
	DecisionService decisionService(LoadedModelCache cache, InferenceTimer timer) {
		return new DecisionService(cache, timer);
	}

	@Bean
	net.inference4j.showcase.core.nlp.ZeroShotService zeroShotService(LoadedModelCache cache, InferenceTimer timer) {
		return new net.inference4j.showcase.core.nlp.ZeroShotService(cache, timer);
	}

	@Bean
	RerankService rerankService(LoadedModelCache cache, InferenceTimer timer) {
		return new RerankService(cache, timer);
	}

	@Bean
	Gpt2Service gpt2Service(LoadedModelCache cache, InferenceTimer timer) {
		return new Gpt2Service(cache, timer);
	}

	@Bean
	SummarizationService summarizationService(LoadedModelCache cache, InferenceTimer timer) {
		return new SummarizationService(cache, timer);
	}

	@Bean
	TranslationService translationService(LoadedModelCache cache, InferenceTimer timer) {
		return new TranslationService(cache, timer);
	}

	@Bean
	Text2SqlService text2SqlService(LoadedModelCache cache, InferenceTimer timer, ChinookDatabase db) {
		return new Text2SqlService(cache, timer, db);
	}

	@Bean
	ImageClassificationService imageClassificationService(LoadedModelCache cache, InferenceTimer timer) {
		return new ImageClassificationService(cache, timer);
	}

	@Bean
	DepthEstimationService depthEstimationService(LoadedModelCache cache, InferenceTimer timer) {
		return new DepthEstimationService(cache, timer);
	}

	@Bean
	TextDetectionService textDetectionService(LoadedModelCache cache, InferenceTimer timer,
			Accelerators accelerators) {
		return new TextDetectionService(cache, timer, accelerators);
	}

	@Bean
	VisualSearchService visualSearchService(LoadedModelCache cache, InferenceTimer timer) {
		return new VisualSearchService(cache, timer);
	}

	@Bean
	ObjectDetectionService objectDetectionService(LoadedModelCache cache, InferenceTimer timer,
			Accelerators accelerators) {
		return new ObjectDetectionService(cache, timer, accelerators);
	}

	@Bean
	OcrService ocrService(LoadedModelCache cache, InferenceTimer timer, Accelerators accelerators) {
		return new OcrService(cache, timer, accelerators);
	}

	@Bean
	PoseDetectionService poseDetectionService(LoadedModelCache cache, InferenceTimer timer) {
		return new PoseDetectionService(cache, timer);
	}

	@Bean
	SegmentationService segmentationService(LoadedModelCache cache, InferenceTimer timer) {
		return new SegmentationService(cache, timer);
	}

	@Bean
	SpeechToTextService speechToTextService(LoadedModelCache cache, InferenceTimer timer, GenaiGateway genai) {
		return new SpeechToTextService(cache, timer, genai);
	}

	@Bean
	VoiceActivityService voiceActivityService(LoadedModelCache cache, InferenceTimer timer,
			ObjectProvider<VoiceActivityDetector> vad) {
		// Pass a lazy supplier so starter's @Lazy VAD bean is resolved only when /api/audio/voice-activity is called
		return new VoiceActivityService(cache, timer, vad::getIfAvailable);
	}

	@Bean(destroyMethod = "close")
	TextToSpeechService textToSpeechService(LoadedModelCache cache, InferenceTimer timer) {
		return new TextToSpeechService(cache, timer);
	}

	@Bean
	LiveTranscriptionService liveTranscriptionService(LoadedModelCache cache, InferenceTimer timer) {
		return new LiveTranscriptionService(cache, timer);
	}

}
