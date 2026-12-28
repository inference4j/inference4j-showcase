package net.inference4j.showcase.core.vision;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;

import javax.imageio.ImageIO;

import io.github.inference4j.multimodal.ClipClassifier;
import io.github.inference4j.vision.Classification;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;

public class VisualSearchService {

	private final LoadedModelCache cache;
	private final InferenceTimer timer;

	public VisualSearchService(LoadedModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	public List<Classification> classify(InputStream imageStream, String labels) throws IOException {
		BufferedImage image = ImageIO.read(imageStream);
		if (image == null) {
			throw new BadRequestException("Unsupported image format");
		}
		List<String> candidateLabels = labels == null ? List.of()
				: Arrays.stream(labels.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
		if (candidateLabels.isEmpty()) {
			throw new BadRequestException("At least one label is required");
		}
		ClipClassifier classifier = cache.get("clip",
				() -> ClipClassifier.builder().modelSource(cache.modelSource()).build());
		return timer.time("visual-search", "clip", () -> classifier.classify(image, candidateLabels));
	}

}
