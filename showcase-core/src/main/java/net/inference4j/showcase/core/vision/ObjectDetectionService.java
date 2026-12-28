package net.inference4j.showcase.core.vision;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

import javax.imageio.ImageIO;

import io.github.inference4j.model.ModelSource;
import io.github.inference4j.session.SessionConfigurer;
import io.github.inference4j.vision.Detection;
import io.github.inference4j.vision.DetrDetector;
import io.github.inference4j.vision.ObjectDetector;
import io.github.inference4j.vision.PicoDetDetector;
import io.github.inference4j.vision.Yolo26Detector;
import io.github.inference4j.vision.YoloV8Detector;
import io.github.inference4j.vision.YoloXDetector;
import net.inference4j.showcase.core.Accelerators;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;

public class ObjectDetectionService {

	private static final Color[] PALETTE = {
		new Color(79, 70, 229),
		new Color(16, 185, 129),
		new Color(239, 68, 68),
		new Color(245, 158, 11),
		new Color(6, 182, 212),
		new Color(168, 85, 247),
		new Color(236, 72, 153),
		new Color(34, 197, 94),
		new Color(59, 130, 246),
		new Color(251, 146, 60),
	};

	private record ModelOption(String id, String label, String license, String size, Accelerators.CoreMl coreMl,
			BiFunction<ModelSource, SessionConfigurer, ObjectDetector> factory) {
	}

	private static final Map<String, ModelOption> MODELS = new LinkedHashMap<>();

	static {
		register(new ModelOption("dfine-small", "D-FINE small", "Apache-2.0", "41 MB", Accelerators.CoreMl.ML_PROGRAM,
				(src, opts) -> DetrDetector.dfineSmall().modelSource(src).sessionOptions(opts).build()));
		register(new ModelOption("dfine-nano", "D-FINE nano", "Apache-2.0", "15 MB", Accelerators.CoreMl.UNSUPPORTED,
				(src, opts) -> DetrDetector.dfineNano().modelSource(src).sessionOptions(opts).build()));
		register(new ModelOption("dfine-medium", "D-FINE medium", "Apache-2.0", "79 MB", Accelerators.CoreMl.ML_PROGRAM,
				(src, opts) -> DetrDetector.dfineMedium().modelSource(src).sessionOptions(opts).build()));
		register(new ModelOption("dfine-large", "D-FINE large", "Apache-2.0", "125 MB", Accelerators.CoreMl.ML_PROGRAM,
				(src, opts) -> DetrDetector.dfineLarge().modelSource(src).sessionOptions(opts).build()));
		register(new ModelOption("rtdetr-v2", "RT-DETRv2 R18", "Apache-2.0", "81 MB", Accelerators.CoreMl.ML_PROGRAM,
				(src, opts) -> DetrDetector.rtDetrV2().modelSource(src).sessionOptions(opts).build()));
		register(new ModelOption("yolox-nano", "YOLOX-Nano", "Apache-2.0", "3.5 MB", Accelerators.CoreMl.ML_PROGRAM,
				(src, opts) -> YoloXDetector.nano().modelSource(src).sessionOptions(opts).build()));
		register(new ModelOption("yolox-tiny", "YOLOX-Tiny", "Apache-2.0", "19 MB", Accelerators.CoreMl.ML_PROGRAM,
				(src, opts) -> YoloXDetector.tiny().modelSource(src).sessionOptions(opts).build()));
		register(new ModelOption("yolox-s", "YOLOX-S", "Apache-2.0", "34 MB", Accelerators.CoreMl.ML_PROGRAM,
				(src, opts) -> YoloXDetector.s().modelSource(src).sessionOptions(opts).build()));
		register(new ModelOption("picodet-s", "PP-PicoDet S", "Apache-2.0", "4.6 MB", Accelerators.CoreMl.ML_PROGRAM,
				(src, opts) -> PicoDetDetector.s().modelSource(src).sessionOptions(opts).build()));
		register(new ModelOption("picodet-m", "PP-PicoDet M", "Apache-2.0", "13 MB", Accelerators.CoreMl.ML_PROGRAM,
				(src, opts) -> PicoDetDetector.m().modelSource(src).sessionOptions(opts).build()));
		register(new ModelOption("yolo26n", "YOLO26n", "AGPL-3.0", "10 MB", Accelerators.CoreMl.ML_PROGRAM,
				(src, opts) -> Yolo26Detector.builder().modelSource(src).sessionOptions(opts).build()));
		register(new ModelOption("yolov8n", "YOLOv8n", "AGPL-3.0", "13 MB", Accelerators.CoreMl.ML_PROGRAM,
				(src, opts) -> YoloV8Detector.builder().modelSource(src).sessionOptions(opts).build()));
	}

	private static void register(ModelOption option) {
		MODELS.put(option.id(), option);
	}

	public record ModelInfo(String id, String label, String license, String size, boolean coreMlSupported) {
	}

	public record DetectionResult(String image, List<DetectionEntry> detections, long millis, String device,
			String model, String license) {
	}

	public record DetectionEntry(String label, float confidence, String color) {
	}

	private final LoadedModelCache cache;
	private final InferenceTimer timer;
	private final Accelerators accelerators;

	public ObjectDetectionService(LoadedModelCache cache, InferenceTimer timer, Accelerators accelerators) {
		this.cache = cache;
		this.timer = timer;
		this.accelerators = accelerators;
	}

	public List<ModelInfo> models() {
		return MODELS.values().stream()
			.map(m -> new ModelInfo(m.id(), m.label(), m.license(), m.size(), m.coreMl() != Accelerators.CoreMl.UNSUPPORTED))
			.toList();
	}

	public DetectionResult detect(InputStream imageStream, String model, String device) throws IOException {
		BufferedImage image = ImageIO.read(imageStream);
		if (image == null) {
			throw new BadRequestException("Unsupported image format");
		}
		String modelKey = model == null || model.isBlank() ? "dfine-small" : model;
		ModelOption option = MODELS.getOrDefault(modelKey, MODELS.get("dfine-small"));
		String resolved = accelerators.resolve(device == null || device.isBlank() ? "cpu" : device, option.coreMl());
		String key = "detector-" + option.id() + "-" + resolved;
		ObjectDetector detector = cache.get(key,
				() -> option.factory().apply(cache.modelSource(), accelerators.sessionOptions(resolved, option.coreMl())));
		var timed = timer.measure("object-detection", key, () -> detector.detect(image));
		var detections = timed.value();

		var annotated = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_3BYTE_BGR);
		Graphics2D g = annotated.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.drawImage(image, 0, 0, null);

		float strokeWidth = Math.max(2, Math.min(image.getWidth(), image.getHeight()) / 300f);
		g.setStroke(new BasicStroke(strokeWidth));
		int fontSize = Math.max(12, Math.min(image.getWidth(), image.getHeight()) / 40);
		g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, fontSize));
		FontMetrics fm = g.getFontMetrics();

		for (Detection det : detections) {
			Color color = PALETTE[det.classIndex() % PALETTE.length];
			var box = det.box();
			int x = Math.round(box.x1());
			int y = Math.round(box.y1());
			int w = Math.round(box.width());
			int h = Math.round(box.height());

			g.setColor(color);
			g.drawRect(x, y, w, h);

			String text = String.format("%s %.0f%%", det.label(), det.confidence() * 100);
			int textWidth = fm.stringWidth(text);
			int textHeight = fm.getHeight();
			int labelY = Math.max(y - textHeight - 2, 0);
			g.setColor(color);
			g.fillRect(x, labelY, textWidth + 8, textHeight + 2);

			g.setColor(Color.WHITE);
			g.drawString(text, x + 4, labelY + fm.getAscent());
		}

		g.dispose();

		var out = new ByteArrayOutputStream();
		ImageIO.write(annotated, "png", out);
		String imageBase64 = Base64.getEncoder().encodeToString(out.toByteArray());

		List<DetectionEntry> entries = detections.stream()
			.map(det -> {
				Color c = PALETTE[det.classIndex() % PALETTE.length];
				String hex = String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue());
				return new DetectionEntry(det.label(), det.confidence(), hex);
			})
			.toList();

		return new DetectionResult(imageBase64, entries, timed.millis(), accelerators.label(resolved), option.label(),
				option.license());
	}

}
