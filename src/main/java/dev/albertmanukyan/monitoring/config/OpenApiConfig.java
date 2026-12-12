package dev.albertmanukyan.monitoring.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

	private static final String BEARER_SCHEME = "bearerAuth";
	private static final String DEVICE_KEY_SCHEME = "deviceKey";

	@Bean
	OpenAPI openApi() {
		return new OpenAPI()
				.info(new Info().title("Device Monitoring API").version("v1"))
				.components(new Components()
						.addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
								.type(SecurityScheme.Type.HTTP)
								.scheme("bearer")
								.bearerFormat("JWT"))
						.addSecuritySchemes(DEVICE_KEY_SCHEME, new SecurityScheme()
								.type(SecurityScheme.Type.APIKEY)
								.in(SecurityScheme.In.HEADER)
								.name(SecurityConfig.DEVICE_KEY_HEADER)))
				.addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
	}

}
