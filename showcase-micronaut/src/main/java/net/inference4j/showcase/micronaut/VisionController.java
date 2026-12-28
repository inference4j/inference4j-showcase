package net.inference4j.showcase.micronaut;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import io.github.inference4j.vision.Classification;
import io.micronaut.core.annotation.Nullable;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.MediaType;
import io.micronaut.http.MutableHttpResponse;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Consumes;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Part;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.annotation.Produces;
import io.micronaut.http.multipart.CompletedFileUpload;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import net.inference4j.showcase.core.BinaryPayload;
import net.inference4j.showcase.core.vision.DepthEstimationService;
import net.inference4j.showcase.core.vision.ImageClassificationService;
import net.inference4j.showcase.core.vision.ObjectDetectionService;
import net.inference4j.showcase.core.vision.OcrService;
import net.inference4j.showcase.core.vision.PoseDetectionService;
import net.inference4j.showcase.core.vision.SegmentationService;
import net.inference4j.showcase.core.vision.TextDetectionService;
import net.inference4j.showcase.core.vision.VisualSearchService;

@Controller("/api/vision")
@ExecuteOn(TaskExecutors.BLOCKING)
@ServerTiming
public class VisionController {

	private final ImageClassificationService imageClassification;
	private final DepthEstimationService depthEstimation;
	private final TextDetectionService textDetection;
	private final VisualSearchService visualSearch;
	private final ObjectDetectionService objectDetection;
	private final OcrService ocr;
	private final PoseDetectionService poseDetection;
	private final SegmentationService segmentation;

	public VisionController(ImageClassificationService imageClassification, DepthEstimationService depthEstimation,
			TextDetectionService textDetection, VisualSearchService visualSearch,
			ObjectDetectionService objectDetection, OcrService ocr, PoseDetectionService poseDetection,
			SegmentationService segmentation) {
		this.imageClassification = imageClassification;
		this.depthEstimation = depthEstimation;
		this.textDetection = textDetection;
		this.visualSearch = visualSearch;
		this.objectDetection = objectDetection;
		this.ocr = ocr;
		this.poseDetection = poseDetection;
		this.segmentation = segmentation;
	}

	@Post(value = "/image-classification", consumes = MediaType.MULTIPART_FORM_DATA)
	public List<Classification> classify(@Part("image") CompletedFileUpload file,
			@Nullable @Part("model") String model) throws IOException {
		try (InputStream in = file.getInputStream()) {
			return imageClassification.classify(in, model != null ? model : "resnet");
		}
	}

	@Post(value = "/depth-estimation", consumes = MediaType.MULTIPART_FORM_DATA)
	@Produces("image/png")
	public HttpResponse<byte[]> depth(@Part("image") CompletedFileUpload file,
			@Nullable @Part("colormap") String colormap) throws IOException {
		try (InputStream in = file.getInputStream()) {
			return binary(depthEstimation.estimate(in, colormap != null ? colormap : "TURBO"));
		}
	}

	@Post(value = "/text-detection", consumes = MediaType.MULTIPART_FORM_DATA)
	@Produces("image/png")
	public HttpResponse<byte[]> textDetection(@Part("image") CompletedFileUpload file,
			@Nullable @Part("device") String device) throws IOException {
		try (InputStream in = file.getInputStream()) {
			return binary(textDetection.detect(in, device != null ? device : "cpu"));
		}
	}

	@Post(value = "/visual-search", consumes = MediaType.MULTIPART_FORM_DATA)
	public List<Classification> visualSearch(@Part("image") CompletedFileUpload file,
			@Part("labels") String labels) throws IOException {
		try (InputStream in = file.getInputStream()) {
			return visualSearch.classify(in, labels);
		}
	}

	@Get("/object-detection/models")
	public List<ObjectDetectionService.ModelInfo> objectDetectionModels() {
		return objectDetection.models();
	}

	@Post(value = "/object-detection", consumes = MediaType.MULTIPART_FORM_DATA)
	public ObjectDetectionService.DetectionResult objectDetection(@Part("image") CompletedFileUpload file,
			@Nullable @Part("model") String model,
			@Nullable @Part("device") String device) throws IOException {
		try (InputStream in = file.getInputStream()) {
			return objectDetection.detect(in, model != null ? model : "dfine-small", device != null ? device : "cpu");
		}
	}

	@Post(value = "/ocr", consumes = MediaType.MULTIPART_FORM_DATA)
	public OcrService.OcrResponse ocr(@Part("image") CompletedFileUpload file,
			@Nullable @Part("models") String models,
			@Nullable @Part("detector") String detector,
			@Nullable @Part("recognizer") String recognizer,
			@Nullable @Part("device") String device) throws IOException {
		try (InputStream in = file.getInputStream()) {
			return ocr.read(in,
					models != null ? models : "small",
					detector != null ? detector : "paddle",
					recognizer != null ? recognizer : "paddle",
					device != null ? device : "cpu");
		}
	}

	@Get("/pose-detection/models")
	public List<PoseDetectionService.ModelInfo> poseModels() {
		return poseDetection.models();
	}

	@Post(value = "/pose-detection", consumes = MediaType.MULTIPART_FORM_DATA)
	public PoseDetectionService.PoseResult pose(@Part("image") CompletedFileUpload file,
			@Nullable @Part("model") String model,
			@Nullable @Part("threshold") Float threshold) throws IOException {
		try (InputStream in = file.getInputStream()) {
			return poseDetection.detect(in, model != null ? model : "rtmo-s", threshold != null ? threshold : 0.5f);
		}
	}

	@Post(value = "/segmentation/encode", consumes = MediaType.MULTIPART_FORM_DATA)
	public SegmentationService.EncodeResult encode(@Part("image") CompletedFileUpload file) throws IOException {
		try (InputStream in = file.getInputStream()) {
			return segmentation.encode(in);
		}
	}

	@Post("/segmentation/segment")
	public SegmentationService.SegmentResult segment(@Body SegmentationService.SegmentRequest request) {
		return segmentation.segment(request);
	}

	@Post(value = "/segmentation/detect", consumes = MediaType.MULTIPART_FORM_DATA)
	public SegmentationService.DetectResult detectAndSegment(@Part("image") CompletedFileUpload file)
			throws IOException {
		try (InputStream in = file.getInputStream()) {
			return segmentation.detect(in);
		}
	}

	static HttpResponse<byte[]> binary(BinaryPayload payload) {
		MutableHttpResponse<byte[]> response = HttpResponse.ok(payload.bytes())
			.contentType(MediaType.of(payload.contentType()));
		payload.headers().forEach(response::header);
		return response;
	}

}
