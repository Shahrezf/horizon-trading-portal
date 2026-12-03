package com.group6.horizon;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Swagger UI and the OpenAPI JSON are served only when API_DOCS_ENABLED=true (local dev, T6). */
class ApiDocsExposureTest {

  @Nested
  @SpringBootTest
  @AutoConfigureMockMvc
  @Import(TestcontainersConfiguration.class)
  class WhenUnset {

    @Autowired private MockMvc mvc;

    @DynamicPropertySource
    static void authKey(DynamicPropertyRegistry registry) {
      TestAuthKey.register(registry);
    }

    @Test
    void apiDocsAreNotPublic() throws Exception {
      mvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
    }

    @Test
    void swaggerUiIsNotPublic() throws Exception {
      mvc.perform(get("/swagger-ui.html")).andExpect(status().isUnauthorized());
      mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isUnauthorized());
    }
  }

  @Nested
  @SpringBootTest(properties = "API_DOCS_ENABLED=true")
  @AutoConfigureMockMvc
  @Import(TestcontainersConfiguration.class)
  class WhenEnabledLocally {

    @Autowired private MockMvc mvc;

    @DynamicPropertySource
    static void authKey(DynamicPropertyRegistry registry) {
      TestAuthKey.register(registry);
    }

    @Test
    void apiDocsAreServedWithoutASession() throws Exception {
      mvc.perform(get("/v3/api-docs"))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.openapi").exists());
    }

    @Test
    void swaggerUiIsServedWithoutASession() throws Exception {
      mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }
  }
}
