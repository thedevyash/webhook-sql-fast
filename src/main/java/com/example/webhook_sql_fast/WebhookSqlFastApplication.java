package com.example.webhook_sql_fast;

import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.Map;

@SpringBootApplication
public class WebhookSqlFastApplication implements CommandLineRunner {

	@Value("${app.baseUrl}") private String baseUrl;
	@Value("${app.generateWebhookPath:/hiring/generateWebhook/JAVA}") private String generateWebhookPath;
	@Value("${app.testWebhookPath:/hiring/testWebhook/JAVA}") private String testWebhookPath;

	@Value("${app.name}") private String name;
	@Value("${app.regNo}") private String regNo;
	@Value("${app.email}") private String email;

	// Put your SQL later here or in application.yml
	private final String finalSql = """
    SELECT
        e.EMP_ID,
        e.FIRST_NAME,
        e.LAST_NAME,
        d.DEPARTMENT_NAME,
        CASE 
            WHEN e.DOB IS NULL THEN 0
            ELSE COUNT(e2.EMP_ID)
        END AS YOUNGER_EMPLOYEES_COUNT
    FROM EMPLOYEE e
    JOIN DEPARTMENT d
      ON d.DEPARTMENT_ID = e.DEPARTMENT
    LEFT JOIN EMPLOYEE e2
      ON e2.DEPARTMENT = e.DEPARTMENT
     AND e2.EMP_ID <> e.EMP_ID
     AND e2.DOB IS NOT NULL
     AND e.DOB IS NOT NULL
     AND e2.DOB > e.DOB
    GROUP BY
        e.EMP_ID, e.FIRST_NAME, e.LAST_NAME, d.DEPARTMENT_NAME, e.DOB
    ORDER BY
        e.EMP_ID DESC;
    """;

//	private String finalSql;

	private final WebClient http = WebClient.builder().build();

	public static void main(String[] args) {
		SpringApplication.run(WebhookSqlFastApplication.class, args);
	}

	@Override
	public void run(String... args) {
		try {
			// 1. Generate webhook
			String generateUrl = baseUrl + generateWebhookPath;

			GenerateWebhookResponse gen = http.post()
					.uri(generateUrl)
					.contentType(MediaType.APPLICATION_JSON)
					.bodyValue(Map.of("name", name, "regNo", regNo, "email", email))
					.retrieve()
					.bodyToMono(GenerateWebhookResponse.class)
					.block(Duration.ofSeconds(30));

			if (gen == null || isBlank(gen.accessToken)) {
				throw new IllegalStateException("Invalid response from generateWebhook");
			}

			// 2. Submit SQL to /hiring/testWebhook/JAVA
			String submitUrl = baseUrl + testWebhookPath;

			http.post()
					.uri(submitUrl)
					.header(HttpHeaders.AUTHORIZATION, gen.accessToken) // if 401, try "Bearer " + gen.accessToken
					.contentType(MediaType.APPLICATION_JSON)
					.bodyValue(Map.of("finalQuery", finalSql))
					.retrieve()
					.toBodilessEntity()
					.block(Duration.ofSeconds(30));

			System.out.println("✅ Submitted final SQL to " + submitUrl);

		} catch (Exception e) {
			System.err.println("❌ Flow failed: " + e.getMessage());
			e.printStackTrace();
		}
	}

	public static class GenerateWebhookResponse {
		public String webhook;
		public String accessToken;
	}

	private static boolean isBlank(String s) { return s == null || s.isEmpty(); }
}
