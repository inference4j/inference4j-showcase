package net.inference4j.showcase.core;

import java.util.List;
import java.util.Map;

import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;
import net.inference4j.showcase.core.nlp.Text2SqlService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChinookDatabaseTest {

	@Test
	void initializesFullChinookScriptIncludingQuotedSemicolons() {
		var db = new ChinookDatabase("jdbc:h2:mem:chinook_test;DB_CLOSE_DELAY=-1");
		List<Map<String, Object>> rows = db.query("SELECT COUNT(*) AS cnt FROM Track");
		assertThat(rows).hasSize(1);
		assertThat(((Number) rows.get(0).get("CNT")).longValue()).isGreaterThan(3000L);

		List<Map<String, Object>> semicolonArtist = db.query(
				"SELECT Name FROM Artist WHERE Name LIKE '%Chiaroscuro; London Baroque%'");
		assertThat(semicolonArtist).hasSize(1);
	}

	@Test
	void rejectsMultiStatementSqlInText2SqlService() {
		var service = new Text2SqlService(null, null, new ChinookDatabase("jdbc:h2:mem:chinook_guard;DB_CLOSE_DELAY=-1"));
		assertThatThrownBy(() -> service.execute(new Text2SqlService.ExecuteRequest("SELECT 1; DROP TABLE Artist")))
			.isInstanceOf(BadRequestException.class);
		assertThat(service.execute(new Text2SqlService.ExecuteRequest("SELECT 1 AS ok;"))).hasSize(1);
	}

}
