package net.inference4j.showcase.micronaut;

import io.github.inference4j.audio.VoiceSegment;
import io.github.inference4j.nlp.NamedEntity;
import io.github.inference4j.nlp.TextClassification;
import io.github.inference4j.vision.Classification;
import io.micronaut.core.annotation.TypeHint;
import net.inference4j.showcase.core.Accelerators;
import net.inference4j.showcase.core.GenaiGateway;
import net.inference4j.showcase.core.ShowcaseErrors;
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
import net.inference4j.showcase.core.nlp.SummarizationService;
import net.inference4j.showcase.core.nlp.Text2SqlService;
import net.inference4j.showcase.core.nlp.TranslationService;
import net.inference4j.showcase.core.nlp.ZeroShotService;
import net.inference4j.showcase.core.vision.ObjectDetectionService;
import net.inference4j.showcase.core.vision.OcrService;
import net.inference4j.showcase.core.vision.PoseDetectionService;
import net.inference4j.showcase.core.vision.SegmentationService;

/** Registers showcase DTO records and SSE event payloads for GraalVM/Mandrel native reflection. */
@TypeHint(
	accessType = {
		TypeHint.AccessType.ALL_DECLARED_CONSTRUCTORS,
		TypeHint.AccessType.ALL_DECLARED_FIELDS,
		TypeHint.AccessType.ALL_PUBLIC_METHODS
	},
	value = {
		Accelerators.Device.class,
		ShowcaseErrors.ErrorBody.class,
		ShowcaseErrors.TokenEvent.class,
		GenaiGateway.DoneEvent.class,
		GenaiController.GenerateRequest.class,
		TextClassification.class,
		NamedEntity.class,
		VoiceSegment.class,
		Classification.class,
		GrammarService.CorrectionResult.class,
		PromptInjectionService.InjectionResponse.class,
		NerService.NerRequest.class,
		NerService.NerResponse.class,
		PiiService.PiiRequest.class,
		PiiService.PiiResponse.class,
		ZeroShotService.ZeroShotRequest.class,
		ZeroShotService.ZeroShotResponse.class,
		DecisionService.OptionSpec.class,
		DecisionService.QuestionSpec.class,
		DecisionService.DecisionPayload.class,
		DecisionService.ScoreEntry.class,
		DecisionService.AnswerView.class,
		DecisionService.DecisionResponse.class,
		RerankService.RerankRequest.class,
		RerankService.RankedDocument.class,
		RerankService.ModelRanking.class,
		RerankService.RerankResponse.class,
		Gpt2Service.GenerateRequest.class,
		Gpt2Service.DoneEvent.class,
		SummarizationService.SummarizeRequest.class,
		SummarizationService.DoneEvent.class,
		TranslationService.TranslateRequest.class,
		TranslationService.DoneEvent.class,
		Text2SqlService.GenerateRequest.class,
		Text2SqlService.ExecuteRequest.class,
		Text2SqlService.DoneEvent.class,
		SpeechToTextService.SpeechToTextResponse.class,
		VoiceActivityService.VadResult.class,
		TextToSpeechService.SpeechRequest.class,
		TextToSpeechService.VoiceView.class,
		TextToSpeechService.VoicesResponse.class,
		TextToSpeechService.ChunkEvent.class,
		TextToSpeechService.DoneEvent.class,
		ObjectDetectionService.ModelInfo.class,
		ObjectDetectionService.DetectionResult.class,
		ObjectDetectionService.DetectionEntry.class,
		OcrService.Line.class,
		OcrService.OcrResponse.class,
		PoseDetectionService.ModelInfo.class,
		PoseDetectionService.PoseResult.class,
		PoseDetectionService.PersonEntry.class,
		PoseDetectionService.AngleEntry.class,
		SegmentationService.EncodeResult.class,
		SegmentationService.Click.class,
		SegmentationService.Box.class,
		SegmentationService.SegmentRequest.class,
		SegmentationService.Candidate.class,
		SegmentationService.SegmentResult.class,
		SegmentationService.SegmentedObject.class,
		SegmentationService.DetectResult.class
	}
)
public class ShowcaseReflectionConfig {
}
