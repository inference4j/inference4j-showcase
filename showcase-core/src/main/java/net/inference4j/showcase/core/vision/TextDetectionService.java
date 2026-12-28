package net.inference4j.showcase.core.vision;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

import javax.imageio.ImageIO;

import io.github.inference4j.vision.CraftTextDetector;
import io.github.inference4j.vision.TextDetector;
import net.inference4j.showcase.core.Accelerators;
import net.inference4j.showcase.core.BinaryPayload;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;

public class TextDetectionService {

	private final LoadedModelCache cache;
	private final InferenceTimer timer;
	private final Accelerators accelerators;

	public TextDetectionService(LoadedModelCache cache, InferenceTimer timer, Accelerators accelerators) {
		this.cache = cache;
		this.timer = timer;
		this.accelerators = accelerators;
	}

	public BinaryPayload detect(InputStream imageStream, String device) throws IOException {
		BufferedImage image = ImageIO.read(imageStream);
		if (image == null) {
			throw new BadRequestException("Unsupported image format");
		}
		String resolved = accelerators.resolve(device == null || device.isBlank() ? "cpu" : device);
		TextDetector detector = cache.get("craft-" + resolved,
				() -> CraftTextDetector.builder()
					.modelSource(cache.modelSource())
					.sessionOptions(accelerators.sessionOptions(resolved))
					.build());
		var timed = timer.measure("text-detection", "craft-" + resolved, () -> detector.detect(image));
		var regions = timed.value();

		var annotated = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_3BYTE_BGR);
		Graphics2D g = annotated.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.drawImage(image, 0, 0, null);
		var accent = new Color(79, 70, 229);
		for (var region : regions) {
			var outline = new Path2D.Float();
			var corners = region.polygon();
			outline.moveTo(corners.get(0).x(), corners.get(0).y());
			for (int i = 1; i < corners.size(); i++) {
				outline.lineTo(corners.get(i).x(), corners.get(i).y());
			}
			outline.closePath();
			g.setColor(Color.WHITE);
			g.setStroke(new BasicStroke(4));
			g.draw(outline);
			g.setColor(accent);
			g.setStroke(new BasicStroke(2));
			g.draw(outline);
		}
		g.dispose();

		var out = new ByteArrayOutputStream();
		ImageIO.write(annotated, "png", out);
		return new BinaryPayload(out.toByteArray(), "image/png", Map.of(
				"X-Inference-Millis", String.valueOf(timed.millis()),
				"X-Inference-Device", accelerators.label(resolved),
				"X-Region-Count", String.valueOf(regions.size())));
	}

}
