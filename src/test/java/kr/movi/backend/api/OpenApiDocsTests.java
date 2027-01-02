package kr.movi.backend.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

import kr.movi.backend.TestcontainersConfiguration;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Swagger(OpenAPI) 명세에 두 API의 파라미터·응답·오류가 보이는지, Swagger UI가 열리는지 검증한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OpenApiDocsTests {

	@Autowired
	private MockMvc mvc;

	@Test
	void documentsListingApisOnly() throws Exception {
		JsonNode docs = apiDocs();
		assertThat(docs.get("info").get("title").asString()).isEqualTo("MOVI API");
		assertThat(names(docs.get("paths"))).containsExactlyInAnyOrder("/api/listings", "/api/listings/{listingId}");
	}

	@Test
	void listOperationDocumentsQueryParametersAndErrors() throws Exception {
		JsonNode list = apiDocs().get("paths").get("/api/listings").get("get");

		List<String> params = new ArrayList<>();
		list.get("parameters").forEach((p) -> params.add(p.get("in").asString() + ":" + p.get("name").asString()));
		assertThat(params).containsExactlyInAnyOrder("query:fuel", "query:mileageMin", "query:mileageMax",
				"query:budgetMin", "query:budgetMax", "query:optionIds", "query:manufacturer", "query:model",
				"query:year", "query:q", "query:sort", "query:size", "query:cursor");
		assertThat(names(list.get("responses"))).contains("200", "400");
		assertThat(schemaRef(list.get("responses").get("200"))).endsWith("/ListingPage");
		assertThat(schemaRef(list.get("responses").get("400"))).endsWith("/ErrorResponse");
	}

	@Test
	void detailOperationDocumentsPathParameterAndNotFound() throws Exception {
		JsonNode docs = apiDocs();
		JsonNode detail = docs.get("paths").get("/api/listings/{listingId}").get("get");

		assertThat(detail.get("parameters")).hasSize(1);
		assertThat(detail.get("parameters").get(0).get("in").asString()).isEqualTo("path");
		assertThat(detail.get("parameters").get(0).get("schema").get("type").asString()).isEqualTo("integer");
		assertThat(names(detail.get("responses"))).contains("200", "404");
		assertThat(schemaRef(detail.get("responses").get("200"))).endsWith("/ListingDetail");
		assertThat(schemaRef(detail.get("responses").get("404"))).endsWith("/ErrorResponse");
		assertThat(names(docs.get("components").get("schemas"))).contains("ListingDetail", "ListingSummary",
				"ListingInspection", "ErrorResponse", "FieldError");
	}

	@Test
	void serverUrlFollowsForwardedHeadersFromProxy() throws Exception {
		MockHttpServletResponse response = this.mvc
			.perform(get("/v3/api-docs").header("X-Forwarded-Proto", "https")
				.header("X-Forwarded-Host", "movi.treebomb.org")
				.header("X-Forwarded-Port", "443"))
			.andReturn()
			.getResponse();
		JsonNode docs = JsonMapper.builder().build().readTree(response.getContentAsString(StandardCharsets.UTF_8));
		assertThat(docs.get("servers").get(0).get("url").asString()).isEqualTo("https://movi.treebomb.org");
	}

	@Test
	void swaggerUiIsServed() throws Exception {
		MockHttpServletResponse redirect = this.mvc.perform(get("/swagger-ui.html")).andReturn().getResponse();
		assertThat(redirect.getStatus()).isEqualTo(302);
		assertThat(redirect.getRedirectedUrl()).contains("/swagger-ui/index.html");
		assertThat(this.mvc.perform(get("/swagger-ui/index.html")).andReturn().getResponse().getStatus())
			.isEqualTo(200);
	}

	private JsonNode apiDocs() throws Exception {
		MockHttpServletResponse response = this.mvc.perform(get("/v3/api-docs")).andReturn().getResponse();
		assertThat(response.getStatus()).isEqualTo(200);
		return JsonMapper.builder().build().readTree(response.getContentAsString(StandardCharsets.UTF_8));
	}

	private static String schemaRef(JsonNode response) {
		JsonNode content = response.get("content");
		JsonNode media = content.properties().iterator().next().getValue();
		return media.get("schema").get("$ref").asString();
	}

	private static List<String> names(JsonNode object) {
		List<String> names = new ArrayList<>();
		object.properties().forEach((e) -> names.add(e.getKey()));
		return names;
	}

}
