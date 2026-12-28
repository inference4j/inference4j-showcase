package net.inference4j.showcase.core.nlp;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import io.github.inference4j.generation.GenerationResult;
import io.github.inference4j.nlp.T5SqlGenerator;
import net.inference4j.showcase.core.ChinookDatabase;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;
import net.inference4j.showcase.core.ShowcaseErrors.TokenEvent;

public class Text2SqlService {

	private static final Set<String> KNOWN_MODELS = Set.of("t5-small", "t5-large");

	private static final String SCHEMA_DDL = String.join(" ",
			"CREATE TABLE Artist (ArtistId INTEGER, Name VARCHAR(120));",
			"CREATE TABLE Genre (GenreId INTEGER, Name VARCHAR(120));",
			"CREATE TABLE MediaType (MediaTypeId INTEGER, Name VARCHAR(120));",
			"CREATE TABLE Playlist (PlaylistId INTEGER, Name VARCHAR(120));",
			"CREATE TABLE Employee (EmployeeId INTEGER, LastName VARCHAR(20), FirstName VARCHAR(20), Title VARCHAR(30), ReportsTo INTEGER, BirthDate TIMESTAMP, HireDate TIMESTAMP, Address VARCHAR(70), City VARCHAR(40), State VARCHAR(40), Country VARCHAR(40), PostalCode VARCHAR(10), Phone VARCHAR(24), Fax VARCHAR(24), Email VARCHAR(60));",
			"CREATE TABLE Album (AlbumId INTEGER, Title VARCHAR(160), ArtistId INTEGER);",
			"CREATE TABLE Customer (CustomerId INTEGER, FirstName VARCHAR(40), LastName VARCHAR(20), Company VARCHAR(80), Address VARCHAR(70), City VARCHAR(40), State VARCHAR(40), Country VARCHAR(40), PostalCode VARCHAR(10), Phone VARCHAR(24), Fax VARCHAR(24), Email VARCHAR(60), SupportRepId INTEGER);",
			"CREATE TABLE Invoice (InvoiceId INTEGER, CustomerId INTEGER, InvoiceDate TIMESTAMP, BillingAddress VARCHAR(70), BillingCity VARCHAR(40), BillingState VARCHAR(40), BillingCountry VARCHAR(40), BillingPostalCode VARCHAR(10), Total NUMERIC(10,2));",
			"CREATE TABLE Track (TrackId INTEGER, Name VARCHAR(200), AlbumId INTEGER, MediaTypeId INTEGER, GenreId INTEGER, Composer VARCHAR(220), Milliseconds INTEGER, Bytes INTEGER, UnitPrice NUMERIC(10,2));",
			"CREATE TABLE InvoiceLine (InvoiceLineId INTEGER, InvoiceId INTEGER, TrackId INTEGER, UnitPrice NUMERIC(10,2), Quantity INTEGER);",
			"CREATE TABLE PlaylistTrack (PlaylistId INTEGER, TrackId INTEGER);");

	private static final String SCHEMA_SPIDER = String.join(" [SEP] ",
			"\"Artist\" \"ArtistId\" int, \"Name\" varchar",
			"\"Genre\" \"GenreId\" int, \"Name\" varchar",
			"\"MediaType\" \"MediaTypeId\" int, \"Name\" varchar",
			"\"Playlist\" \"PlaylistId\" int, \"Name\" varchar",
			"\"Employee\" \"EmployeeId\" int, \"LastName\" varchar, \"FirstName\" varchar, \"Title\" varchar, \"ReportsTo\" int, \"BirthDate\" timestamp, \"HireDate\" timestamp, \"Address\" varchar, \"City\" varchar, \"State\" varchar, \"Country\" varchar, \"PostalCode\" varchar, \"Phone\" varchar, \"Fax\" varchar, \"Email\" varchar",
			"\"Album\" \"AlbumId\" int, \"Title\" varchar, \"ArtistId\" int",
			"\"Customer\" \"CustomerId\" int, \"FirstName\" varchar, \"LastName\" varchar, \"Company\" varchar, \"Address\" varchar, \"City\" varchar, \"State\" varchar, \"Country\" varchar, \"PostalCode\" varchar, \"Phone\" varchar, \"Fax\" varchar, \"Email\" varchar, \"SupportRepId\" int",
			"\"Invoice\" \"InvoiceId\" int, \"CustomerId\" int, \"InvoiceDate\" timestamp, \"BillingAddress\" varchar, \"BillingCity\" varchar, \"BillingState\" varchar, \"BillingCountry\" varchar, \"BillingPostalCode\" varchar, \"Total\" numeric",
			"\"Track\" \"TrackId\" int, \"Name\" varchar, \"AlbumId\" int, \"MediaTypeId\" int, \"GenreId\" int, \"Composer\" varchar, \"Milliseconds\" int, \"Bytes\" int, \"UnitPrice\" numeric",
			"\"InvoiceLine\" \"InvoiceLineId\" int, \"InvoiceId\" int, \"TrackId\" int, \"UnitPrice\" numeric, \"Quantity\" int",
			"\"PlaylistTrack\" \"PlaylistId\" int, \"TrackId\" int");

	public record GenerateRequest(String question, String model) {
	}

	public record ExecuteRequest(String sql) {
	}

	public record DoneEvent(String sql, int tokenCount, long durationMillis) {
	}

	private final LoadedModelCache cache;
	private final InferenceTimer timer;
	private final ChinookDatabase database;

	public Text2SqlService(LoadedModelCache cache, InferenceTimer timer, ChinookDatabase database) {
		this.cache = cache;
		this.timer = timer;
		this.database = database;
	}

	public String validateModel(GenerateRequest request) {
		String model = request != null && request.model() != null ? request.model() : "t5-small";
		if (!KNOWN_MODELS.contains(model)) {
			throw new BadRequestException("Unknown model: " + model);
		}
		return model;
	}

	public void generate(GenerateRequest request, Consumer<TokenEvent> onToken, Consumer<DoneEvent> onDone) {
		String model = validateModel(request);
		T5SqlGenerator generator = cache.get("t5sql-" + model, () -> buildGenerator(model));
		String schema = "t5-large".equals(model) ? SCHEMA_SPIDER : SCHEMA_DDL;
		InferenceTimer.Stream timing = timer.stream("text2sql", "t5sql-" + model, "tokens");
		GenerationResult result = generator.generateSql(request.question(), schema,
				timing.wrap(token -> onToken.accept(new TokenEvent(token))));
		timing.done(result.generatedTokens());
		onDone.accept(new DoneEvent(result.text(), result.generatedTokens(), result.duration().toMillis()));
	}

	public List<Map<String, Object>> execute(ExecuteRequest request) {
		if (request == null || request.sql() == null) {
			throw new BadRequestException("SQL statement is required");
		}
		String sql = request.sql().strip();
		while (sql.endsWith(";")) {
			sql = sql.substring(0, sql.length() - 1).strip();
		}
		if (!sql.toUpperCase().startsWith("SELECT") || containsUnquotedSemicolon(sql)) {
			throw new BadRequestException("Only a single SELECT statement is allowed");
		}
		return database.query(sql);
	}

	private static boolean containsUnquotedSemicolon(String sql) {
		boolean inSingleQuote = false;
		for (int i = 0; i < sql.length(); i++) {
			char c = sql.charAt(i);
			if (c == '\'') {
				if (inSingleQuote && i + 1 < sql.length() && sql.charAt(i + 1) == '\'') {
					i++;
				}
				else {
					inSingleQuote = !inSingleQuote;
				}
			}
			else if (c == ';' && !inSingleQuote) {
				return true;
			}
		}
		return false;
	}

	private T5SqlGenerator buildGenerator(String model) {
		T5SqlGenerator.Builder builder = switch (model) {
			case "t5-large" -> T5SqlGenerator.t5LargeSpider();
			default -> T5SqlGenerator.t5SmallAwesome();
		};
		return builder.modelSource(cache.modelSource()).maxNewTokens(256).build();
	}

}
