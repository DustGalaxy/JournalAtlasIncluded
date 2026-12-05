package com.journalatlas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class LocalizationParityTest {
	@Test
	void enUsAndRuRuHaveIdenticalKeys() throws Exception {
		Map<String, String> en = loadLang("/assets/journal_atlas_included/lang/en_us.json");
		Map<String, String> ru = loadLang("/assets/journal_atlas_included/lang/ru_ru.json");
		assertTrue(!en.isEmpty());
		assertEquals(en.keySet(), ru.keySet());
	}

	private static Map<String, String> loadLang(String resourcePath) throws Exception {
		try (InputStream in = LocalizationParityTest.class.getResourceAsStream(resourcePath)) {
			assertTrue(in != null, "Missing resource: " + resourcePath);
			Type type = new TypeToken<Map<String, String>>() {
			}.getType();
			return new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), type);
		}
	}
}
