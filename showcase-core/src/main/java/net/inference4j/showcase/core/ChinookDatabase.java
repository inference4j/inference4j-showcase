package net.inference4j.showcase.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.h2.jdbcx.JdbcDataSource;
import org.h2.tools.RunScript;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Pure-JDBC Chinook in-memory H2 database initialized lazily on first query via H2's {@link RunScript}, avoiding
 * parsing 15,000+ lines of SQL at startup and properly handling semicolons inside string literals.
 */
public class ChinookDatabase {

	private static final Logger log = LoggerFactory.getLogger(ChinookDatabase.class);

	private final JdbcDataSource dataSource;
	private volatile boolean initialized;

	public ChinookDatabase() {
		this("jdbc:h2:mem:chinook;DB_CLOSE_DELAY=-1");
	}

	public ChinookDatabase(String url) {
		this.dataSource = new JdbcDataSource();
		this.dataSource.setURL(url);
		this.dataSource.setUser("sa");
		this.dataSource.setPassword("");
	}

	public List<Map<String, Object>> query(String sql) {
		ensureInitialized();
		try (Connection conn = dataSource.getConnection()) {
			conn.setReadOnly(true);
			try (Statement stmt = conn.createStatement(); ResultSet rs = stmt.executeQuery(sql)) {
				ResultSetMetaData meta = rs.getMetaData();
				int columns = meta.getColumnCount();
				List<Map<String, Object>> rows = new ArrayList<>();
				while (rs.next()) {
					Map<String, Object> row = new LinkedHashMap<>();
					for (int i = 1; i <= columns; i++) {
						row.put(meta.getColumnLabel(i), rs.getObject(i));
					}
					rows.add(row);
				}
				return rows;
			}
		}
		catch (SQLException e) {
			throw new ShowcaseErrors.BadRequestException(e.getMessage(), e);
		}
	}

	private void ensureInitialized() {
		if (initialized) {
			return;
		}
		synchronized (this) {
			if (initialized) {
				return;
			}
			log.info("Initializing Chinook H2 database");
			try (Connection conn = dataSource.getConnection()) {
				runScript(conn, "chinook/schema.sql");
				runScript(conn, "chinook/data.sql");
				initialized = true;
			}
			catch (SQLException | IOException e) {
				throw new IllegalStateException("Failed to initialize Chinook database", e);
			}
		}
	}

	private static void runScript(Connection conn, String resourcePath) throws IOException, SQLException {
		try (InputStream in = ChinookDatabase.class.getClassLoader().getResourceAsStream(resourcePath)) {
			if (in == null) {
				throw new IllegalStateException("Missing SQL resource: " + resourcePath);
			}
			try (var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
				RunScript.execute(conn, reader);
			}
		}
	}

}
