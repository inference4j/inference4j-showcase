package net.inference4j.showcase.core.nlp;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import io.github.inference4j.nlp.BgeSearchReranker;
import io.github.inference4j.nlp.MiniLMSearchReranker;
import io.github.inference4j.nlp.SearchReranker;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;

/**
 * Reranks documents against a query with one or both cross-encoders, MiniLM (English) and bge-reranker-v2-m3
 * (multilingual), so the page can show their rankings side by side.
 */
public class RerankService {

	public static final int MAX_DOCUMENTS = 50;

	public static final int MAX_QUERY_LENGTH = 1_000;

	public static final int MAX_DOCUMENT_LENGTH = 10_000;

	public static final int MAX_TOTAL_LENGTH = 30_000;

	public static final int STRIDE = 128;

	private static final List<String> MODELS = List.of("minilm", "bge");

	private static final Set<String> PRECISIONS = Set.of("int8", "fp16");

	private final LoadedModelCache cache;
	private final InferenceTimer timer;

	public RerankService(LoadedModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	public record RerankRequest(String query, List<String> documents, List<String> models, String precision,
			Boolean stride) {

		public boolean strided() {
			return Boolean.TRUE.equals(stride);
		}

	}

	public record RankedDocument(int index, int rank, float score, String document) {
	}

	public record ModelRanking(String model, String name, long millis, double millisPerDocument,
			List<RankedDocument> ranking) {
	}

	public record RerankResponse(List<ModelRanking> results, boolean stride) {
	}

	public RerankResponse rerank(RerankRequest request) {
		if (request == null) {
			throw new BadRequestException("Enter a query and documents");
		}
		List<String> documents = documents(request);
		String query = query(request);
		List<String> models = models(request);
		String precision = request.precision() == null || request.precision().isBlank() ? "int8" : request.precision();
		if (!PRECISIONS.contains(precision)) {
			throw new BadRequestException("Unknown precision: " + precision);
		}

		List<ModelRanking> results = new ArrayList<>();
		for (String model : models) {
			boolean bge = model.equals("bge");
			String name = bge ? "bge-reranker-v2-m3 (" + precision + ")" : "MiniLM-L6 (MS MARCO)";
			String key = "rerank-" + (bge ? "bge-" + precision : "minilm") + (request.strided() ? "-stride" : "");
			SearchReranker reranker = cache.get(key, factory(bge, precision, request.strided()));
			var timed = timer.measure("rerank", key, () -> reranker.scoreBatch(query, documents));
			float[] scores = timed.value();
			long nanos = timed.nanos();
			results.add(new ModelRanking(model, name, nanos / 1_000_000,
					Math.round(nanos / 1e5 / documents.size()) / 10.0, rank(documents, scores)));
		}
		return new RerankResponse(results, request.strided());
	}

	private Supplier<SearchReranker> factory(boolean bge, String precision, boolean stride) {
		if (bge) {
			return () -> {
				BgeSearchReranker.Builder builder = (precision.equals("fp16") ? BgeSearchReranker.fp16()
						: BgeSearchReranker.int8())
					.modelSource(cache.modelSource());
				return (stride ? builder.stride(STRIDE) : builder).build();
			};
		}
		return () -> {
			MiniLMSearchReranker.Builder builder = MiniLMSearchReranker.builder().modelSource(cache.modelSource());
			return (stride ? builder.stride(STRIDE) : builder).build();
		};
	}

	/** Highest score first; equal scores keep their input order. */
	public static List<RankedDocument> rank(List<String> documents, float[] scores) {
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < documents.size(); i++) {
			order.add(i);
		}
		order.sort(Comparator.comparingDouble((Integer i) -> -scores[i]));
		List<RankedDocument> ranking = new ArrayList<>();
		for (int r = 0; r < order.size(); r++) {
			int i = order.get(r);
			ranking.add(new RankedDocument(i, r + 1, scores[i], documents.get(i)));
		}
		return ranking;
	}

	private static String query(RerankRequest request) {
		if (request.query() == null || request.query().isBlank()) {
			throw new BadRequestException("Enter a query");
		}
		String query = request.query().strip();
		if (query.length() > MAX_QUERY_LENGTH) {
			throw new BadRequestException("The query is longer than " + MAX_QUERY_LENGTH + " characters");
		}
		return query;
	}

	private static List<String> documents(RerankRequest request) {
		List<String> documents = request.documents() == null ? List.of()
				: request.documents().stream().filter(d -> d != null && !d.isBlank()).map(String::strip).toList();
		if (documents.isEmpty() || documents.size() > MAX_DOCUMENTS) {
			throw new BadRequestException("Enter between 1 and " + MAX_DOCUMENTS + " documents");
		}
		int total = 0;
		for (String document : documents) {
			if (document.length() > MAX_DOCUMENT_LENGTH) {
				throw new BadRequestException("A document is longer than " + MAX_DOCUMENT_LENGTH + " characters");
			}
			total += document.length();
		}
		if (total > MAX_TOTAL_LENGTH) {
			throw new BadRequestException(
					"The documents are longer than " + MAX_TOTAL_LENGTH + " characters in all");
		}
		return documents;
	}

	private static List<String> models(RerankRequest request) {
		if (request.models() == null || request.models().isEmpty()) {
			return MODELS;
		}
		Set<String> models = new LinkedHashSet<>(request.models());
		for (String model : models) {
			if (!MODELS.contains(model)) {
				throw new BadRequestException("Unknown model: " + model);
			}
		}
		return MODELS.stream().filter(models::contains).toList();
	}

}
