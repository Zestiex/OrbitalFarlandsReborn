package com.zestiex.templatemod;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class TemplateModTest {
	@Test
	void modIdIsConfigured() {
		assertFalse(TemplateMod.MOD_ID.isBlank());
		assertEquals("template_mod", TemplateMod.MOD_ID);
	}
}
