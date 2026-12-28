package net.inference4j.showcase.quarkus;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.List;

import io.github.inference4j.vision.Classification;
import io.smallrye.common.annotation.Blocking;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import net.inference4j.showcase.core.BinaryPayload;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;
import net.inference4j.showcase.core.vision.DepthEstimationService;
import net.inference4j.showcase.core.vision.ImageClassificationService;
import net.inference4j.showcase.core.vision.ObjectDetectionService;
import net.inference4j.showcase.core.vision.OcrService;
import net.inference4j.showcase.core.vision.PoseDetectionService;
import net.inference4j.showcase.core.vision.SegmentationService;
import net.inference4j.showcase.core.vision.TextDetectionService;
import net.inference4j.showcase.core.vision.VisualSearchService;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;

@Path("/api/vision")
@Blocking
public class VisionResource {

	@Inject ImageClassificationService imageClassification;
	@Inject DepthEstimationService depthEstimation;
	@Inject TextDetectionService textDetection;
	@Inject VisualSearchService visualSearch;
	@Inject ObjectDetectionService objectDetection;
	@Inject OcrService ocr;
	@Inject PoseDetectionService poseDetection;
	@Inject SegmentationService segmentation;

	@POST
	@Path("/image-classification")
	@Consumes(MediaType.MULTIPART_FORM_DATA)
	@Produces(MediaType.APPLICATION_JSON)
	public List<Classification> classify(@RestForm("image") FileUpload file,
			@RestForm("model") @DefaultValue("resnet") String model) throws IOException {
		try (InputStream in = Files.newInputStream(requireFile(file).uploadedFile())) {
			return imageClassification.classify(in, model);
		}
	}

	@POST
	@Path("/depth-estimation")
	@Consumes(MediaType.MULTIPART_FORM_DATA)
	@Produces("image/png")
	public Response depth(@RestForm("image") FileUpload file,
			@RestForm("colormap") @DefaultValue("TURBO") String colormap) throws IOException {
		try (InputStream in = Files.newInputStream(requireFile(file).uploadedFile())) {
			return binary(depthEstimation.estimate(in, colormap));
		}
	}

	@POST
	@Path("/text-detection")
	@Consumes(MediaType.MULTIPART_FORM_DATA)
	@Produces("image/png")
	public Response textDetection(@RestForm("image") FileUpload file,
			@RestForm("device") @DefaultValue("cpu") String device) throws IOException {
		try (InputStream in = Files.newInputStream(requireFile(file).uploadedFile())) {
			return binary(textDetection.detect(in, device));
		}
	}

	@POST
	@Path("/visual-search")
	@Consumes(MediaType.MULTIPART_FORM_DATA)
	@Produces(MediaType.APPLICATION_JSON)
	public List<Classification> visualSearch(@RestForm("image") FileUpload file,
			@RestForm("labels") String labels) throws IOException {
		try (InputStream in = Files.newInputStream(requireFile(file).uploadedFile())) {
			return visualSearch.classify(in, labels);
		}
	}

	@GET
	@Path("/object-detection/models")
	@Produces(MediaType.APPLICATION_JSON)
	public List<ObjectDetectionService.ModelInfo> objectDetectionModels() {
		return objectDetection.models();
	}

	@POST
	@Path("/object-detection")
	@Consumes(MediaType.MULTIPART_FORM_DATA)
	@Produces(MediaType.APPLICATION_JSON)
	public ObjectDetectionService.DetectionResult objectDetection(@RestForm("image") FileUpload file,
			@RestForm("model") @DefaultValue("dfine-small") String model,
			@RestForm("device") @DefaultValue("cpu") String device) throws IOException {
		try (InputStream in = Files.newInputStream(requireFile(file).uploadedFile())) {
			return objectDetection.detect(in, model, device);
		}
	}

	@POST
	@Path("/ocr")
	@Consumes(MediaType.MULTIPART_FORM_DATA)
	@Produces(MediaType.APPLICATION_JSON)
	public OcrService.OcrResponse ocr(@RestForm("image") FileUpload file,
			@RestForm("models") @DefaultValue("small") String models,
			@RestForm("detector") @DefaultValue("paddle") String detector,
			@RestForm("recognizer") @DefaultValue("paddle") String recognizer,
			@RestForm("device") @DefaultValue("cpu") String device) throws IOException {
		try (InputStream in = Files.newInputStream(requireFile(file).uploadedFile())) {
			return ocr.read(in, models, detector, recognizer, device);
		}
	}

	@GET
	@Path("/pose-detection/models")
	@Produces(MediaType.APPLICATION_JSON)
	public List<PoseDetectionService.ModelInfo> poseModels() {
		return poseDetection.models();
	}

	@POST
	@Path("/pose-detection")
	@Consumes(MediaType.MULTIPART_FORM_DATA)
	@Produces(MediaType.APPLICATION_JSON)
	public PoseDetectionService.PoseResult pose(@RestForm("image") FileUpload file,
			@RestForm("model") @DefaultValue("rtmo-s") String model,
			@RestForm("threshold") @DefaultValue("0.5") float threshold) throws IOException {
		try (InputStream in = Files.newInputStream(requireFile(file).uploadedFile())) {
			return poseDetection.detect(in, model, threshold);
		}
	}

	@POST
	@Path("/segmentation/encode")
	@Consumes(MediaType.MULTIPART_FORM_DATA)
	@Produces(MediaType.APPLICATION_JSON)
	public SegmentationService.EncodeResult encode(@RestForm("image") FileUpload file) throws IOException {
		try (InputStream in = Files.newInputStream(requireFile(file).uploadedFile())) {
			return segmentation.encode(in);
		}
	}

	@POST
	@Path("/segmentation/segment")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.APPLICATION_JSON)
	public SegmentationService.SegmentResult segment(SegmentationService.SegmentRequest request) {
		return segmentation.segment(request);
	}

	@POST
	@Path("/segmentation/detect")
	@Consumes(MediaType.MULTIPART_FORM_DATA)
	@Produces(MediaType.APPLICATION_JSON)
	public SegmentationService.DetectResult detectAndSegment(@RestForm("image") FileUpload file) throws IOException {
		try (InputStream in = Files.newInputStream(requireFile(file).uploadedFile())) {
			return segmentation.detect(in);
		}
	}

	static FileUpload requireFile(FileUpload file) {
		if (file == null || file.size() <= 0) {
			throw new BadRequestException("File is required");
		}
		return file;
	}

	static Response binary(BinaryPayload payload) {
		Response.ResponseBuilder builder = Response.ok(payload.bytes()).type(payload.contentType());
		payload.headers().forEach(builder::header);
		return builder.build();
	}

}
