package net.inference4j.showcase.boot;

import java.io.IOException;
import java.util.List;

import io.github.inference4j.vision.Classification;
import net.inference4j.showcase.core.BinaryPayload;
import net.inference4j.showcase.core.vision.DepthEstimationService;
import net.inference4j.showcase.core.vision.ImageClassificationService;
import net.inference4j.showcase.core.vision.ObjectDetectionService;
import net.inference4j.showcase.core.vision.OcrService;
import net.inference4j.showcase.core.vision.PoseDetectionService;
import net.inference4j.showcase.core.vision.SegmentationService;
import net.inference4j.showcase.core.vision.TextDetectionService;
import net.inference4j.showcase.core.vision.VisualSearchService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/vision")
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

	@PostMapping("/image-classification")
	public List<Classification> classify(@RequestParam("image") MultipartFile file,
			@RequestParam(value = "model", defaultValue = "resnet") String model) throws IOException {
		return imageClassification.classify(file.getInputStream(), model);
	}

	@PostMapping(value = "/depth-estimation", produces = MediaType.IMAGE_PNG_VALUE)
	public ResponseEntity<byte[]> depth(@RequestParam("image") MultipartFile file,
			@RequestParam(value = "colormap", defaultValue = "TURBO") String colormap) throws IOException {
		return binary(depthEstimation.estimate(file.getInputStream(), colormap));
	}

	@PostMapping(value = "/text-detection", produces = MediaType.IMAGE_PNG_VALUE)
	public ResponseEntity<byte[]> textDetection(@RequestParam("image") MultipartFile file,
			@RequestParam(value = "device", defaultValue = "cpu") String device) throws IOException {
		return binary(textDetection.detect(file.getInputStream(), device));
	}

	@PostMapping("/visual-search")
	public List<Classification> visualSearch(@RequestParam("image") MultipartFile file,
			@RequestParam("labels") String labels) throws IOException {
		return visualSearch.classify(file.getInputStream(), labels);
	}

	@GetMapping("/object-detection/models")
	public List<ObjectDetectionService.ModelInfo> objectDetectionModels() {
		return objectDetection.models();
	}

	@PostMapping("/object-detection")
	public ObjectDetectionService.DetectionResult objectDetection(@RequestParam("image") MultipartFile file,
			@RequestParam(value = "model", defaultValue = "dfine-small") String model,
			@RequestParam(value = "device", defaultValue = "cpu") String device) throws IOException {
		return objectDetection.detect(file.getInputStream(), model, device);
	}

	@PostMapping("/ocr")
	public OcrService.OcrResponse ocr(@RequestParam("image") MultipartFile file,
			@RequestParam(value = "models", defaultValue = "small") String models,
			@RequestParam(value = "detector", defaultValue = "paddle") String detector,
			@RequestParam(value = "recognizer", defaultValue = "paddle") String recognizer,
			@RequestParam(value = "device", defaultValue = "cpu") String device) throws IOException {
		return ocr.read(file.getInputStream(), models, detector, recognizer, device);
	}

	@GetMapping("/pose-detection/models")
	public List<PoseDetectionService.ModelInfo> poseModels() {
		return poseDetection.models();
	}

	@PostMapping("/pose-detection")
	public PoseDetectionService.PoseResult pose(@RequestParam("image") MultipartFile file,
			@RequestParam(value = "model", defaultValue = "rtmo-s") String model,
			@RequestParam(value = "threshold", defaultValue = "0.5") float threshold) throws IOException {
		return poseDetection.detect(file.getInputStream(), model, threshold);
	}

	@PostMapping("/segmentation/encode")
	public SegmentationService.EncodeResult encode(@RequestParam("image") MultipartFile file) throws IOException {
		return segmentation.encode(file.getInputStream());
	}

	@PostMapping("/segmentation/segment")
	public SegmentationService.SegmentResult segment(@RequestBody SegmentationService.SegmentRequest request) {
		return segmentation.segment(request);
	}

	@PostMapping("/segmentation/detect")
	public SegmentationService.DetectResult detectAndSegment(@RequestParam("image") MultipartFile file)
			throws IOException {
		return segmentation.detect(file.getInputStream());
	}

	static ResponseEntity<byte[]> binary(BinaryPayload payload) {
		var builder = ResponseEntity.ok().contentType(MediaType.parseMediaType(payload.contentType()));
		payload.headers().forEach(builder::header);
		return builder.body(payload.bytes());
	}

}
