package net.inference4j.showcase.core.vision;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import javax.imageio.ImageIO;

import io.github.inference4j.model.ModelSource;
import io.github.inference4j.vision.CocoJoint;
import io.github.inference4j.vision.ImageAnnotator;
import io.github.inference4j.vision.Pose;
import io.github.inference4j.vision.PoseDetector;
import io.github.inference4j.vision.RtmoPoseDetector;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;

public class PoseDetectionService {

	private static final float MIN_KEYPOINT_CONFIDENCE = 0.3f;

	private static final Color[] PALETTE = {
		new Color(79, 70, 229),
		new Color(16, 185, 129),
		new Color(239, 68, 68),
		new Color(245, 158, 11),
		new Color(6, 182, 212),
		new Color(168, 85, 247),
		new Color(236, 72, 153),
		new Color(34, 197, 94),
	};

	private record AngleSpec(String name, CocoJoint a, CocoJoint b, CocoJoint c) {
	}

	private static final List<AngleSpec> ANGLES = List.of(
			new AngleSpec("Left elbow", CocoJoint.LEFT_SHOULDER, CocoJoint.LEFT_ELBOW, CocoJoint.LEFT_WRIST),
			new AngleSpec("Right elbow", CocoJoint.RIGHT_SHOULDER, CocoJoint.RIGHT_ELBOW, CocoJoint.RIGHT_WRIST),
			new AngleSpec("Left shoulder", CocoJoint.LEFT_ELBOW, CocoJoint.LEFT_SHOULDER, CocoJoint.LEFT_HIP),
			new AngleSpec("Right shoulder", CocoJoint.RIGHT_ELBOW, CocoJoint.RIGHT_SHOULDER, CocoJoint.RIGHT_HIP),
			new AngleSpec("Left hip", CocoJoint.LEFT_SHOULDER, CocoJoint.LEFT_HIP, CocoJoint.LEFT_KNEE),
			new AngleSpec("Right hip", CocoJoint.RIGHT_SHOULDER, CocoJoint.RIGHT_HIP, CocoJoint.RIGHT_KNEE),
			new AngleSpec("Left knee", CocoJoint.LEFT_HIP, CocoJoint.LEFT_KNEE, CocoJoint.LEFT_ANKLE),
			new AngleSpec("Right knee", CocoJoint.RIGHT_HIP, CocoJoint.RIGHT_KNEE, CocoJoint.RIGHT_ANKLE));

	private record ModelOption(String id, String label, String size, Function<ModelSource, PoseDetector> factory) {
	}

	private static final Map<String, ModelOption> MODELS = new LinkedHashMap<>();

	static {
		register(new ModelOption("rtmo-s", "RTMO-s", "38 MB", src -> RtmoPoseDetector.s().modelSource(src).build()));
		register(new ModelOption("rtmo-m", "RTMO-m", "85 MB", src -> RtmoPoseDetector.m().modelSource(src).build()));
		register(new ModelOption("rtmo-l", "RTMO-l", "168 MB", src -> RtmoPoseDetector.l().modelSource(src).build()));
	}

	private static void register(ModelOption option) {
		MODELS.put(option.id(), option);
	}

	public record ModelInfo(String id, String label, String size) {
	}

	public record PoseResult(String image, List<PersonEntry> people, long millis, String model) {
	}

	public record PersonEntry(int number, float confidence, String color, int visibleKeypoints,
			List<AngleEntry> angles) {
	}

	public record AngleEntry(String name, Integer degrees) {
	}

	private final LoadedModelCache cache;
	private final InferenceTimer timer;

	public PoseDetectionService(LoadedModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	public List<ModelInfo> models() {
		return MODELS.values().stream().map(m -> new ModelInfo(m.id(), m.label(), m.size())).toList();
	}

	public PoseResult detect(InputStream imageStream, String model, float threshold) throws IOException {
		BufferedImage image = ImageIO.read(imageStream);
		if (image == null) {
			throw new BadRequestException("Unsupported image format");
		}
		if (threshold < 0f || threshold > 1f) {
			throw new BadRequestException("threshold must be between 0 and 1");
		}
		String modelKey = model == null || model.isBlank() ? "rtmo-s" : model;
		ModelOption option = MODELS.getOrDefault(modelKey, MODELS.get("rtmo-s"));
		PoseDetector detector = cache.get("pose-" + option.id(), () -> option.factory().apply(cache.modelSource()));

		var timed = timer.measure("pose-detection", "pose-" + option.id(), () -> detector.detect(image, threshold));
		List<Pose> poses = timed.value();

		float strokeWidth = Math.max(2f, Math.min(image.getWidth(), image.getHeight()) / 200f);
		BufferedImage annotated = image;
		List<PersonEntry> people = new ArrayList<>();
		for (int i = 0; i < poses.size(); i++) {
			Pose pose = poses.get(i);
			Color color = PALETTE[i % PALETTE.length];
			annotated = ImageAnnotator.annotatePoses(annotated, List.of(pose), CocoJoint.edges(),
					MIN_KEYPOINT_CONFIDENCE, color, strokeWidth);
			people.add(new PersonEntry(i + 1, pose.person().confidence(), hex(color), visibleKeypoints(pose),
					angles(pose)));
		}

		var out = new ByteArrayOutputStream();
		ImageIO.write(annotated, "png", out);
		return new PoseResult(Base64.getEncoder().encodeToString(out.toByteArray()), people, timed.millis(),
				option.label());
	}

	private static int visibleKeypoints(Pose pose) {
		return (int) pose.keypoints().stream().filter(k -> k.confidence() >= MIN_KEYPOINT_CONFIDENCE).count();
	}

	private static List<AngleEntry> angles(Pose pose) {
		List<AngleEntry> angles = new ArrayList<>();
		for (AngleSpec spec : ANGLES) {
			boolean visible = confident(pose, spec.a()) && confident(pose, spec.b()) && confident(pose, spec.c());
			float degrees = visible ? pose.angle(spec.a(), spec.b(), spec.c()) : Float.NaN;
			angles.add(new AngleEntry(spec.name(), Float.isNaN(degrees) ? null : Math.round(degrees)));
		}
		return angles;
	}

	private static boolean confident(Pose pose, CocoJoint joint) {
		return pose.has(joint) && pose.keypoint(joint).confidence() >= MIN_KEYPOINT_CONFIDENCE;
	}

	private static String hex(Color c) {
		return String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue());
	}

}
